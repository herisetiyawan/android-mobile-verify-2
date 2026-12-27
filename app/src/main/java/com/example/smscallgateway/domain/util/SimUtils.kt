package com.example.smscallgateway.domain.util

import android.Manifest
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
    val displayName: String
)

object SimUtils {

    fun getActiveSims(context: Context): List<SimCardInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            val subscriptionManager =
                context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                    ?: return emptyList()
            val list: List<SubscriptionInfo> = subscriptionManager.activeSubscriptionInfoList.orEmpty()
            list.sortedBy { it.simSlotIndex }.map { info ->
                SimCardInfo(
                    simSlot = info.simSlotIndex + 1,
                    subscriptionId = info.subscriptionId,
                    carrierName = info.carrierName?.toString().orEmpty().ifBlank { "Unknown Carrier" },
                    displayName = info.displayName?.toString().orEmpty().ifBlank { "SIM ${info.simSlotIndex + 1}" }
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
}
