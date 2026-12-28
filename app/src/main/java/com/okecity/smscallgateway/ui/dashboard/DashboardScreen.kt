package com.okecity.smscallgateway.ui.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okecity.smscallgateway.ui.components.MetricCard
import com.okecity.smscallgateway.ui.components.SectionHeader
import com.okecity.smscallgateway.ui.components.StatusPill
import com.okecity.smscallgateway.ui.theme.MonospaceStyle
import com.okecity.smscallgateway.ui.theme.StatusAmber
import com.okecity.smscallgateway.ui.theme.StatusAmberContainer
import com.okecity.smscallgateway.ui.theme.StatusBlue
import com.okecity.smscallgateway.ui.theme.StatusBlueContainer
import com.okecity.smscallgateway.ui.theme.StatusGreen
import com.okecity.smscallgateway.ui.theme.StatusGreenContainer
import com.okecity.smscallgateway.ui.theme.StatusRed
import com.okecity.smscallgateway.ui.theme.StatusRedContainer
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironment()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Master Start / Stop Control Card
        item {
            GatewayControlCard(
                uiState = uiState,
                onToggle = { viewModel.toggleGateway(it) }
            )
        }

        // Quick 24h Stats
        item {
            SectionHeader(title = "24-Hour Telemetry")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        title = "SMS Received",
                        value = uiState.stats.smsReceived24h.toString(),
                        icon = Icons.Rounded.Sms,
                        accentColor = StatusGreen,
                        accentContainer = StatusGreenContainer,
                        subtitle = "Forwarded via webhook",
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "SMS Sent",
                        value = uiState.stats.smsSent24h.toString(),
                        icon = Icons.Rounded.MarkEmailRead,
                        accentColor = StatusBlue,
                        accentContainer = StatusBlueContainer,
                        subtitle = "Triggered via REST API",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricCard(
                        title = "Calls Forwarded",
                        value = uiState.stats.callsForwarded24h.toString(),
                        icon = Icons.Rounded.Call,
                        accentColor = StatusAmber,
                        accentContainer = StatusAmberContainer,
                        subtitle = "Ring / Offhook / Ended",
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "Failed / Queued",
                        value = uiState.stats.queuedOrFailed24h.toString(),
                        icon = Icons.Rounded.Schedule,
                        accentColor = if (uiState.stats.queuedOrFailed24h > 0) StatusRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        accentContainer = if (uiState.stats.queuedOrFailed24h > 0) StatusRedContainer else MaterialTheme.colorScheme.surfaceVariant,
                        subtitle = "Auto-retry queue",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Endpoint Card
        item {
            SectionHeader(title = "Local REST API Endpoint")
        }
        item {
            val endpoint = "http://${uiState.localIp}:${uiState.settings.serverPort}/api/send-sms"
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                label = "POST",
                                color = StatusBlue,
                                containerColor = StatusBlueContainer,
                                showDot = false
                            )
                            Text(
                                text = if (uiState.runtime.isServerRunning) "Listening" else "Stopped",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.runtime.isServerRunning) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = endpoint,
                            style = MonospaceStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { copyToClipboard(context, "Endpoint", endpoint) }) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy endpoint URL",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // SIM Cards Summary
        item {
            SectionHeader(title = "Active SIM Slots")
        }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (uiState.activeSims.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No SIM info available (grant READ_PHONE_STATE in Health tab)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        uiState.activeSims.forEach { sim ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.SimCard,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "SIM ${sim.simSlot} • ${sim.displayName}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${sim.carrierName} (subId=${sim.subscriptionId})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    label = "slot ${sim.simSlot}",
                                    color = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    showDot = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GatewayControlCard(
    uiState: DashboardUiState,
    onToggle: (Boolean) -> Unit
) {
    val isRunning = uiState.runtime.isServiceRunning
    val accentColor = if (isRunning) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val accentBg = if (isRunning) StatusGreenContainer else MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isRunning) 1.5.dp else 1.dp,
            color = if (isRunning) StatusGreen.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isRunning) "Gateway Online" else "Gateway Offline",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isRunning) "Uptime ${formatUptime(uiState.uptimeSeconds)}" else "Tap toggle to start 24/7 service",
                            style = MonospaceStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = isRunning,
                    onCheckedChange = onToggle
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HealthMiniChip(
                    icon = Icons.Rounded.Wifi,
                    label = if (uiState.runtime.isWifiLockHeld) "WifiLock ON" else "WifiLock OFF",
                    active = uiState.runtime.isWifiLockHeld,
                    modifier = Modifier.weight(1f)
                )
                HealthMiniChip(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = if (uiState.runtime.isWakeLockHeld) "WakeLock ON" else "WakeLock OFF",
                    active = uiState.runtime.isWakeLockHeld,
                    modifier = Modifier.weight(1f)
                )
                HealthMiniChip(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = if (uiState.isBatteryUnrestricted) "Unrestricted" else "Optimized",
                    active = uiState.isBatteryUnrestricted,
                    modifier = Modifier.weight(1f)
                )
            }

            if (uiState.runtime.lastError != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusRedContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.runtime.lastError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val fg = if (active) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (active) StatusGreenContainer else MaterialTheme.colorScheme.surfaceVariant
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1
            )
        }
    }
}

private fun formatUptime(totalSeconds: Long): String {
    val days = totalSeconds / 86_400
    val hours = (totalSeconds % 86_400) / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (days > 0) {
        String.format(Locale.US, "%dd %02d:%02d:%02d", days, hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
