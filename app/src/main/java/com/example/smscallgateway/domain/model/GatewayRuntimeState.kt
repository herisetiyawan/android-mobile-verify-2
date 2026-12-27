package com.example.smscallgateway.domain.model

data class GatewayRuntimeState(
    val isServiceRunning: Boolean = false,
    val isServerRunning: Boolean = false,
    val serverPort: Int = 8080,
    val localIpAddress: String = "Unavailable",
    val startedAtElapsedRealtimeMs: Long = 0L,
    val isWakeLockHeld: Boolean = false,
    val isWifiLockHeld: Boolean = false,
    val lastError: String? = null
)
