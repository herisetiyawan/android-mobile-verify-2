package com.okecity.smscallgateway.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.ActivityLog
import com.okecity.smscallgateway.domain.model.DeliveryStatus

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "address") val address: String?,
    @ColumnInfo(name = "sim_slot") val simSlot: Int?,
    @ColumnInfo(name = "http_code") val httpCode: Int?,
    @ColumnInfo(name = "latency_ms") val latencyMs: Long?,
    @ColumnInfo(name = "payload_preview") val payloadPreview: String,
    @ColumnInfo(name = "error_message") val errorMessage: String?,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
) {
    fun toDomain(): ActivityLog = ActivityLog(
        id = id,
        eventType = runCatching { ActivityEventType.valueOf(eventType) }.getOrDefault(ActivityEventType.SYSTEM),
        status = runCatching { DeliveryStatus.valueOf(status) }.getOrDefault(DeliveryStatus.PENDING),
        title = title,
        address = address,
        simSlot = simSlot,
        httpCode = httpCode,
        latencyMs = latencyMs,
        payloadPreview = payloadPreview,
        errorMessage = errorMessage,
        createdAtMs = createdAtMs
    )
}
