package com.okecity.smscallgateway.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.okecity.smscallgateway.MainActivity
import com.okecity.smscallgateway.data.model.MessageStatusUpdateDto
import com.okecity.smscallgateway.data.model.PendingMessageDto
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.IsoTimestamp
import com.okecity.smscallgateway.server.SmsSender
import dagger.hilt.android.AndroidEntryPoint
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

@AndroidEntryPoint
class PollingForegroundService : Service() {

    @Inject lateinit var preferencesRepository: GatewayPreferencesRepository
    @Inject lateinit var logRepository: GatewayLogRepository
    @Inject lateinit var httpClient: HttpClient
    @Inject lateinit var json: Json
    @Inject lateinit var smsSender: SmsSender

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startPollingLoop()
            ACTION_STOP -> stopServiceSelf()
        }
        return START_STICKY
    }

    @SuppressLint("WakelockTimeout")
    private fun startPollingLoop() {
        if (pollingJob?.isActive == true) return

        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Smscallgateway::PollingWakeLock"
        ).apply {
            acquire()
        }

        startForeground(NOTIFICATION_ID, createNotification("Task polling active..."))

        pollingJob = serviceScope.launch {
            Log.i(TAG, "PollingForegroundService loop started.")
            while (isActive) {
                var currentIntervalSeconds = 10L
                try {
                    val settings = preferencesRepository.getSnapshot()
                    val pullUrl = settings.pollingBaseUrl.trim()
                    val headerName = settings.pollingHeaderName.ifBlank { "X-Polling-Secret" }
                    val secret = settings.pollingSecret.trim()
                    currentIntervalSeconds = settings.pollingIntervalSeconds.coerceAtLeast(3L)

                    if (settings.pollingEnabled && pullUrl.isNotBlank()) {
                        pollAndQueueMessages(pullUrl, headerName, secret)
                        processSmsQueue(pullUrl, headerName, secret)
                    } else if (pullUrl.isBlank()) {
                        processSmsQueue(null, headerName, secret)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error in polling cycle", e)
                }

                delay(currentIntervalSeconds * 1000L)
            }
        }
    }

    private suspend fun pollAndQueueMessages(pullUrl: String, headerName: String, secret: String) {
        val targetUrl = pullUrl.trim()
        try {
            Log.i(TAG, "Polling GET $targetUrl")
            val response = httpClient.get(targetUrl) {
                if (secret.isNotBlank()) {
                    header(headerName.ifBlank { "X-Polling-Secret" }, secret)
                }
            }

            val statusCode = response.status.value
            if (statusCode !in 200..299) {
                Log.w(TAG, "Polling endpoint returned HTTP $statusCode from $targetUrl")
                logRepository.insertLog(
                    eventType = ActivityEventType.SYSTEM,
                    status = DeliveryStatus.FAILED,
                    title = "Polling HTTP $statusCode",
                    payloadPreview = "URL: $targetUrl\nHTTP $statusCode ${response.status.description}"
                )
                return
            }

            val bodyText = response.bodyAsText().trim()
            val messages: List<PendingMessageDto> = when {
                bodyText.isBlank() || bodyText == "[]" || bodyText == "null" -> emptyList()
                else -> try {
                    json.decodeFromString<List<PendingMessageDto>>(bodyText)
                } catch (_: Exception) {
                    try {
                        listOf(json.decodeFromString<PendingMessageDto>(bodyText))
                    } catch (_: Exception) {
                        Log.d(TAG, "Unparseable 200 OK body from $targetUrl: $bodyText")
                        emptyList()
                    }
                }
            }

            if (messages.isEmpty()) {
                Log.d(TAG, "Poll response: 0 pending tasks from $targetUrl (HTTP 200 OK)")
                return
            }

            Log.i(TAG, "Fetched ${messages.size} task(s) from $targetUrl")

            val smsMessages = messages.filter { it.type.equals("SMS", ignoreCase = true) }
            val otherMessages = messages.filter { !it.type.equals("SMS", ignoreCase = true) }

            if (smsMessages.isNotEmpty()) {
                val queuedCount = logRepository.enqueueSmsBatch(smsMessages)
                if (queuedCount > 0) {
                    Log.i(TAG, "Enqueued $queuedCount new SMS task(s) to background database queue")
                    logRepository.insertLog(
                        eventType = ActivityEventType.SYSTEM,
                        status = DeliveryStatus.SUCCESS,
                        title = "Queued $queuedCount SMS task(s)",
                        payloadPreview = "Pulled from endpoint: $targetUrl. Added to background queue."
                    )
                }
            }

            for (msg in otherMessages) {
                if (msg.type.equals("CALL", ignoreCase = true)) {
                    Log.i(TAG, "Call task received for ${msg.recipient}")
                    reportTaskStatus(targetUrl, msg.id, success = true, errorDetails = null, headerName = headerName, secret = secret)
                } else {
                    Log.w(TAG, "Unknown task type received: ${msg.type}")
                    reportTaskStatus(targetUrl, msg.id, success = false, errorDetails = "Unknown task type: ${msg.type}", headerName = headerName, secret = secret)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch pending messages from $targetUrl: ${e.localizedMessage}")
            logRepository.insertLog(
                eventType = ActivityEventType.SYSTEM,
                status = DeliveryStatus.FAILED,
                title = "Polling fetch error",
                payloadPreview = "URL: $targetUrl\nError: ${e.localizedMessage}"
            )
        }
    }

    private suspend fun processSmsQueue(pullUrl: String?, headerName: String, secret: String) {
        val pendingItems = logRepository.getPendingSms(limit = 20)
        if (pendingItems.isEmpty()) return

        Log.i(TAG, "Processing ${pendingItems.size} queued SMS item(s) in background...")

        for (item in pendingItems) {
            logRepository.updateSmsQueueStatus(item.id, status = "PROCESSING")

            var success = false
            var errorDetails: String? = null

            try {
                val result = smsSender.sendSms(
                    to = item.recipient,
                    message = item.messageBody,
                    simSlot = item.simSlot
                )
                success = result.success
                errorDetails = result.error
            } catch (e: Exception) {
                errorDetails = e.localizedMessage ?: "SMS send failed"
                Log.e(TAG, "Error sending queued SMS ID ${item.id}", e)
            }

            val remoteId = item.remoteId
            if (success) {
                logRepository.updateSmsQueueStatus(item.id, status = "SUCCESS")
                logRepository.deleteQueuedSms(item.id)

                if (!pullUrl.isNullOrBlank() && !remoteId.isNullOrBlank()) {
                    reportTaskStatus(pullUrl, remoteId, success = true, errorDetails = null, headerName = headerName, secret = secret)
                }
            } else {
                val nextRetry = item.retryCount + 1
                if (nextRetry >= MAX_RETRIES) {
                    logRepository.updateSmsQueueStatus(
                        id = item.id,
                        status = "FAILED",
                        retryCount = nextRetry,
                        errorMessage = errorDetails
                    )
                    if (!pullUrl.isNullOrBlank() && !remoteId.isNullOrBlank()) {
                        reportTaskStatus(pullUrl, remoteId, success = false, errorDetails = errorDetails, headerName = headerName, secret = secret)
                    }
                } else {
                    logRepository.updateSmsQueueStatus(
                        id = item.id,
                        status = "QUEUED",
                        retryCount = nextRetry,
                        errorMessage = errorDetails
                    )
                }
            }
        }
    }

    private suspend fun reportTaskStatus(
        pullUrl: String?,
        remoteId: String?,
        success: Boolean,
        errorDetails: String?,
        headerName: String,
        secret: String
    ) {
        if (pullUrl.isNullOrBlank() || remoteId.isNullOrBlank()) return
        val targetUrl = pullUrl.trim()
        val payload = MessageStatusUpdateDto(
            id = remoteId,
            status = if (success) "SUCCESS" else "FAILED",
            details = errorDetails,
            processedAt = IsoTimestamp.nowIsoUtc()
        )

        try {
            val response = httpClient.patch(targetUrl) {
                contentType(ContentType.Application.Json)
                if (secret.isNotBlank()) {
                    header(headerName.ifBlank { "X-Polling-Secret" }, secret)
                }
                setBody(payload)
            }
            Log.i(TAG, "Reported status for task $remoteId (${payload.status}, HTTP ${response.status.value}) to $targetUrl")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to report status for remote task $remoteId to $targetUrl", e)
        }
    }

    private fun stopServiceSelf() {
        pollingJob?.cancel()
        pollingJob = null
        try {
            wakeLock?.release()
        } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Log.i(TAG, "PollingForegroundService stopped.")
    }

    override fun onDestroy() {
        serviceScope.cancel()
        stopServiceSelf()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gateway Task Polling",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the background polling worker active"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(contentText: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SMS & Call Gateway Polling")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_rotate)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.okecity.smscallgateway.ACTION_START_POLLING"
        const val ACTION_STOP = "com.okecity.smscallgateway.ACTION_STOP_POLLING"
        private const val CHANNEL_ID = "polling_service_channel"
        private const val NOTIFICATION_ID = 2001
        private const val MAX_RETRIES = 3
        private const val TAG = "PollingService"
    }
}
