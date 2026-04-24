package com.arny.filetransfer.platform

interface NetworkInfoProvider {
    fun getLocalIpAddress(): String?
}
