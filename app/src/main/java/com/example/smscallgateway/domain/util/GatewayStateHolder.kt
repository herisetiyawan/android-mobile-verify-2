package com.example.smscallgateway.domain.util

import com.example.smscallgateway.domain.model.GatewayRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GatewayStateHolder @Inject constructor() {
    private val _state = MutableStateFlow(GatewayRuntimeState())
    val state: StateFlow<GatewayRuntimeState> = _state.asStateFlow()

    fun update(transform: (GatewayRuntimeState) -> GatewayRuntimeState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = GatewayRuntimeState(localIpAddress = NetworkUtils.getLocalIpAddress())
    }
}
