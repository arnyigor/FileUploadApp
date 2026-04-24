package com.arny.filetransfer.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val lastRole: UserRole = UserRole.CLIENT,
    val savedAddress: NetworkAddress? = null,
    val lastPort: Int = NetworkConstants.DEFAULT_PORT
) {
    companion object {
        val DEFAULT = AppSettings()
    }
}

private object NetworkConstants {
    const val DEFAULT_PORT = 8080
}
