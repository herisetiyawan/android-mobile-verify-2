package com.example.smscallgateway.domain.model

data class DashboardStats(
    val smsReceived24h: Int = 0,
    val smsSent24h: Int = 0,
    val callsForwarded24h: Int = 0,
    val queuedOrFailed24h: Int = 0
)
