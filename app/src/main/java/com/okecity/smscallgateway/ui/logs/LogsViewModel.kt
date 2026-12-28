package com.okecity.smscallgateway.ui.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.okecity.smscallgateway.data.remote.WebhookDispatcher
import com.okecity.smscallgateway.domain.model.ActivityEventType
import com.okecity.smscallgateway.domain.model.ActivityLog
import com.okecity.smscallgateway.domain.model.DeliveryStatus
import com.okecity.smscallgateway.domain.model.QueuedWebhook
import com.okecity.smscallgateway.domain.repository.GatewayLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LogFilter(val label: String) {
    ALL("All"),
    SMS_IN("SMS In"),
    SMS_OUT("SMS Out"),
    CALLS("Calls"),
    ISSUES("Failed / Queued")
}

data class LogsUiState(
    val selectedFilter: LogFilter = LogFilter.ALL,
    val logs: List<ActivityLog> = emptyList(),
    val queuedWebhooks: List<QueuedWebhook> = emptyList(),
    val expandedLogId: Long? = null
)

@HiltViewModel
class LogsViewModel @Inject constructor(
    private val logRepository: GatewayLogRepository,
    private val webhookDispatcher: WebhookDispatcher
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(LogFilter.ALL)
    private val expandedLogId = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<LogsUiState> = combine(
        logRepository.observeRecentLogs(limit = 200),
        logRepository.observeQueuedWebhooks(),
        selectedFilter,
        expandedLogId
    ) { allLogs, queued, filter, expandedId ->
        val filtered = when (filter) {
            LogFilter.ALL -> allLogs
            LogFilter.SMS_IN -> allLogs.filter { it.eventType == ActivityEventType.SMS_INCOMING }
            LogFilter.SMS_OUT -> allLogs.filter { it.eventType == ActivityEventType.SMS_OUTGOING }
            LogFilter.CALLS -> allLogs.filter { it.eventType == ActivityEventType.CALL_INCOMING }
            LogFilter.ISSUES -> allLogs.filter {
                it.status == DeliveryStatus.FAILED || it.status == DeliveryStatus.QUEUED
            }
        }
        LogsUiState(
            selectedFilter = filter,
            logs = filtered,
            queuedWebhooks = queued,
            expandedLogId = expandedId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LogsUiState()
    )

    fun selectFilter(filter: LogFilter) {
        selectedFilter.value = filter
    }

    fun toggleExpanded(logId: Long) {
        expandedLogId.value = if (expandedLogId.value == logId) null else logId
    }

    fun retryQueuedNow() {
        webhookDispatcher.enqueueRetryWorker(replaceExisting = true)
    }

    fun clearLogs() {
        viewModelScope.launch {
            logRepository.clearLogs()
        }
    }
}
