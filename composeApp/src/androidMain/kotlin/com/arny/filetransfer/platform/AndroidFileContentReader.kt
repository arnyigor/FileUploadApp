package com.arny.filetransfer.platform

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile

class AndroidFileContentReader(
    private val context: Context
) : FileContentReader {
    override fun readBytes(uri: String): ByteArray {
        return if (uri.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
                ?: throw IllegalArgumentException("Не удалось открыть файл: $uri")
        } else {
            File(uri).readBytes()
        }
    }
    
    override fun readChunk(uri: String, offset: Long, size: Int): ByteArray {
        return if (uri.startsWith("content://")) {
            // For content:// URIs, we need to use ContentResolver
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { inputStream ->
                // Skip to offset
                inputStream.skip(offset)
                // Read chunk
                val buffer = ByteArray(size)
                val read = inputStream.read(buffer)
                if (read < size) buffer.copyOf(read) else buffer
            } ?: throw IllegalArgumentException("Не удалось открыть файл: $uri")
        } else {
            // For file:// URIs or regular paths, use RandomAccessFile
            RandomAccessFile(uri, "r").use { raf ->
                raf.seek(offset)
                val buffer = ByteArray(size)
                val read = raf.read(buffer)
                if (read < size) buffer.copyOf(read) else buffer
            }
        }
    }
}
