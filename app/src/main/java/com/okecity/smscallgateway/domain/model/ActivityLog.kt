package com.okecity.smscallgateway.domain.model

enum class ActivityEventType(val label: String) {
    SMS_INCOMING("Incoming SMS"),
    SMS_OUTGOING("Outgoing SMS"),
    CALL_INCOMING("Incoming Call"),
    WEBHOOK_TEST("Webhook Test"),
    SYSTEM("System")
}

enum class DeliveryStatus(val label: String) {
    SUCCESS("Success"),
    QUEUED("Queued"),
    FAILED("Failed"),
    PENDING("Pending")
}

data class ActivityLog(
    val id: Long = 0L,
    val eventType: ActivityEventType,
    val status: DeliveryStatus,
    val title: String,
    val address: String?,
    val simSlot: Int?,
    val httpCode: Int?,
    val latencyMs: Long?,
    val payloadPreview: String,
    val errorMessage: String?,
    val createdAtMs: Long
)

data class QueuedWebhook(
    val id: Long,
    val logId: Long?,
    val targetUrl: String,
    val eventType: String,
    val payloadJson: String,
    val retryCount: Int,
    val lastHttpCode: Int?,
    val lastError: String?,
    val createdAtMs: Long,
    val nextRetryAtMs: Long
)
