package com.arny.filetransfer.core.model

import kotlinx.datetime.Instant

data class ConnectedClient(
    val id: String,
    val host: String,
    val port: Int? = null,
    val activeRequests: Int = 0,
    val lastSeenMillis: Long,
    val connectedAtMillis: Long = lastSeenMillis,
    val status: ClientConnectionStatus = ClientConnectionStatus.CONNECTED
) {
    val address: String
        get() = port?.let { "$host:$it" } ?: host

    val isActive: Boolean
        get() = activeRequests > 0

    val isConnected: Boolean
        get() = status == ClientConnectionStatus.CONNECTED

    val lastSeenFormatted: String
        get() = Instant.fromEpochMilliseconds(lastSeenMillis).toString()

    val connectedAtFormatted: String
        get() = Instant.fromEpochMilliseconds(connectedAtMillis).toString()
}

enum class ClientConnectionStatus {
    CONNECTED,
    DISCONNECTED
}
