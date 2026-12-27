package com.example.smscallgateway.ui.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import com.example.smscallgateway.domain.util.SimCardInfo
import com.example.smscallgateway.domain.util.SimUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class PermissionStatusItem(
    val permission: String,
    val title: String,
    val description: String,
    val isGranted: Boolean
)

data class HealthUiState(
    val permissions: List<PermissionStatusItem> = emptyList(),
    val isBatteryOptimizationIgnored: Boolean = false,
    val activeSims: List<SimCardInfo> = emptyList(),
    val deviceManufacturer: String = Build.MANUFACTURER.orEmpty(),
    val deviceModel: String = Build.MODEL.orEmpty(),
    val androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
) {
    val missingPermissions: List<String>
        get() = permissions.filter { !it.isGranted }.map { it.permission }

    val allHealthy: Boolean
        get() = missingPermissions.isEmpty() && isBatteryOptimizationIgnored
}

@HiltViewModel
class HealthViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<HealthUiState> = _uiState.asStateFlow()

    fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): HealthUiState {
        val items = buildList {
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.RECEIVE_SMS,
                    title = "Receive SMS",
                    description = "Detect incoming SMS messages in real time via SMS_RECEIVED broadcast",
                    isGranted = isGranted(Manifest.permission.RECEIVE_SMS)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.SEND_SMS,
                    title = "Send SMS",
                    description = "Send single & multipart SMS through SmsManager for API requests",
                    isGranted = isGranted(Manifest.permission.SEND_SMS)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.READ_PHONE_STATE,
                    title = "Read Phone State",
                    description = "Monitor incoming call states and detect Dual-SIM subscriptions",
                    isGranted = isGranted(Manifest.permission.READ_PHONE_STATE)
                )
            )
            add(
                PermissionStatusItem(
                    permission = Manifest.permission.READ_CALL_LOG,
                    title = "Read Call Log",
                    description = "Required on Android 9+ to extract the caller's phone number",
                    isGranted = isGranted(Manifest.permission.READ_CALL_LOG)
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(
                    PermissionStatusItem(
                        permission = Manifest.permission.ANSWER_PHONE_CALLS,
                        title = "Answer / End Calls",
                        description = "Required on Android 9+ to auto hang up incoming calls after 3s ringing",
                        isGranted = isGranted(Manifest.permission.ANSWER_PHONE_CALLS)
                    )
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    PermissionStatusItem(
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        title = "Post Notifications",
                        description = "Show the persistent Foreground Service status notification",
                        isGranted = isGranted(Manifest.permission.POST_NOTIFICATIONS)
                    )
                )
            }
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        return HealthUiState(
            permissions = items,
            isBatteryOptimizationIgnored = ignoringBattery,
            activeSims = SimUtils.getActiveSims(context)
        )
    }

    private fun isGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
