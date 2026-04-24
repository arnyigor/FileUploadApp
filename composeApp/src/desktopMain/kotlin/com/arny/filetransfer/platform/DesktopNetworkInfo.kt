package com.arny.filetransfer.platform

import java.net.InetAddress
import java.net.NetworkInterface

object DesktopNetworkInfo : NetworkInfoProvider {
    fun getLocalIpAddresses(): List<String> {
        return NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.asSequence() }
            .filter { !it.isLoopbackAddress && it is InetAddress && it.hostAddress?.contains(":") == false }
            .map { it.hostAddress }
            .sortedWith(compareByDescending<String> { it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.") })
            .toList()
    }

    override fun getLocalIpAddress(): String? {
        return getLocalIpAddresses().firstOrNull()
    }
}
