package com.arny.filetransfer.platform

import com.arny.filetransfer.core.model.TransferHistoryItem
import java.io.File

class DesktopHistoryFileDeleter(
    private val fileManager: DesktopFileManager
) : HistoryFileDeleter {
    override fun delete(item: TransferHistoryItem): Boolean {
        val file = item.localUri
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?: File(fileManager.getDownloadsPath(), item.fileName)

        return file.exists() && file.isFile && file.delete()
    }
}
