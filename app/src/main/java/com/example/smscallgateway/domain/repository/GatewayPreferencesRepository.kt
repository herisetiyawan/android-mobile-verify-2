package com.example.smscallgateway.domain.repository

import com.example.smscallgateway.domain.model.GatewaySettings
import com.example.smscallgateway.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface GatewayPreferencesRepository {
    val settings: Flow<GatewaySettings>

    suspend fun getSnapshot(): GatewaySettings
    suspend fun updateWebhookUrl(url: String)
    suspend fun updateWebhookSecret(secret: String)
    suspend fun updateWebhookHeaderName(headerName: String)
    suspend fun updateServerPort(port: Int)
    suspend fun updateApiKey(apiKey: String)
    suspend fun setSmsForwardingEnabled(enabled: Boolean)
    suspend fun setCallForwardingEnabled(enabled: Boolean)
    suspend fun setOutgoingApiEnabled(enabled: Boolean)
    suspend fun setAutoStartOnBoot(enabled: Boolean)
    suspend fun setGatewayDesiredRunning(running: Boolean)
    suspend fun updateThemeMode(themeMode: ThemeMode)
    suspend fun ensureApiKeyInitialized(): String
}
