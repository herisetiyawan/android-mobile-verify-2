package com.okecity.smscallgateway.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.okecity.smscallgateway.domain.model.QueuedWebhook

@Entity(tableName = "webhook_queue")
data class WebhookQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "log_id") val logId: Long?,
    @ColumnInfo(name = "target_url") val targetUrl: String,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "last_http_code") val lastHttpCode: Int? = null,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "next_retry_at_ms") val nextRetryAtMs: Long
) {
    fun toDomain(): QueuedWebhook = QueuedWebhook(
        id = id,
        logId = logId,
        targetUrl = targetUrl,
        eventType = eventType,
        payloadJson = payloadJson,
        retryCount = retryCount,
        lastHttpCode = lastHttpCode,
        lastError = lastError,
        createdAtMs = createdAtMs,
        nextRetryAtMs = nextRetryAtMs
    )
}
