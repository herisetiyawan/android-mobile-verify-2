package com.okecity.smscallgateway.server

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import com.okecity.smscallgateway.domain.util.SimUtils
import com.okecity.smscallgateway.receiver.SmsStatusReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class SendSmsResult(
    val success: Boolean,
    val messageId: String?,
    val parts: Int,
    val simSlot: Int?,
    val error: String? = null
)

@Singleton
class SmsSender @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val logRepository: GatewayLogRepository
) {
    private val requestCodeCounter = AtomicInteger(1000)

    suspend fun sendSms(
        to: String,
        message: String,
        simSlot: Int?
    ): SendSmsResult {
        val destination = to.trim()
        if (destination.isBlank()) {
            return SendSmsResult(false, null, 0, simSlot, "Recipient 'to' number is required")
        }
        if (message.isBlank()) {
            return SendSmsResult(false, null, 0, simSlot, "Message body cannot be empty")
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return SendSmsResult(false, null, 0, simSlot, "SEND_SMS permission is not granted")
        }

        val messageId = UUID.randomUUID().toString()
        val resolvedSubId = SimUtils.resolveSubscriptionIdForSlot(context, simSlot)
        val resolvedSimSlot = simSlot ?: SimUtils.resolveSimSlotForSubscription(context, resolvedSubId)

        val smsManager = getSmsManager(resolvedSubId)
        val parts = smsManager.divideMessage(message)
        val partCount = parts.size.coerceAtLeast(1)

        val logId = logRepository.insertLog(
            eventType = ActivityEventType.SMS_OUTGOING,
            status = DeliveryStatus.PENDING,
            title = "SMS to $destination ($partCount part${if (partCount > 1) "s" else ""})",
            address = destination,
            simSlot = resolvedSimSlot,
            payloadPreview = """{"to":"$destination","sim_slot":${resolvedSimSlot ?: "null"},"parts":$partCount,"body":"${message.replace("\"", "\\\"").take(240)}"}"""
        )

        return try {
            val sentIntents = ArrayList<PendingIntent>(partCount)
            val deliveredIntents = ArrayList<PendingIntent>(partCount)

            for (index in 0 until partCount) {
                sentIntents.add(
                    createStatusPendingIntent(
                        action = SmsStatusReceiver.ACTION_SMS_SENT,
                        messageId = messageId,
                        logId = logId,
                        destination = destination,
                        partIndex = index,
                        totalParts = partCount
                    )
                )
                deliveredIntents.add(
                    createStatusPendingIntent(
                        action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                        messageId = messageId,
                        logId = logId,
                        destination = destination,
                        partIndex = index,
                        totalParts = partCount
                    )
                )
            }

            if (partCount > 1) {
                smsManager.sendMultipartTextMessage(
                    destination,
                    null,
                    parts,
                    sentIntents,
                    deliveredIntents
                )
            } else {
                smsManager.sendTextMessage(
                    destination,
                    null,
                    message,
                    sentIntents.first(),
                    deliveredIntents.first()
                )
            }

            SendSmsResult(
                success = true,
                messageId = messageId,
                parts = partCount,
                simSlot = resolvedSimSlot
            )
        } catch (e: Exception) {
            val err = e.localizedMessage ?: "Failed to dispatch SMS"
            logRepository.updateLogStatus(
                logId = logId,
                status = DeliveryStatus.FAILED,
                errorMessage = err
            )
            SendSmsResult(
                success = false,
                messageId = messageId,
                parts = 0,
                simSlot = resolvedSimSlot,
                error = err
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getSmsManager(subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val defaultManager = context.getSystemService(SmsManager::class.java)
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                defaultManager.createForSubscriptionId(subscriptionId)
            } else {
                defaultManager
            }
        } else {
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun createStatusPendingIntent(
        action: String,
        messageId: String,
        logId: Long,
        destination: String,
        partIndex: Int,
        totalParts: Int
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(SmsStatusReceiver.EXTRA_LOG_ID, logId)
            putExtra(SmsStatusReceiver.EXTRA_DESTINATION, destination)
            putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, partIndex)
            putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, totalParts)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(
            context,
            requestCodeCounter.incrementAndGet(),
            intent,
            flags
        )
    }
}
