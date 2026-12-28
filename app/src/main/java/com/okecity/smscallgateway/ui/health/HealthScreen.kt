package com.okecity.smscallgateway.ui.health

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.core.net.toUri
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okecity.smscallgateway.ui.components.SectionHeader
import com.okecity.smscallgateway.ui.components.StatusPill
import com.okecity.smscallgateway.ui.theme.StatusAmber
import com.okecity.smscallgateway.ui.theme.StatusAmberContainer
import com.okecity.smscallgateway.ui.theme.StatusGreen
import com.okecity.smscallgateway.ui.theme.StatusGreenContainer
import com.okecity.smscallgateway.ui.theme.StatusRed
import com.okecity.smscallgateway.ui.theme.StatusRedContainer
import java.util.Locale

@SuppressLint("BatteryLife")
@Composable
fun HealthScreen(
    viewModel: HealthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refresh()
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refresh()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Overall Readiness Banner
        item {
            val fg = if (uiState.allHealthy) StatusGreen else StatusAmber
            val bg = if (uiState.allHealthy) StatusGreenContainer else StatusAmberContainer
            Surface(
                color = bg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.allHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.allHealthy) "Ready for 24/7 Operation" else "Action Needed",
                            style = MaterialTheme.typography.titleMedium,
                            color = fg
                        )
                        Text(
                            text = "${uiState.deviceManufacturer} ${uiState.deviceModel} • ${uiState.androidVersion}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Runtime Permissions Checklist
        item {
            SectionHeader(
                title = "Runtime Permissions",
                trailing = {
                    if (uiState.missingPermissions.isNotEmpty()) {
                        Button(
                            onClick = {
                                multiplePermissionsLauncher.launch(
                                    uiState.missingPermissions.toTypedArray()
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Grant All")
                        }
                    }
                }
            )
        }

        items(items = uiState.permissions, key = { it.permission }) { item ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.isGranted) {
                        StatusPill(
                            label = "Granted",
                            color = StatusGreen,
                            containerColor = StatusGreenContainer,
                            showDot = true
                        )
                    } else {
                        OutlinedButton(
                            onClick = { singlePermissionLauncher.launch(item.permission) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Grant")
                        }
                    }
                }
            }
        }

        // Battery Optimization Exemption
        item { SectionHeader(title = "Doze & Battery Survival") }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = null,
                                tint = if (uiState.isBatteryOptimizationIgnored) StatusGreen else StatusAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Ignore Battery Optimizations",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Prevents Doze mode from throttling webhooks and local HTTP requests.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            label = if (uiState.isBatteryOptimizationIgnored) "Unrestricted" else "Restricted",
                            color = if (uiState.isBatteryOptimizationIgnored) StatusGreen else StatusRed,
                            containerColor = if (uiState.isBatteryOptimizationIgnored) StatusGreenContainer else StatusRedContainer,
                            showDot = true
                        )
                    }

                    if (!uiState.isBatteryOptimizationIgnored) {
                        Button(
                            onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = "package:${context.packageName}".toUri()
                                }
                                runCatching { context.startActivity(intent) }.onFailure {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Request Unrestricted Battery")
                        }
                    }
                }
            }
        }

        // OEM Background Autostart Guidance
        item { SectionHeader(title = "OEM Autostart Guidance") }
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Manufacturer-Specific Background Rules",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        text = buildOemGuidance(uiState.deviceManufacturer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = "package:${context.packageName}".toUri()
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open App Info Settings")
                    }
                }
            }
        }

        // SIM Hardware Diagnostics
        item { SectionHeader(title = "SIM Diagnostics") }
        item {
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SimCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    val summary = if (uiState.activeSims.isEmpty()) {
                        "No active SIM subscriptions detected (or READ_PHONE_STATE is missing)."
                    } else {
                        uiState.activeSims.joinToString("\n") {
                            "Slot ${it.simSlot}: ${it.displayName} (${it.carrierName}, subId=${it.subscriptionId})"
                        }
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun buildOemGuidance(manufacturer: String): String {
    return when (manufacturer.lowercase(Locale.US)) {
        "xiaomi", "redmi", "poco" ->
            "Xiaomi / HyperOS / MIUI: Enable 'Autostart', set Battery Saver to 'No restrictions', and lock this app in the Recents screen so the OS never kills the gateway."
        "samsung" ->
            "Samsung One UI: Go to Battery -> Background usage limits -> Never sleeping apps, and add SMS & Call Gateway. Disable 'Put unused apps to sleep'."
        "oppo", "realme", "oneplus" ->
            "ColorOS / OxygenOS / Realme UI: Enable 'Allow background activity' and 'Allow auto-launch' inside App Info -> Battery usage."
        "vivo", "iqoo" ->
            "Vivo Funtouch / OriginOS: Enable 'Autostart' and 'High background power consumption' in Settings -> Battery."
        "huawei", "honor" ->
            "Huawei / Honor EMUI: Go to Settings -> Battery -> App launch, disable 'Manage automatically', and enable Auto-launch, Secondary launch, and Run in background."
        else ->
            "On ${manufacturer.ifBlank { "this device" }}: Ensure background data is unrestricted, Battery is set to 'Unrestricted', and consider pinning/locking the app in Recents."
    }
}
