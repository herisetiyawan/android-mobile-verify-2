package com.okecity.smscallgateway.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.okecity.smscallgateway.MainActivity
import com.okecity.smscallgateway.R
import com.okecity.smscallgateway.data.remote.WebhookDispatcher
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.GatewayStateHolder
import com.okecity.smscallgateway.domain.util.NetworkUtils
import com.okecity.smscallgateway.server.LocalApiServer
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GatewayForegroundService : Service() {

    @Inject lateinit var preferencesRepository: GatewayPreferencesRepository
    @Inject lateinit var logRepository: GatewayLogRepository
    @Inject lateinit var localApiServer: LocalApiServer
    @Inject lateinit var incomingCallMonitor: IncomingCallMonitor
    @Inject lateinit var stateHolder: GatewayStateHolder
    @Inject lateinit var webhookDispatcher: WebhookDispatcher

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var settingsObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var isStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    preferencesRepository.setGatewayDesiredRunning(false)
                    startPollingServiceIfNeeded(false)
                    logRepository.insertLog(
                        eventType = ActivityEventType.SYSTEM,
                        status = DeliveryStatus.SUCCESS,
                        title = "Gateway stopped",
                        payloadPreview = "Foreground service stopped by user"
                    )
                }
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                if (!isStarted) {
                    startGateway()
                }
            }
        }
        return START_STICKY
    }

    private fun startGateway() {
        isStarted = true
        val startedElapsed = SystemClock.elapsedRealtime()
        val ip = NetworkUtils.getLocalIpAddress()

        promoteToForeground(
            contentText = "Starting gateway services • $ip"
        )

        acquireWakeLocks()
        incomingCallMonitor.start()

        stateHolder.update {
            it.copy(
                isServiceRunning = true,
                localIpAddress = ip,
                startedAtElapsedRealtimeMs = startedElapsed,
                isWakeLockHeld = wakeLock?.isHeld == true,
                isWifiLockHeld = wifiLock?.isHeld == true,
                lastError = null
            )
        }

        // Flush any queued offline webhooks once service starts
        webhookDispatcher.enqueueRetryWorker(replaceExisting = false)

        serviceScope.launch {
            val snapshot = preferencesRepository.getSnapshot()
            preferencesRepository.setGatewayDesiredRunning(true)
            preferencesRepository.ensureApiKeyInitialized()

            localApiServer.start(snapshot.serverPort)
            updateNotification(port = snapshot.serverPort)

            if (snapshot.pollingEnabled && snapshot.pollingBaseUrl.isNotBlank()) {
                startPollingServiceIfNeeded(true)
            }

            logRepository.insertLog(
                eventType = ActivityEventType.SYSTEM,
                status = DeliveryStatus.SUCCESS,
                title = "Gateway started",
                payloadPreview = "Listening on $ip:${snapshot.serverPort}"
            )
        }

        observeSettingsChanges()
    }

    private fun startPollingServiceIfNeeded(enabled: Boolean) {
        val intent = Intent(this, PollingForegroundService::class.java).apply {
            action = if (enabled) PollingForegroundService.ACTION_START else PollingForegroundService.ACTION_STOP
        }
        try {
            if (enabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            } else {
                startService(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start/stop polling service", e)
        }
    }

    private fun observeSettingsChanges() {
        settingsObserverJob?.cancel()
        settingsObserverJob = serviceScope.launch {
            preferencesRepository.settings
                .distinctUntilChanged()
                .collect { settings ->
                    if (isStarted) {
                        localApiServer.start(settings.serverPort)
                        updateNotification(port = settings.serverPort)

                        if (settings.pollingEnabled && settings.pollingBaseUrl.isNotBlank()) {
                            startPollingServiceIfNeeded(true)
                        } else {
                            startPollingServiceIfNeeded(false)
                        }
                    }
                }
        }
    }

    private fun promoteToForeground(contentText: String) {
        val notification = buildNotification(contentText)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun updateNotification(port: Int) {
        val ip = NetworkUtils.getLocalIpAddress()
        val serverStatus = if (stateHolder.state.value.isServerRunning) "API $ip:$port" else "API stopped"
        val notification = buildNotification("Active • $serverStatus")
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS might not be granted yet on Android 13+
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, GatewayForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gateway_notification)
            .setContentTitle("SMS & Call Gateway Running")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )
            .build()
    }

    private fun acquireWakeLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (wakeLock == null && pm != null) {
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "$packageName:GatewayWakeLock"
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire WakeLock", e)
        }

        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiLock == null && wm != null) {
                @Suppress("DEPRECATION")
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(lockMode, "$packageName:GatewayWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire WifiLock", e)
        }
    }

    private fun releaseWakeLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null

        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    override fun onDestroy() {
        isStarted = false
        settingsObserverJob?.cancel()
        incomingCallMonitor.stop()
        localApiServer.stop()
        releaseWakeLocks()
        stateHolder.reset()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "gateway_foreground_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.okecity.smscallgateway.ACTION_START_GATEWAY"
        const val ACTION_STOP = "com.okecity.smscallgateway.ACTION_STOP_GATEWAY"
        private const val TAG = "GatewayFgs"
    }
}
