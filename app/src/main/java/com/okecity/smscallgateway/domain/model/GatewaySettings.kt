package com.okecity.smscallgateway.domain.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class GatewaySettings(
    val webhookUrl: String = "",
    val webhookSecret: String = "",
    val webhookHeaderName: String = "X-Webhook-Secret",
    val serverPort: Int = 8080,
    val apiKey: String = "",
    val smsForwardingEnabled: Boolean = true,
    val callForwardingEnabled: Boolean = true,
    val outgoingApiEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = true,
    val gatewayDesiredRunning: Boolean = false,
    val pollingBaseUrl: String = "",
    val pollingHeaderName: String = "X-Polling-Secret",
    val pollingSecret: String = "",
    val pollingIntervalSeconds: Long = 10L,
    val pollingEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)
