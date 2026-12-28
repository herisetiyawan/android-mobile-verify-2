package com.okecity.smscallgateway.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.okecity.smscallgateway.data.remote.WebhookDispatcher
import com.okecity.smscallgateway.di.ApplicationScope
import com.okecity.smscallgateway.domain.util.SimUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IncomingCallMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val webhookDispatcher: WebhookDispatcher,
    @param:ApplicationScope private val applicationScope: CoroutineScope
) {
    private var isMonitoring = false
    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: Any? = null // TelephonyCallback on API 31+

    @Suppress("DEPRECATION")
    private var phoneStateListener: PhoneStateListener? = null
    private var phoneStateReceiver: BroadcastReceiver? = null

    // Incoming call session tracking (strictly one webhook hit per call)
    private var activeCallId: String? = null
    private var lastKnownNumber: String = "Unknown"
    private var lastSimSlot: Int? = null
    private var lastState: Int = TelephonyManager.CALL_STATE_IDLE
    private var wasOffhook: Boolean = false
    private var ringStartedAtElapsedMs: Long = 0L
    private var answeredAtElapsedMs: Long = 0L
    private var webhookSentForCurrentCall: Boolean = false
    private var autoHangupJob: Job? = null

    @Synchronized
    fun start() {
        if (isMonitoring) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "READ_PHONE_STATE not granted; call monitoring skipped.")
            return
        }

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        telephonyManager = tm

        registerNumberHintReceiver()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = Api31CallStateCallback { state ->
                    handleCallStateChanged(state, incomingNumber = null, simSlot = null)
                }
                tm.registerTelephonyCallback(context.mainExecutor, callback)
                telephonyCallback = callback
            } else {
                registerLegacyListener(tm)
            }
            isMonitoring = true
            Log.i(TAG, "IncomingCallMonitor started (API ${Build.VERSION.SDK_INT}).")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException starting call monitor", e)
            unregisterNumberHintReceiver()
        }
    }

    @Synchronized
    fun stop() {
        if (!isMonitoring) return
        val tm = telephonyManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = telephonyCallback as? TelephonyCallback
                if (cb != null) {
                    tm?.unregisterTelephonyCallback(cb)
                }
            } else {
                @Suppress("DEPRECATION")
                phoneStateListener?.let { listener ->
                    tm?.listen(listener, PhoneStateListener.LISTEN_NONE)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping call monitor", e)
        } finally {
            unregisterNumberHintReceiver()
            telephonyCallback = null
            phoneStateListener = null
            telephonyManager = null
            isMonitoring = false
            resetSession()
        }
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener(tm: TelephonyManager) {
        val listener = object : PhoneStateListener() {
            @Deprecated("Deprecated in Java")
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handleCallStateChanged(
                    state = state,
                    incomingNumber = phoneNumber?.takeIf { it.isNotBlank() },
                    simSlot = null
                )
            }
        }
        phoneStateListener = listener
        tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    /**
     * Complements TelephonyCallback (API 31+) by capturing EXTRA_INCOMING_NUMBER
     * (requires READ_CALL_LOG on Android 9+) and subscription/SIM slot metadata.
     */
    private fun registerNumberHintReceiver() {
        if (phoneStateReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            @Suppress("DEPRECATION")
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
                val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                val subExtraKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX
                } else {
                    "android.telephony.extra.SUBSCRIPTION_INDEX"
                }
                val subId = intent.getIntExtra(
                    "subscription",
                    intent.getIntExtra(
                        subExtraKey,
                        SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    )
                )
                val simSlot = SimUtils.resolveSimSlotForSubscription(ctx, subId)

                synchronized(this@IncomingCallMonitor) {
                    if (!number.isNullOrBlank()) {
                        lastKnownNumber = number
                    }
                    if (simSlot != null) {
                        lastSimSlot = simSlot
                    }
                }

                // If callback hasn't fired yet for this state change, pass it through
                val stateExtra = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                val mappedState = when (stateExtra) {
                    TelephonyManager.EXTRA_STATE_RINGING -> TelephonyManager.CALL_STATE_RINGING
                    TelephonyManager.EXTRA_STATE_OFFHOOK -> TelephonyManager.CALL_STATE_OFFHOOK
                    TelephonyManager.EXTRA_STATE_IDLE -> TelephonyManager.CALL_STATE_IDLE
                    else -> null
                }
                if (mappedState != null && mappedState != lastState) {
                    handleCallStateChanged(mappedState, number, simSlot)
                }
            }
        }
        phoneStateReceiver = receiver
        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun unregisterNumberHintReceiver() {
        phoneStateReceiver?.let {
            runCatching { context.unregisterReceiver(it) }
        }
        phoneStateReceiver = null
    }

    @Synchronized
    private fun handleCallStateChanged(state: Int, incomingNumber: String?, simSlot: Int?) {
        if (!incomingNumber.isNullOrBlank()) {
            lastKnownNumber = incomingNumber
        }
        if (simSlot != null) {
            lastSimSlot = simSlot
        }
        if (state == lastState) return

        val nowMs = System.currentTimeMillis()
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                if (activeCallId == null) {
                    val callId = UUID.randomUUID().toString()
                    activeCallId = callId
                    wasOffhook = false
                    webhookSentForCurrentCall = false
                    ringStartedAtElapsedMs = SystemClock.elapsedRealtime()
                    answeredAtElapsedMs = 0L
                    lastState = TelephonyManager.CALL_STATE_RINGING
                    scheduleAutoHangup(callId)
                } else {
                    lastState = TelephonyManager.CALL_STATE_RINGING
                }
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> {
                // Only track OFFHOOK if it belongs to an active incoming call
                autoHangupJob?.cancel()
                autoHangupJob = null
                if (activeCallId != null) {
                    wasOffhook = true
                    answeredAtElapsedMs = SystemClock.elapsedRealtime()
                }
                lastState = TelephonyManager.CALL_STATE_OFFHOOK
            }

            TelephonyManager.CALL_STATE_IDLE -> {
                autoHangupJob?.cancel()
                autoHangupJob = null

                val callId = activeCallId
                if (callId != null && !webhookSentForCurrentCall) {
                    val stateLabel = if (wasOffhook) "ENDED" else "MISSED"
                    val durationSeconds = when {
                        wasOffhook && answeredAtElapsedMs > 0L ->
                            ((SystemClock.elapsedRealtime() - answeredAtElapsedMs) / 1000L).coerceAtLeast(0L)
                        ringStartedAtElapsedMs > 0L ->
                            ((SystemClock.elapsedRealtime() - ringStartedAtElapsedMs) / 1000L).coerceAtLeast(0L)
                        else -> null
                    }
                    dispatchSingleWebhookLocked(
                        callId = callId,
                        stateLabel = stateLabel,
                        durationSeconds = durationSeconds,
                        timestampMs = nowMs
                    )
                }

                resetSession()
            }

            else -> {
                lastState = state
            }
        }
    }

    private fun scheduleAutoHangup(callId: String) {
        autoHangupJob?.cancel()
        autoHangupJob = applicationScope.launch {
            delay(AUTO_HANGUP_RING_DELAY_MS)
            val shouldHangUp = synchronized(this@IncomingCallMonitor) {
                if (activeCallId == callId &&
                    lastState == TelephonyManager.CALL_STATE_RINGING &&
                    !wasOffhook &&
                    !webhookSentForCurrentCall
                ) {
                    val elapsedSec = ((SystemClock.elapsedRealtime() - ringStartedAtElapsedMs) / 1000L)
                        .coerceAtLeast(0L)
                    dispatchSingleWebhookLocked(
                        callId = callId,
                        stateLabel = "AUTO_HANGUP",
                        durationSeconds = elapsedSec,
                        timestampMs = System.currentTimeMillis()
                    )
                    true
                } else {
                    false
                }
            }

            if (shouldHangUp) {
                endIncomingCall()
            }
        }
    }

    /**
     * Marks webhookSentForCurrentCall = true and dispatches the single webhook
     * for this call session. Must be called while holding this monitor's lock.
     */
    private fun dispatchSingleWebhookLocked(
        callId: String,
        stateLabel: String,
        durationSeconds: Long?,
        timestampMs: Long
    ) {
        if (webhookSentForCurrentCall) return
        webhookSentForCurrentCall = true

        val numberSnapshot = lastKnownNumber
        val simSlotSnapshot = lastSimSlot
        applicationScope.launch {
            webhookDispatcher.dispatchIncomingCall(
                callId = callId,
                from = numberSnapshot,
                state = stateLabel,
                durationSeconds = durationSeconds,
                simSlot = simSlotSnapshot,
                timestampMs = timestampMs
            )
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun endIncomingCall() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Log.w(TAG, "Auto hang-up requires Android 9+ (API 28); current API is ${Build.VERSION.SDK_INT}.")
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "ANSWER_PHONE_CALLS permission not granted; cannot auto hang up call.")
            return
        }
        try {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val ended = telecomManager?.endCall() == true
            Log.i(TAG, "Auto hang-up after ${AUTO_HANGUP_RING_DELAY_MS}ms ringing -> endCall()=$ended")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException calling TelecomManager.endCall()", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to auto hang up incoming call", e)
        }
    }

    private fun resetSession() {
        autoHangupJob?.cancel()
        autoHangupJob = null
        activeCallId = null
        lastKnownNumber = "Unknown"
        lastSimSlot = null
        wasOffhook = false
        ringStartedAtElapsedMs = 0L
        answeredAtElapsedMs = 0L
        webhookSentForCurrentCall = false
        lastState = TelephonyManager.CALL_STATE_IDLE
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private class Api31CallStateCallback(
        private val onStateChanged: (Int) -> Unit
    ) : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            onStateChanged(state)
        }
    }

    companion object {
        private const val TAG = "IncomingCallMonitor"
        private const val AUTO_HANGUP_RING_DELAY_MS = 3_000L
    }
}
