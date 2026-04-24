package com.arny.filetransfer.platform

import java.io.File
import java.io.RandomAccessFile

class DesktopFileContentReader : FileContentReader {
    override fun readBytes(uri: String): ByteArray {
        return File(uri).readBytes()
    }
    
    override fun readChunk(uri: String, offset: Long, size: Int): ByteArray {
        RandomAccessFile(uri, "r").use { raf ->
            raf.seek(offset)
            val buffer = ByteArray(size)
            val read = raf.read(buffer)
            return if (read < size) buffer.copyOf(read) else buffer
        }
    }
}
