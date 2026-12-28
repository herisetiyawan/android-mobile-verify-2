package com.okecity.smscallgateway.domain.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SimCardInfo(
    val simSlot: Int, // 1-based for user/API readability
    val subscriptionId: Int,
    val carrierName: String,
    val displayName: String,
    val phoneNumber: String? = null
)

object SimUtils {

    @SuppressLint("HardwareIds", "MissingPermission", "NewApi")
    fun getActiveSims(context: Context): List<SimCardInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            val subscriptionManager =
                context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                    ?: return emptyList()
            val list: List<SubscriptionInfo> = subscriptionManager.activeSubscriptionInfoList.orEmpty()
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager

            list.sortedBy { it.simSlotIndex }.map { info ->
                val subId = info.subscriptionId
                val number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    try {
                        subscriptionManager.getPhoneNumber(subId)?.takeIf { it.isNotBlank() }
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                } ?: try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        telephonyManager?.createForSubscriptionId(subId)?.line1Number?.takeIf { it.isNotBlank() }
                    } else {
                        telephonyManager?.line1Number?.takeIf { it.isNotBlank() }
                    }
                } catch (_: Exception) {
                    null
                }

                SimCardInfo(
                    simSlot = info.simSlotIndex + 1,
                    subscriptionId = subId,
                    carrierName = info.carrierName?.toString().orEmpty().ifBlank { "Unknown Carrier" },
                    displayName = info.displayName?.toString().orEmpty().ifBlank { "SIM ${info.simSlotIndex + 1}" },
                    phoneNumber = number
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /**
     * Resolves a 1-based SIM slot number from a subscription ID.
     */
    fun resolveSimSlotForSubscription(context: Context, subscriptionId: Int): Int? {
        if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return null
        val match = getActiveSims(context).firstOrNull { it.subscriptionId == subscriptionId }
        return match?.simSlot
    }

    /**
     * Resolves a SubscriptionInfo/subscriptionId from a 1-based SIM slot (e.g. 1 or 2).
     * Falls back to the default SMS subscription ID if the requested slot is not found.
     */
    fun resolveSubscriptionIdForSlot(context: Context, simSlot: Int?): Int {
        if (simSlot != null && simSlot > 0) {
            val match = getActiveSims(context).firstOrNull { it.simSlot == simSlot }
            if (match != null) return match.subscriptionId
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            SubscriptionManager.getDefaultSmsSubscriptionId()
        } else {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
    }

    fun getBatteryLevel(context: Context): Int? {
        return try {
            val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        } catch (_: Exception) {
            null
        }
    }

    fun getSignalStrengthDbm(context: Context): Int? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signalStrengths = telephonyManager.signalStrength
                signalStrengths?.let {
                    val level = it.level // 0 to 4
                    if (level >= 0) -110 + (level * 15) else null
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
