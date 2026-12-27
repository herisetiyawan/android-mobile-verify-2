package com.example.smscallgateway.ui.dashboard

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smscallgateway.domain.model.DashboardStats
import com.example.smscallgateway.domain.model.GatewayRuntimeState
import com.example.smscallgateway.domain.model.GatewaySettings
import com.example.smscallgateway.domain.repository.GatewayLogRepository
import com.example.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.example.smscallgateway.domain.util.GatewayStateHolder
import com.example.smscallgateway.domain.util.NetworkUtils
import com.example.smscallgateway.domain.util.SimCardInfo
import com.example.smscallgateway.domain.util.SimUtils
import com.example.smscallgateway.service.GatewayServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val runtime: GatewayRuntimeState = GatewayRuntimeState(),
    val stats: DashboardStats = DashboardStats(),
    val settings: GatewaySettings = GatewaySettings(),
    val uptimeSeconds: Long = 0L,
    val isBatteryUnrestricted: Boolean = false,
    val activeSims: List<SimCardInfo> = emptyList(),
    val localIp: String = "Unavailable"
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val stateHolder: GatewayStateHolder,
    private val preferencesRepository: GatewayPreferencesRepository,
    logRepository: GatewayLogRepository
) : ViewModel() {

    private val tickFlow = MutableStateFlow(0L)
    private val deviceInfoFlow = MutableStateFlow(loadDeviceSnapshot())

    val uiState: StateFlow<DashboardUiState> = combine(
        stateHolder.state,
        logRepository.observeDashboardStats(),
        preferencesRepository.settings,
        tickFlow,
        deviceInfoFlow
    ) { runtime, stats, settings, _, snapshot ->
        val uptimeSec = if (runtime.isServiceRunning && runtime.startedAtElapsedRealtimeMs > 0L) {
            ((SystemClock.elapsedRealtime() - runtime.startedAtElapsedRealtimeMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        DashboardUiState(
            runtime = runtime,
            stats = stats,
            settings = settings,
            uptimeSeconds = uptimeSec,
            isBatteryUnrestricted = snapshot.batteryUnrestricted,
            activeSims = snapshot.sims,
            localIp = if (runtime.localIpAddress.isNotBlank() && runtime.localIpAddress != "Unavailable") {
                runtime.localIpAddress
            } else {
                snapshot.localIp
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

    init {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                tickFlow.value = SystemClock.elapsedRealtime()
            }
        }
    }

    fun refreshEnvironment() {
        deviceInfoFlow.value = loadDeviceSnapshot()
    }

    fun toggleGateway(shouldRun: Boolean) {
        viewModelScope.launch {
            if (shouldRun) {
                preferencesRepository.setGatewayDesiredRunning(true)
                GatewayServiceController.start(context)
            } else {
                preferencesRepository.setGatewayDesiredRunning(false)
                GatewayServiceController.stop(context)
            }
            refreshEnvironment()
        }
    }

    private fun loadDeviceSnapshot(): DeviceSnapshot {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val unrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        return DeviceSnapshot(
            batteryUnrestricted = unrestricted,
            sims = SimUtils.getActiveSims(context),
            localIp = NetworkUtils.getLocalIpAddress()
        )
    }

    private data class DeviceSnapshot(
        val batteryUnrestricted: Boolean,
        val sims: List<SimCardInfo>,
        val localIp: String
    )
}
