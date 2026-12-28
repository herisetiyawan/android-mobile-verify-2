package com.okecity.smscallgateway.domain.model

data class WebhookTestResult(
    val success: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val message: String
)
