package com.arny.filetransfer.platform

import android.content.Context
import android.net.Uri
import java.io.File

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
}
