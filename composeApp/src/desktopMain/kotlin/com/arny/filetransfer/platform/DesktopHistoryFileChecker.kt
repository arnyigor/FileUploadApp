package com.arny.filetransfer.platform

import com.arny.filetransfer.core.model.FileAvailability
import com.arny.filetransfer.core.model.TransferHistoryItem
import java.io.File

class DesktopHistoryFileChecker(
    private val fileManager: DesktopFileManager
) : HistoryFileChecker {
    override fun check(item: TransferHistoryItem): FileAvailability {
        val file = item.localUri
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?: File(fileManager.getDownloadsPath(), item.fileName)

        return if (file.exists()) FileAvailability.EXISTS else FileAvailability.MISSING
    }
}
