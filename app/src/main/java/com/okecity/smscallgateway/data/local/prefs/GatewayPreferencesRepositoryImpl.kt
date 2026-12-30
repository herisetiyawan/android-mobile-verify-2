package com.okecity.smscallgateway.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.okecity.smscallgateway.domain.model.GatewaySettings
import com.okecity.smscallgateway.domain.model.ThemeMode
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.ApiKeyGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GatewayPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : GatewayPreferencesRepository {

    private object Keys {
        val WEBHOOK_URL = stringPreferencesKey("webhook_url")
        val WEBHOOK_SECRET = stringPreferencesKey("webhook_secret")
        val WEBHOOK_HEADER_NAME = stringPreferencesKey("webhook_header_name")
        val SERVER_PORT = intPreferencesKey("server_port")
        val API_KEY = stringPreferencesKey("api_key")
        val SMS_FORWARDING_ENABLED = booleanPreferencesKey("sms_forwarding_enabled")
        val CALL_FORWARDING_ENABLED = booleanPreferencesKey("call_forwarding_enabled")
        val OUTGOING_API_ENABLED = booleanPreferencesKey("outgoing_api_enabled")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val GATEWAY_DESIRED_RUNNING = booleanPreferencesKey("gateway_desired_running")
        val POLLING_BASE_URL = stringPreferencesKey("polling_base_url")
        val POLLING_HEADER_NAME = stringPreferencesKey("polling_header_name")
        val POLLING_SECRET = stringPreferencesKey("polling_secret")
        val POLLING_INTERVAL_SECONDS = longPreferencesKey("polling_interval_seconds")
        val POLLING_ENABLED = booleanPreferencesKey("polling_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    override val settings: Flow<GatewaySettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toGatewaySettings() }

    override suspend fun getSnapshot(): GatewaySettings = settings.first()

    override suspend fun updateWebhookUrl(url: String) {
        dataStore.edit { it[Keys.WEBHOOK_URL] = url.trim() }
    }

    override suspend fun updateWebhookSecret(secret: String) {
        dataStore.edit { it[Keys.WEBHOOK_SECRET] = secret.trim() }
    }

    override suspend fun updateWebhookHeaderName(headerName: String) {
        val sanitized = headerName.trim().ifBlank { "X-Webhook-Secret" }
        dataStore.edit { it[Keys.WEBHOOK_HEADER_NAME] = sanitized }
    }

    override suspend fun updateServerPort(port: Int) {
        val clamped = port.coerceIn(1024, 65535)
        dataStore.edit { it[Keys.SERVER_PORT] = clamped }
    }

    override suspend fun updateApiKey(apiKey: String) {
        dataStore.edit { it[Keys.API_KEY] = apiKey.trim() }
    }

    override suspend fun setSmsForwardingEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SMS_FORWARDING_ENABLED] = enabled }
    }

    override suspend fun setCallForwardingEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.CALL_FORWARDING_ENABLED] = enabled }
    }

    override suspend fun setOutgoingApiEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.OUTGOING_API_ENABLED] = enabled }
    }

    override suspend fun setAutoStartOnBoot(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_START_ON_BOOT] = enabled }
    }

    override suspend fun setGatewayDesiredRunning(running: Boolean) {
        dataStore.edit { it[Keys.GATEWAY_DESIRED_RUNNING] = running }
    }

    override suspend fun updatePollingBaseUrl(url: String) {
        dataStore.edit { it[Keys.POLLING_BASE_URL] = url.trim() }
    }

    override suspend fun updatePollingHeaderName(headerName: String) {
        val sanitized = headerName.trim().ifBlank { "X-Polling-Secret" }
        dataStore.edit { it[Keys.POLLING_HEADER_NAME] = sanitized }
    }

    override suspend fun updatePollingSecret(secret: String) {
        dataStore.edit { it[Keys.POLLING_SECRET] = secret.trim() }
    }

    override suspend fun updatePollingIntervalSeconds(seconds: Long) {
        dataStore.edit { it[Keys.POLLING_INTERVAL_SECONDS] = seconds.coerceAtLeast(3L) }
    }

    override suspend fun setPollingEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.POLLING_ENABLED] = enabled }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    override suspend fun ensureApiKeyInitialized(): String {
        var result = ""
        dataStore.edit { prefs ->
            val existing = prefs[Keys.API_KEY]
            if (existing.isNullOrBlank()) {
                val generated = ApiKeyGenerator.generate()
                prefs[Keys.API_KEY] = generated
                result = generated
            } else {
                result = existing
            }
        }
        return result
    }

    private fun Preferences.toGatewaySettings(): GatewaySettings {
        val themeRaw = this[Keys.THEME_MODE]
        val themeMode = runCatching { ThemeMode.valueOf(themeRaw ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        return GatewaySettings(
            webhookUrl = this[Keys.WEBHOOK_URL].orEmpty(),
            webhookSecret = this[Keys.WEBHOOK_SECRET].orEmpty(),
            webhookHeaderName = this[Keys.WEBHOOK_HEADER_NAME] ?: "X-Webhook-Secret",
            serverPort = this[Keys.SERVER_PORT] ?: 8080,
            apiKey = this[Keys.API_KEY].orEmpty(),
            smsForwardingEnabled = this[Keys.SMS_FORWARDING_ENABLED] ?: true,
            callForwardingEnabled = this[Keys.CALL_FORWARDING_ENABLED] ?: true,
            outgoingApiEnabled = this[Keys.OUTGOING_API_ENABLED] ?: true,
            autoStartOnBoot = this[Keys.AUTO_START_ON_BOOT] ?: true,
            gatewayDesiredRunning = this[Keys.GATEWAY_DESIRED_RUNNING] ?: false,
            pollingBaseUrl = this[Keys.POLLING_BASE_URL].orEmpty(),
            pollingHeaderName = this[Keys.POLLING_HEADER_NAME] ?: "X-Polling-Secret",
            pollingSecret = this[Keys.POLLING_SECRET].orEmpty(),
            pollingIntervalSeconds = this[Keys.POLLING_INTERVAL_SECONDS] ?: 10L,
            pollingEnabled = this[Keys.POLLING_ENABLED] ?: false,
            themeMode = themeMode
        )
    }
}
