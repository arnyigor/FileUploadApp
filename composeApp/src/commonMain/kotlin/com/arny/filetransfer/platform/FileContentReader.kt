package com.arny.filetransfer.platform

interface FileContentReader {
    fun readBytes(uri: String): ByteArray
}
