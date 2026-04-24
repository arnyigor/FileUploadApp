package com.arny.filetransfer.platform

import android.content.Context
import android.net.Uri
import com.arny.filetransfer.core.model.TransferHistoryItem
import java.io.File

class AndroidHistoryFileDeleter(
    private val context: Context
) : HistoryFileDeleter {
    private val fileManager = AndroidFileManager(context)

    override fun delete(item: TransferHistoryItem): Boolean {
        val uri = item.localUri?.takeIf { it.isNotBlank() }
            ?: fileManager.resolveUriForHistoryFile(item.fileName)?.toString()
            ?: return false

        if (deleteUri(uri)) return true

        val fallbackUri = fileManager.resolveUriForHistoryFile(item.fileName)?.toString()
            ?.takeIf { it != uri }
            ?: return false

        return deleteUri(fallbackUri)
    }

    private fun deleteUri(uri: String): Boolean {
        return when {
            uri.startsWith("content://") -> {
                runCatching { context.contentResolver.delete(Uri.parse(uri), null, null) > 0 }
                    .getOrDefault(false)
            }
            uri.startsWith("file://") -> {
                val path = Uri.parse(uri).path ?: return false
                File(path).delete()
            }
            else -> File(uri).delete()
        }
    }
}
