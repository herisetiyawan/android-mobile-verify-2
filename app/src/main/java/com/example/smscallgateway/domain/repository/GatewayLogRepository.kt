package com.example.smscallgateway.domain.repository

import com.example.smscallgateway.domain.model.ActivityEventType
import com.example.smscallgateway.domain.model.ActivityLog
import com.example.smscallgateway.domain.model.DashboardStats
import com.example.smscallgateway.domain.model.DeliveryStatus
import com.example.smscallgateway.domain.model.QueuedWebhook
import kotlinx.coroutines.flow.Flow

interface GatewayLogRepository {
    fun observeRecentLogs(limit: Int = 200): Flow<List<ActivityLog>>
    fun observeQueuedWebhooks(): Flow<List<QueuedWebhook>>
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

    suspend fun clearLogs()
}
