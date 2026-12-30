package com.okecity.smscallgateway.data.repository

import com.okecity.smscallgateway.data.local.db.ActivityLogDao
import com.okecity.smscallgateway.data.local.db.ActivityLogEntity
import com.okecity.smscallgateway.data.local.db.SmsQueueDao
import com.okecity.smscallgateway.data.local.db.SmsQueueEntity
import com.okecity.smscallgateway.data.local.db.WebhookQueueDao
import com.okecity.smscallgateway.data.local.db.WebhookQueueEntity
import com.okecity.smscallgateway.data.model.PendingMessageDto
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.ActivityLog
import com.okecity.smscallgateway.domain.model.DashboardStats
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.model.QueuedSms
import com.okecity.smscallgateway.domain.model.QueuedWebhook
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GatewayLogRepositoryImpl @Inject constructor(
    private val activityLogDao: ActivityLogDao,
    private val webhookQueueDao: WebhookQueueDao,
    private val smsQueueDao: SmsQueueDao
) : GatewayLogRepository {

    override fun observeRecentLogs(limit: Int): Flow<List<ActivityLog>> =
        activityLogDao.observeRecent(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeQueuedWebhooks(): Flow<List<QueuedWebhook>> =
        webhookQueueDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeQueuedSms(): Flow<List<QueuedSms>> =
        smsQueueDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeDashboardStats(): Flow<DashboardStats> {
        val since24h = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        val totalQueueFlow = combine(
            webhookQueueDao.observeCount(),
            smsQueueDao.observeQueuedCount()
        ) { wCount, sCount -> wCount + sCount }

        return combine(
            activityLogDao.observeCountByTypeSince(ActivityEventType.SMS_INCOMING.name, since24h),
            activityLogDao.observeCountByTypeSince(ActivityEventType.SMS_OUTGOING.name, since24h),
            activityLogDao.observeCountByTypeSince(ActivityEventType.CALL_INCOMING.name, since24h),
            activityLogDao.observeFailedOrQueuedSince(since24h),
            totalQueueFlow
        ) { smsIn, smsOut, calls, failedLogs, totalQueueSize ->
            DashboardStats(
                smsReceived24h = smsIn,
                smsSent24h = smsOut,
                callsForwarded24h = calls,
                queuedOrFailed24h = maxOf(failedLogs, totalQueueSize)
            )
        }
    }

    override suspend fun insertLog(
        eventType: ActivityEventType,
        status: DeliveryStatus,
        title: String,
        address: String?,
        simSlot: Int?,
        httpCode: Int?,
        latencyMs: Long?,
        payloadPreview: String,
        errorMessage: String?
    ): Long {
        return activityLogDao.insert(
            ActivityLogEntity(
                eventType = eventType.name,
                status = status.name,
                title = title,
                address = address,
                simSlot = simSlot,
                httpCode = httpCode,
                latencyMs = latencyMs,
                payloadPreview = payloadPreview.take(1000),
                errorMessage = errorMessage,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun updateLogStatus(
        logId: Long,
        status: DeliveryStatus,
        httpCode: Int?,
        latencyMs: Long?,
        errorMessage: String?
    ) {
        activityLogDao.updateStatus(
            logId = logId,
            status = status.name,
            httpCode = httpCode,
            latencyMs = latencyMs,
            errorMessage = errorMessage
        )
    }

    override suspend fun enqueueWebhook(
        logId: Long?,
        targetUrl: String,
        eventType: String,
        payloadJson: String,
        httpCode: Int?,
        errorMessage: String?
    ): Long {
        val now = System.currentTimeMillis()
        return webhookQueueDao.insert(
            WebhookQueueEntity(
                logId = logId,
                targetUrl = targetUrl,
                eventType = eventType,
                payloadJson = payloadJson,
                retryCount = 0,
                lastHttpCode = httpCode,
                lastError = errorMessage,
                createdAtMs = now,
                nextRetryAtMs = now + 30_000L
            )
        )
    }

    override suspend fun getPendingWebhooks(limit: Int): List<QueuedWebhook> =
        webhookQueueDao.getPending(limit).map { it.toDomain() }

    override suspend fun deleteQueuedWebhook(id: Long) {
        webhookQueueDao.deleteById(id)
    }

    override suspend fun markQueuedWebhookAttempt(
        id: Long,
        retryCount: Int,
        httpCode: Int?,
        errorMessage: String?,
        nextRetryAtMs: Long
    ) {
        webhookQueueDao.updateAttempt(
            id = id,
            retryCount = retryCount,
            httpCode = httpCode,
            errorMessage = errorMessage,
            nextRetryAtMs = nextRetryAtMs
        )
    }

    override suspend fun enqueueSms(
        remoteId: String?,
        recipient: String,
        messageBody: String,
        simSlot: Int?
    ): Long {
        val now = System.currentTimeMillis()
        return smsQueueDao.insert(
            SmsQueueEntity(
                remoteId = remoteId,
                recipient = recipient,
                messageBody = messageBody,
                simSlot = simSlot,
                status = "QUEUED",
                retryCount = 0,
                errorMessage = null,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
    }

    override suspend fun enqueueSmsBatch(messages: List<PendingMessageDto>): Int {
        val now = System.currentTimeMillis()
        val entities = messages.mapNotNull { msg ->
            val recipient = msg.recipient.trim()
            val body = msg.messageBody.orEmpty()
            if (recipient.isBlank() || body.isBlank()) null
            else SmsQueueEntity(
                remoteId = msg.id.ifBlank { null },
                recipient = recipient,
                messageBody = body,
                simSlot = msg.simSlot,
                status = "QUEUED",
                retryCount = 0,
                errorMessage = null,
                createdAtMs = now,
                updatedAtMs = now
            )
        }
        if (entities.isEmpty()) return 0
        val insertedIds = smsQueueDao.insertAllIgnore(entities)
        return insertedIds.count { it > 0L }
    }

    override suspend fun getPendingSms(limit: Int): List<QueuedSms> =
        smsQueueDao.getPending(limit).map { it.toDomain() }

    override suspend fun updateSmsQueueStatus(
        id: Long,
        status: String,
        retryCount: Int,
        errorMessage: String?
    ) {
        smsQueueDao.updateStatus(
            id = id,
            status = status,
            retryCount = retryCount,
            errorMessage = errorMessage,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    override suspend fun deleteQueuedSms(id: Long) {
        smsQueueDao.deleteById(id)
    }

    override suspend fun deleteCompletedSmsQueue() {
        smsQueueDao.deleteCompleted()
    }

    override suspend fun clearLogs() {
        activityLogDao.deleteAll()
        smsQueueDao.deleteAll()
    }
}
