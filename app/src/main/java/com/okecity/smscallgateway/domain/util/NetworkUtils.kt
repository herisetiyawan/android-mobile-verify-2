package com.okecity.smscallgateway.domain.util

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {
    fun getLocalIpAddress(): String {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
                .filter { it.isUp && !it.isLoopback }

            // Prioritize Wi-Fi / Ethernet over cellular interfaces
            val sorted = interfaces.sortedBy { iface ->
                val name = iface.name.lowercase()
                when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("eth") || name.startsWith("en") -> 1
                    name.startsWith("ap") || name.startsWith("swlan") -> 2
                    else -> 3
                }
            }

            for (iface in sorted) {
                val addresses = Collections.list(iface.inetAddresses)
                for (address in addresses) {
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        val hostAddress = address.hostAddress
                        if (!hostAddress.isNullOrBlank()) {
                            return hostAddress
                        }
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "Unavailable"
        }
    }
}
