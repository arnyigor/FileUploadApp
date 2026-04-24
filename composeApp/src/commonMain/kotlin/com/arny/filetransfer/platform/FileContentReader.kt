package com.arny.filetransfer.platform

interface FileContentReader {
    fun readBytes(uri: String): ByteArray
    
    /**
     * Read a chunk of file from specified offset
     * @param uri File URI
     * @param offset Start position
     * @param size Number of bytes to read
     * @return Byte array with chunk data
     */
    fun readChunk(uri: String, offset: Long, size: Int): ByteArray
}
