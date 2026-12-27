package com.example.smscallgateway.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import com.example.smscallgateway.data.remote.WebhookDispatcher
import com.example.smscallgateway.di.ApplicationScope
import com.example.smscallgateway.domain.util.SimUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsReceivedReceiver : BroadcastReceiver() {

    @Inject lateinit var webhookDispatcher: WebhookDispatcher
    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Group multipart SMS segments by originating address
        val groupedBody = linkedMapOf<String, StringBuilder>()
        var latestTimestampMs = System.currentTimeMillis()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "Unknown"
            val bodyPart = sms.messageBody.orEmpty()
            groupedBody.getOrPut(sender) { StringBuilder() }.append(bodyPart)
            if (sms.timestampMillis > 0L) {
                latestTimestampMs = sms.timestampMillis
            }
        }

        // Resolve Dual-SIM subscription ID & 1-based slot index
        val extras = intent.extras
        val subExtraKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX
        } else {
            "android.telephony.extra.SUBSCRIPTION_INDEX"
        }
        val rawSubId = extras?.getInt(
            subExtraKey,
            extras.getInt("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        ) ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val validSubId = rawSubId.takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
        val extraSlot = extras?.getInt("slot", extras.getInt("simId", -1))?.takeIf { it >= 0 }
        val simSlot = validSubId?.let { SimUtils.resolveSimSlotForSubscription(context, it) }
            ?: extraSlot?.plus(1)

        val pendingResult = goAsync()
        applicationScope.launch {
            try {
                for ((sender, bodyBuilder) in groupedBody) {
                    Log.d(TAG, "Forwarding incoming SMS from $sender (SIM slot=$simSlot)")
                    webhookDispatcher.dispatchIncomingSms(
                        from = sender,
                        body = bodyBuilder.toString(),
                        simSlot = simSlot,
                        subscriptionId = validSubId,
                        timestampMs = latestTimestampMs
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process incoming SMS", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SmsReceivedReceiver"
    }
}
