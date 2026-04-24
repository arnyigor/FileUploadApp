package com.arny.filetransfer.core.model

enum class UserRole {
    SERVER,
    CLIENT;
    
    val isServer: Boolean get() = this == SERVER
    val isClient: Boolean get() = this == CLIENT
}
