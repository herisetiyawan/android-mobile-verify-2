package com.okecity.smscallgateway.ui.config

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.okecity.smscallgateway.data.remote.WebhookDispatcher
import com.okecity.smscallgateway.domain.model.GatewaySettings
import com.okecity.smscallgateway.domain.model.WebhookTestResult
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.ApiKeyGenerator
import com.okecity.smscallgateway.service.GatewayServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConfigUiState(
    val settings: GatewaySettings = GatewaySettings(),
    val webhookUrlInput: String = "",
    val webhookSecretInput: String = "",
    val webhookHeaderInput: String = "X-Webhook-Secret",
    val portInput: String = "8080",
    val pollingBaseUrlInput: String = "",
    val pollingHeaderInput: String = "X-Polling-Secret",
    val pollingSecretInput: String = "",
    val pollingIntervalInput: String = "10",
    val isTestingWebhook: Boolean = false,
    val isValidatingPolling: Boolean = false,
    val testResult: WebhookTestResult? = null,
    val saveMessage: String? = null
)

@HiltViewModel
class ConfigViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferencesRepository: GatewayPreferencesRepository,
    private val webhookDispatcher: WebhookDispatcher,
    private val httpClient: HttpClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConfigUiState())
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    private var initializedInputs = false

    init {
        viewModelScope.launch {
            preferencesRepository.ensureApiKeyInitialized()
            preferencesRepository.settings.collect { settings ->
                _uiState.update { current ->
                    if (!initializedInputs) {
                        initializedInputs = true
                        current.copy(
                            settings = settings,
                            webhookUrlInput = settings.webhookUrl,
                            webhookSecretInput = settings.webhookSecret,
                            webhookHeaderInput = settings.webhookHeaderName,
                            portInput = settings.serverPort.toString(),
                            pollingBaseUrlInput = settings.pollingBaseUrl,
                            pollingHeaderInput = settings.pollingHeaderName,
                            pollingSecretInput = settings.pollingSecret,
                            pollingIntervalInput = settings.pollingIntervalSeconds.toString()
                        )
                    } else {
                        current.copy(settings = settings)
                    }
                }
            }
        }
    }

    fun onWebhookUrlChange(value: String) {
        _uiState.update { it.copy(webhookUrlInput = value, testResult = null, saveMessage = null) }
    }

    fun onWebhookSecretChange(value: String) {
        _uiState.update { it.copy(webhookSecretInput = value, saveMessage = null) }
    }

    fun onWebhookHeaderChange(value: String) {
        _uiState.update { it.copy(webhookHeaderInput = value, saveMessage = null) }
    }

    fun onPortChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(portInput = digitsOnly, saveMessage = null) }
    }

    fun onPollingBaseUrlChange(value: String) {
        _uiState.update { it.copy(pollingBaseUrlInput = value, saveMessage = null) }
    }

    fun onPollingHeaderChange(value: String) {
        _uiState.update { it.copy(pollingHeaderInput = value, saveMessage = null) }
    }

    fun onPollingSecretChange(value: String) {
        _uiState.update { it.copy(pollingSecretInput = value, saveMessage = null) }
    }

    fun onPollingIntervalChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(4)
        _uiState.update { it.copy(pollingIntervalInput = digitsOnly, saveMessage = null) }
    }

    fun setPollingEnabled(enabled: Boolean) {
        if (!enabled) {
            viewModelScope.launch {
                preferencesRepository.setPollingEnabled(false)
                _uiState.update { it.copy(saveMessage = "Polling worker disabled") }
            }
            return
        }
        validateAndSavePollingSettings(enabled = true)
    }

    fun savePollingSettings() {
        validateAndSavePollingSettings(enabled = null)
    }

    private fun validateAndSavePollingSettings(enabled: Boolean?) {
        val state = _uiState.value
        val url = state.pollingBaseUrlInput.trim()
        if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            _uiState.update { it.copy(saveMessage = "Invalid URL: Must start with http:// or https://") }
            return
        }
        val headerName = state.pollingHeaderInput.trim().ifBlank { "X-Polling-Secret" }
        val secret = state.pollingSecretInput.trim()
        val interval = state.pollingIntervalInput.toLongOrNull()?.coerceAtLeast(3L) ?: 10L

        viewModelScope.launch {
            _uiState.update { it.copy(isValidatingPolling = true, saveMessage = null) }
            try {
                val response = httpClient.get(url) {
                    if (secret.isNotBlank()) {
                        header(headerName, secret)
                    }
                }
                val code = response.status.value
                if (code == 200) {
                    preferencesRepository.updatePollingBaseUrl(url)
                    preferencesRepository.updatePollingHeaderName(headerName)
                    preferencesRepository.updatePollingSecret(secret)
                    preferencesRepository.updatePollingIntervalSeconds(interval)
                    if (enabled != null) {
                        preferencesRepository.setPollingEnabled(enabled)
                    }
                    val targetEnabled = enabled ?: state.settings.pollingEnabled
                    _uiState.update {
                        it.copy(
                            isValidatingPolling = false,
                            pollingIntervalInput = interval.toString(),
                            saveMessage = "HTTP 200 OK: Polling settings validated & saved"
                        )
                    }
                    if (targetEnabled) {
                        GatewayServiceController.start(context)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isValidatingPolling = false,
                            saveMessage = "Validation failed: Endpoint returned HTTP $code (${response.status.description}). Changes NOT saved."
                        )
                    }
                }
            } catch (e: Exception) {
                val errorMsg = e.localizedMessage ?: e::class.java.simpleName
                _uiState.update {
                    it.copy(
                        isValidatingPolling = false,
                        saveMessage = "Validation failed: Unable to connect ($errorMsg). Changes NOT saved."
                    )
                }
            }
        }
    }

    fun saveWebhookSettings() {
        val state = _uiState.value
        viewModelScope.launch {
            preferencesRepository.updateWebhookUrl(state.webhookUrlInput)
            preferencesRepository.updateWebhookSecret(state.webhookSecretInput)
            preferencesRepository.updateWebhookHeaderName(state.webhookHeaderInput)
            _uiState.update { it.copy(saveMessage = "Webhook settings saved") }
        }
    }

    fun saveServerPort() {
        val parsed = _uiState.value.portInput.toIntOrNull()
        if (parsed == null || parsed !in 1024..65535) {
            _uiState.update { it.copy(saveMessage = "Port must be between 1024 and 65535") }
            return
        }
        viewModelScope.launch {
            preferencesRepository.updateServerPort(parsed)
            _uiState.update { it.copy(portInput = parsed.toString(), saveMessage = "Server port saved ($parsed)") }
        }
    }

    fun regenerateApiKey() {
        val newKey = ApiKeyGenerator.generate()
        viewModelScope.launch {
            preferencesRepository.updateApiKey(newKey)
            _uiState.update { it.copy(saveMessage = "New Bearer API Key generated") }
        }
    }

    fun testWebhook() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingWebhook = true, testResult = null) }
            val result = webhookDispatcher.sendTestPing(
                targetUrl = state.webhookUrlInput,
                secret = state.webhookSecretInput,
                headerName = state.webhookHeaderInput
            )
            _uiState.update { it.copy(isTestingWebhook = false, testResult = result) }
        }
    }

    fun setSmsForwardingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSmsForwardingEnabled(enabled) }
    }

    fun setCallForwardingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCallForwardingEnabled(enabled) }
    }

    fun setOutgoingApiEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setOutgoingApiEnabled(enabled) }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoStartOnBoot(enabled) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(saveMessage = null) }
    }
}
