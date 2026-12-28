package com.okecity.smscallgateway.ui.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.okecity.smscallgateway.data.remote.WebhookDispatcher
import com.okecity.smscallgateway.domain.model.GatewaySettings
import com.okecity.smscallgateway.domain.model.WebhookTestResult
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.domain.util.ApiKeyGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val isTestingWebhook: Boolean = false,
    val testResult: WebhookTestResult? = null,
    val saveMessage: String? = null
)

@HiltViewModel
class ConfigViewModel @Inject constructor(
    private val preferencesRepository: GatewayPreferencesRepository,
    private val webhookDispatcher: WebhookDispatcher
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
                            portInput = settings.serverPort.toString()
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
