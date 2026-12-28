package com.okecity.smscallgateway.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.okecity.smscallgateway.di.ApplicationScope
import com.okecity.smscallgateway.domain.repository.GatewayPreferencesRepository
import com.okecity.smscallgateway.service.GatewayServiceController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject lateinit var preferencesRepository: GatewayPreferencesRepository
    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        applicationScope.launch {
            try {
                val settings = preferencesRepository.getSnapshot()
                if (settings.autoStartOnBoot && settings.gatewayDesiredRunning) {
                    Log.i(TAG, "Auto-starting GatewayForegroundService after $action")
                    GatewayServiceController.start(context.applicationContext)
                } else {
                    Log.d(TAG, "Auto-start skipped (autoStart=${settings.autoStartOnBoot}, desiredRunning=${settings.gatewayDesiredRunning})")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
