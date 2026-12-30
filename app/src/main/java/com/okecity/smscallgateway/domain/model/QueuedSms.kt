package com.okecity.smscallgateway.domain.model

data class QueuedSms(
    val id: Long = 0L,
    val remoteId: String?,
    val recipient: String,
    val messageBody: String,
    val simSlot: Int? = null,
    val status: String = "QUEUED",
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)
