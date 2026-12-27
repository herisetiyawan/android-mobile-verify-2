package com.example.smscallgateway.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.smscallgateway.data.remote.WebhookDispatcher
import com.example.smscallgateway.domain.model.DeliveryStatus
import com.example.smscallgateway.domain.repository.GatewayLogRepository
import com.example.smscallgateway.domain.repository.GatewayPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.math.min
import kotlin.math.pow

@HiltWorker
class WebhookRetryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val logRepository: GatewayLogRepository,
    private val preferencesRepository: GatewayPreferencesRepository,
    private val webhookDispatcher: WebhookDispatcher
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val pending = logRepository.getPendingWebhooks(limit = 50)
        if (pending.isEmpty()) {
            return Result.success()
        }

        val settings = preferencesRepository.getSnapshot()
        var hasRemainingFailures = false

        for (item in pending) {
            val targetUrl = item.targetUrl.ifBlank { settings.webhookUrl }
            if (targetUrl.isBlank()) {
                continue
            }

            val postResult = webhookDispatcher.postJson(
                targetUrl = targetUrl,
                secret = settings.webhookSecret,
                headerName = settings.webhookHeaderName,
                payloadJson = item.payloadJson
            )

            if (postResult.success) {
                logRepository.deleteQueuedWebhook(item.id)
                item.logId?.let { logId ->
                    logRepository.updateLogStatus(
                        logId = logId,
                        status = DeliveryStatus.SUCCESS,
                        httpCode = postResult.httpCode,
                        latencyMs = postResult.latencyMs,
                        errorMessage = null
                    )
                }
            } else {
                val nextRetryCount = item.retryCount + 1
                if (nextRetryCount >= MAX_RETRIES) {
                    Log.w(TAG, "Webhook ${item.id} exceeded max retries ($MAX_RETRIES); marking failed.")
                    logRepository.deleteQueuedWebhook(item.id)
                    item.logId?.let { logId ->
                        logRepository.updateLogStatus(
                            logId = logId,
                            status = DeliveryStatus.FAILED,
                            httpCode = postResult.httpCode,
                            latencyMs = postResult.latencyMs,
                            errorMessage = "Max retries reached: ${postResult.errorMessage}"
                        )
                    }
                } else {
                    val backoffSeconds = min(
                        MAX_BACKOFF_SECONDS,
                        BASE_BACKOFF_SECONDS * 2.0.pow(nextRetryCount.toDouble()).toLong()
                    )
                    logRepository.markQueuedWebhookAttempt(
                        id = item.id,
                        retryCount = nextRetryCount,
                        httpCode = postResult.httpCode,
                        errorMessage = postResult.errorMessage,
                        nextRetryAtMs = System.currentTimeMillis() + backoffSeconds * 1000L
                    )
                    item.logId?.let { logId ->
                        logRepository.updateLogStatus(
                            logId = logId,
                            status = DeliveryStatus.QUEUED,
                            httpCode = postResult.httpCode,
                            latencyMs = postResult.latencyMs,
                            errorMessage = "Retry #$nextRetryCount failed: ${postResult.errorMessage}"
                        )
                    }
                    hasRemainingFailures = true
                }
            }
        }

        return if (hasRemainingFailures) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "webhook_retry_queue_work"
        private const val TAG = "WebhookRetryWorker"
        private const val MAX_RETRIES = 8
        private const val BASE_BACKOFF_SECONDS = 30L
        private const val MAX_BACKOFF_SECONDS = 3600L // 1 hour cap
    }
}
