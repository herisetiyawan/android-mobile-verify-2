package com.okecity.smscallgateway

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.okecity.smscallgateway.domain.model.ThemeMode
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.ui.navigation.GatewayAppScaffold
import com.okecity.smscallgateway.ui.theme.SmsCallGatewayTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: GatewayPreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by preferencesRepository.settings
                .collectAsStateWithLifecycle(initialValue = com.okecity.smscallgateway.domain.model.GatewaySettings())
            val themeMode = settings.themeMode

            SmsCallGatewayTheme(themeMode = themeMode) {
                GatewayAppScaffold(
                    themeMode = themeMode,
                    onCycleTheme = {
                        val next = when (themeMode) {
                            ThemeMode.SYSTEM -> ThemeMode.DARK
                            ThemeMode.DARK -> ThemeMode.LIGHT
                            ThemeMode.LIGHT -> ThemeMode.SYSTEM
                        }
                        lifecycleScope.launch {
                            preferencesRepository.updateThemeMode(next)
                        }
                    }
                )
            }
        }
    }
}
