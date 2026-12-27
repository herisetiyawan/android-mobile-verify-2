package com.example.smscallgateway.ui.logs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smscallgateway.domain.model.ActivityEventType
import com.example.smscallgateway.domain.model.ActivityLog
import com.example.smscallgateway.domain.model.DeliveryStatus
import com.example.smscallgateway.ui.components.StatusPill
import com.example.smscallgateway.ui.theme.MonospaceStyle
import com.example.smscallgateway.ui.theme.StatusAmber
import com.example.smscallgateway.ui.theme.StatusAmberContainer
import com.example.smscallgateway.ui.theme.StatusBlue
import com.example.smscallgateway.ui.theme.StatusBlueContainer
import com.example.smscallgateway.ui.theme.StatusGreen
import com.example.smscallgateway.ui.theme.StatusGreenContainer
import com.example.smscallgateway.ui.theme.StatusRed
import com.example.smscallgateway.ui.theme.StatusRedContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    viewModel: LogsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        // Queue Action Banner
        if (uiState.queuedWebhooks.isNotEmpty()) {
            Surface(
                color = StatusAmberContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${uiState.queuedWebhooks.size} Webhook(s) Queued",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusAmber
                        )
                        Text(
                            text = "Waiting for automatic exponential backoff retry",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = viewModel::retryQueuedNow,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry Failed")
                    }
                }
            }
        }

        // Filter Chips + Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogFilter.entries.forEach { filter ->
                FilterChip(
                    selected = uiState.selectedFilter == filter,
                    onClick = { viewModel.selectFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
            if (uiState.queuedWebhooks.isEmpty()) {
                OutlinedButton(
                    onClick = viewModel::retryQueuedNow,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry Queue")
                }
            }
            if (uiState.logs.isNotEmpty()) {
                OutlinedButton(
                    onClick = viewModel::clearLogs,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        if (uiState.logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Webhook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "No activity yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Incoming SMS, calls, API requests, and webhook test pings will appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = uiState.logs, key = { it.id }) { log ->
                    ActivityLogCard(
                        log = log,
                        expanded = uiState.expandedLogId == log.id,
                        onClick = { viewModel.toggleExpanded(log.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityLogCard(
    log: ActivityLog,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val (statusColor, statusBg) = when (log.status) {
        DeliveryStatus.SUCCESS -> StatusGreen to StatusGreenContainer
        DeliveryStatus.QUEUED -> StatusAmber to StatusAmberContainer
        DeliveryStatus.FAILED -> StatusRed to StatusRedContainer
        DeliveryStatus.PENDING -> StatusBlue to StatusBlueContainer
    }

    val eventIcon = when (log.eventType) {
        ActivityEventType.SMS_INCOMING -> Icons.Rounded.Sms
        ActivityEventType.SMS_OUTGOING -> Icons.Rounded.MarkEmailRead
        ActivityEventType.CALL_INCOMING -> Icons.Rounded.Call
        ActivityEventType.WEBHOOK_TEST -> Icons.Rounded.Webhook
        ActivityEventType.SYSTEM -> Icons.Rounded.Settings
    }

    val statusText = buildString {
        if (log.httpCode != null) {
            append(log.httpCode)
            append(" ")
            append(if (log.httpCode in 200..299) "OK" else log.status.label)
        } else {
            append(log.status.label.uppercase())
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = eventIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = log.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatLogTime(log.createdAtMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (log.simSlot != null) {
                                Text(
                                    text = "SIM ${log.simSlot}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (log.latencyMs != null) {
                                Text(
                                    text = "${log.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                StatusPill(
                    label = statusText,
                    color = statusColor,
                    containerColor = statusBg,
                    showDot = false
                )
            }

            if (!expanded) {
                Text(
                    text = log.errorMessage ?: log.payloadPreview,
                    style = MonospaceStyle,
                    color = if (log.errorMessage != null) StatusRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (log.errorMessage != null) {
                        Surface(
                            color = StatusRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = log.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = log.payloadPreview,
                            style = MonospaceStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatLogTime(epochMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    return fmt.format(Date(epochMs))
}
