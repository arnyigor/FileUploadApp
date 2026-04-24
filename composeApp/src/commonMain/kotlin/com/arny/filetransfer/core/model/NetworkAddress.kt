package com.arny.filetransfer.core.model

import kotlinx.serialization.Serializable

@Serializable
data class NetworkAddress(
    val host: String,
    val port: Int
) {
    val fullAddress: String get() = "$host:$port"
    
    companion object {
        private val ADDRESS_REGEX = Regex("^([\\w.-]+):(\\d+)$")
        
        fun parse(address: String): NetworkAddress? {
            val match = ADDRESS_REGEX.matchEntire(address.trim()) ?: return null
            val host = match.groupValues[1]
            val port = match.groupValues[2].toIntOrNull() ?: return null
            if (port < 1 || port > 65535) return null
            return NetworkAddress(host, port)
        }
        
        fun isValidHost(host: String): Boolean {
            if (host == "localhost" || host == "127.0.0.1") return true
            val ipv4Regex = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")
            if (ipv4Regex.matches(host)) {
                return host.split(".").all { it.toIntOrNull()?.let { n -> n in 0..255 } == true }
            }
            return host.length in 1..253 && host.all { it.isLetterOrDigit() || it == '.' || it == '-' }
        }
        
        fun isValidPort(port: Int): Boolean = port in 1..65535
        
        fun isValidAddress(address: String): Boolean = parse(address) != null
    }
}
