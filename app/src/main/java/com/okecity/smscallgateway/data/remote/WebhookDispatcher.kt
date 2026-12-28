package com.okecity.smscallgateway.data.remote

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.okecity.smscallgateway.data.model.IncomingCallWebhookPayload
import com.okecity.smscallgateway.data.model.IncomingSmsWebhookPayload
import com.okecity.smscallgateway.data.model.WebhookPingPayload
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.model.WebhookTestResult
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.IsoTimestamp
import com.okecity.smscallgateway.worker.WebhookRetryWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class PostResult(
    val success: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val errorMessage: String?
)

@Singleton
class WebhookDispatcher @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val httpClient: HttpClient,
    private val json: Json,
    private val preferencesRepository: GatewayPreferencesRepository,
    private val logRepository: GatewayLogRepository
) {
    private val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    suspend fun dispatchIncomingSms(
        from: String,
        body: String,
        simSlot: Int?,
        subscriptionId: Int?,
        timestampMs: Long
    ) {
        val settings = preferencesRepository.getSnapshot()
        if (!settings.smsForwardingEnabled) {
            Log.d(TAG, "SMS forwarding disabled; skipping webhook.")
            return
        }

        val payload = IncomingSmsWebhookPayload(
            messageId = UUID.randomUUID().toString(),
            from = from,
            body = body,
            simSlot = simSlot,
            subscriptionId = subscriptionId,
            timestamp = IsoTimestamp.format(timestampMs),
            deviceModel = deviceModel
        )
        val payloadJson = json.encodeToString(IncomingSmsWebhookPayload.serializer(), payload)

        dispatchWithQueueFallback(
            eventType = ActivityEventType.SMS_INCOMING,
            eventName = payload.event,
            title = "SMS from $from",
            address = from,
            simSlot = simSlot,
            targetUrl = settings.webhookUrl,
            secret = settings.webhookSecret,
            headerName = settings.webhookHeaderName,
            payloadJson = payloadJson
        )
    }

    suspend fun dispatchIncomingCall(
        callId: String,
        from: String,
        state: String,
        durationSeconds: Long?,
        simSlot: Int?,
        timestampMs: Long
    ) {
        val settings = preferencesRepository.getSnapshot()
        if (!settings.callForwardingEnabled) {
            Log.d(TAG, "Call forwarding disabled; skipping webhook.")
            return
        }

        val payload = IncomingCallWebhookPayload(
            callId = callId,
            from = from,
            state = state,
            durationSeconds = durationSeconds,
            simSlot = simSlot,
            timestamp = IsoTimestamp.format(timestampMs),
            deviceModel = deviceModel
        )
        val payloadJson = json.encodeToString(IncomingCallWebhookPayload.serializer(), payload)

        dispatchWithQueueFallback(
            eventType = ActivityEventType.CALL_INCOMING,
            eventName = payload.event,
            title = "Call $state • $from",
            address = from,
            simSlot = simSlot,
            targetUrl = settings.webhookUrl,
            secret = settings.webhookSecret,
            headerName = settings.webhookHeaderName,
            payloadJson = payloadJson
        )
    }

    suspend fun sendTestPing(
        targetUrl: String,
        secret: String,
        headerName: String
    ): WebhookTestResult {
        val trimmedUrl = targetUrl.trim()
        if (trimmedUrl.isBlank()) {
            return WebhookTestResult(
                success = false,
                httpCode = null,
                latencyMs = 0L,
                message = "Webhook URL cannot be empty"
            )
        }
        val payload = WebhookPingPayload(
            timestamp = IsoTimestamp.nowIsoUtc(),
            deviceModel = deviceModel
        )
        val payloadJson = json.encodeToString(WebhookPingPayload.serializer(), payload)

        val result = postJson(trimmedUrl, secret, headerName, payloadJson)
        logRepository.insertLog(
            eventType = ActivityEventType.WEBHOOK_TEST,
            status = if (result.success) DeliveryStatus.SUCCESS else DeliveryStatus.FAILED,
            title = if (result.success) "Test ping delivered" else "Test ping failed",
            address = trimmedUrl,
            httpCode = result.httpCode,
            latencyMs = result.latencyMs,
            payloadPreview = payloadJson,
            errorMessage = result.errorMessage
        )

        return WebhookTestResult(
            success = result.success,
            httpCode = result.httpCode,
            latencyMs = result.latencyMs,
            message = if (result.success) {
                "HTTP ${result.httpCode} OK in ${result.latencyMs} ms"
            } else {
                result.errorMessage ?: "HTTP ${result.httpCode ?: "error"} (${result.latencyMs} ms)"
            }
        )
    }

    suspend fun postJson(
        targetUrl: String,
        secret: String,
        headerName: String,
        payloadJson: String
    ): PostResult {
        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
            return PostResult(
                success = false,
                httpCode = null,
                latencyMs = 0L,
                errorMessage = "Invalid webhook URL (must start with http:// or https://)"
            )
        }

        val startMs = SystemClock.elapsedRealtime()
        return try {
            val response = httpClient.post(targetUrl) {
                contentType(ContentType.Application.Json)
                if (secret.isNotBlank()) {
                    header(headerName.ifBlank { "X-Webhook-Secret" }, secret)
                }
                header("User-Agent", "SmsCallGateway-Android/1.0")
                setBody(payloadJson)
            }
            val elapsed = SystemClock.elapsedRealtime() - startMs
            val code = response.status.value
            val isSuccess = code in 200..299
            PostResult(
                success = isSuccess,
                httpCode = code,
                latencyMs = elapsed,
                errorMessage = if (isSuccess) null else "Server returned HTTP $code ${response.status.description}"
            )
        } catch (e: Exception) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            Log.w(TAG, "Webhook POST failed for $targetUrl", e)
            PostResult(
                success = false,
                httpCode = null,
                latencyMs = elapsed,
                errorMessage = e.localizedMessage ?: e::class.java.simpleName
            )
        }
    }

    fun enqueueRetryWorker(replaceExisting: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<WebhookRetryWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WebhookRetryWorker.UNIQUE_WORK_NAME, policy, request)
    }

    private suspend fun dispatchWithQueueFallback(
        eventType: ActivityEventType,
        eventName: String,
        title: String,
        address: String?,
        simSlot: Int?,
        targetUrl: String,
        secret: String,
        headerName: String,
        payloadJson: String
    ) {
        if (targetUrl.isBlank()) {
            logRepository.insertLog(
                eventType = eventType,
                status = DeliveryStatus.FAILED,
                title = title,
                address = address,
                simSlot = simSlot,
                payloadPreview = payloadJson,
                errorMessage = "Webhook URL is not configured"
            )
            return
        }

        val logId = logRepository.insertLog(
            eventType = eventType,
            status = DeliveryStatus.PENDING,
            title = title,
            address = address,
            simSlot = simSlot,
            payloadPreview = payloadJson
        )

        val result = postJson(targetUrl, secret, headerName, payloadJson)
        if (result.success) {
            logRepository.updateLogStatus(
                logId = logId,
                status = DeliveryStatus.SUCCESS,
                httpCode = result.httpCode,
                latencyMs = result.latencyMs,
                errorMessage = null
            )
        } else {
            logRepository.updateLogStatus(
                logId = logId,
                status = DeliveryStatus.QUEUED,
                httpCode = result.httpCode,
                latencyMs = result.latencyMs,
                errorMessage = result.errorMessage
            )
            logRepository.enqueueWebhook(
                logId = logId,
                targetUrl = targetUrl,
                eventType = eventName,
                payloadJson = payloadJson,
                httpCode = result.httpCode,
                errorMessage = result.errorMessage
            )
            enqueueRetryWorker(replaceExisting = false)
        }
    }

    companion object {
        private const val TAG = "WebhookDispatcher"
    }
}
