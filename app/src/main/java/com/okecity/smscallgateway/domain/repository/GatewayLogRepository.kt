package com.okecity.smscallgateway.domain.repository

import com.okecity.smscallgateway.data.model.PendingMessageDto
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.ActivityLog
import com.okecity.smscallgateway.domain.model.DashboardStats
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.model.QueuedSms
import com.okecity.smscallgateway.domain.model.QueuedWebhook
import kotlinx.coroutines.flow.Flow

interface GatewayLogRepository {
    fun observeRecentLogs(limit: Int = 200): Flow<List<ActivityLog>>
    fun observeQueuedWebhooks(): Flow<List<QueuedWebhook>>
    fun observeQueuedSms(): Flow<List<QueuedSms>>
    fun observeDashboardStats(): Flow<DashboardStats>

    suspend fun insertLog(
        eventType: ActivityEventType,
        status: DeliveryStatus,
        title: String,
        address: String? = null,
        simSlot: Int? = null,
        httpCode: Int? = null,
        latencyMs: Long? = null,
        payloadPreview: String,
        errorMessage: String? = null
    ): Long

    suspend fun updateLogStatus(
        logId: Long,
        status: DeliveryStatus,
        httpCode: Int? = null,
        latencyMs: Long? = null,
        errorMessage: String? = null
    )

    suspend fun enqueueWebhook(
        logId: Long?,
        targetUrl: String,
        eventType: String,
        payloadJson: String,
        httpCode: Int?,
        errorMessage: String?
    ): Long

    suspend fun getPendingWebhooks(limit: Int = 50): List<QueuedWebhook>
    suspend fun deleteQueuedWebhook(id: Long)
    suspend fun markQueuedWebhookAttempt(
        id: Long,
        retryCount: Int,
        httpCode: Int?,
        errorMessage: String?,
        nextRetryAtMs: Long
    )

    suspend fun enqueueSms(
        remoteId: String?,
        recipient: String,
        messageBody: String,
        simSlot: Int? = null
    ): Long

    suspend fun enqueueSmsBatch(messages: List<PendingMessageDto>): Int
    suspend fun getPendingSms(limit: Int = 50): List<QueuedSms>
    suspend fun updateSmsQueueStatus(
        id: Long,
        status: String,
        retryCount: Int = 0,
        errorMessage: String? = null
    )
    suspend fun deleteQueuedSms(id: Long)
    suspend fun deleteCompletedSmsQueue()

    suspend fun clearLogs()
}
