package com.okecity.smscallgateway.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.okecity.smscallgateway.domain.model.QueuedSms

@Entity(
    tableName = "sms_queue",
    indices = [Index(value = ["remote_id"], unique = true)]
)
data class SmsQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "remote_id") val remoteId: String?,
    @ColumnInfo(name = "recipient") val recipient: String,
    @ColumnInfo(name = "message_body") val messageBody: String,
    @ColumnInfo(name = "sim_slot") val simSlot: Int? = null,
    @ColumnInfo(name = "status") val status: String = "QUEUED",
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long
) {
    fun toDomain(): QueuedSms = QueuedSms(
        id = id,
        remoteId = remoteId,
        recipient = recipient,
        messageBody = messageBody,
        simSlot = simSlot,
        status = status,
        retryCount = retryCount,
        errorMessage = errorMessage,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )

    companion object {
        fun fromDomain(domain: QueuedSms): SmsQueueEntity = SmsQueueEntity(
            id = domain.id,
            remoteId = domain.remoteId,
            recipient = domain.recipient,
            messageBody = domain.messageBody,
            simSlot = domain.simSlot,
            status = domain.status,
            retryCount = domain.retryCount,
            errorMessage = domain.errorMessage,
            createdAtMs = domain.createdAtMs,
            updatedAtMs = domain.updatedAtMs
        )
    }
}
