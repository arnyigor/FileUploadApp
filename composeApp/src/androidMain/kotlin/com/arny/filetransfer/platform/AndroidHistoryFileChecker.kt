package com.arny.filetransfer.platform

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.arny.filetransfer.core.model.FileAvailability
import com.arny.filetransfer.core.model.TransferHistoryItem
import java.io.File
import java.io.FileNotFoundException

class AndroidHistoryFileChecker(
    private val context: Context
) : HistoryFileChecker {
    private val fileManager = AndroidFileManager(context)

    override fun check(item: TransferHistoryItem): FileAvailability {
        val uri = item.localUri?.takeIf { it.isNotBlank() }
            ?: return if (fileManager.resolveUriForHistoryFile(item.fileName) != null) {
                FileAvailability.EXISTS
            } else {
                FileAvailability.UNKNOWN
            }

        return when {
            uri.startsWith("content://") -> checkContentUri(uri, item.fileName)
            uri.startsWith("file://") -> {
                val path = Uri.parse(uri).path ?: return checkByFileName(item.fileName, FileAvailability.UNKNOWN)
                checkFilePath(path, item.fileName)
            }
            else -> checkFilePath(uri, item.fileName)
        }
    }

    private fun checkFilePath(path: String, fileName: String): FileAvailability {
        val file = File(path)
        if (file.exists()) return FileAvailability.EXISTS

        val fallbackName = file.name.ifBlank { fileName }
        val fallback = if (path.contains("/Download", ignoreCase = true)) {
            FileAvailability.UNKNOWN
        } else {
            FileAvailability.MISSING
        }
        return checkByFileName(fallbackName, fallback)
    }

    private fun checkContentUri(uri: String, fileName: String): FileAvailability {
        val parsed = Uri.parse(uri)

        if (canQueryContentUri(parsed)) return FileAvailability.EXISTS

        val streamResult = runCatching {
            context.contentResolver.openInputStream(parsed)?.use { input ->
                input.read(ByteArray(1))
            }
            FileAvailability.EXISTS
        }.getOrElse { error ->
            when (error) {
                is FileNotFoundException -> FileAvailability.MISSING
                is SecurityException -> FileAvailability.UNKNOWN
                else -> FileAvailability.UNKNOWN
            }
        }

        return if (streamResult == FileAvailability.MISSING) {
            checkByFileName(fileName, FileAvailability.MISSING)
        } else {
            streamResult
        }
    }

    private fun canQueryContentUri(uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } == true
        }.getOrDefault(false)
    }

    private fun checkByFileName(fileName: String, fallback: FileAvailability): FileAvailability {
        if (fileName.isBlank()) return FileAvailability.UNKNOWN
        return if (fileManager.resolveUriForHistoryFile(fileName) != null) {
            FileAvailability.EXISTS
        } else {
            fallback
        }
    }
}
