package com.example.smscallgateway.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

object GatewayServiceController {
    private const val TAG = "GatewayServiceCtrl"

    fun start(context: Context): Boolean {
        val intent = Intent(context, GatewayForegroundService::class.java).apply {
            action = GatewayForegroundService.ACTION_START
        }
        return try {
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is android.app.ForegroundServiceStartNotAllowedException
            ) {
                Log.w(TAG, "System denied foreground service start from background", e)
            } else {
                Log.e(TAG, "Failed to start GatewayForegroundService", e)
            }
            false
        }
    }

    fun stop(context: Context) {
        val intent = Intent(context, GatewayForegroundService::class.java).apply {
            action = GatewayForegroundService.ACTION_STOP
        }
        try {
            context.startService(intent)
        } catch (_: Exception) {
            context.stopService(Intent(context, GatewayForegroundService::class.java))
        }
    }
}
