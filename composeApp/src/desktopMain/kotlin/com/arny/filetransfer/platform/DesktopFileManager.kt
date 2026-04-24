package com.arny.filetransfer.platform

import com.arny.filetransfer.domain.model.FileToTransfer
import java.awt.Desktop
import java.io.File

class DesktopFileManager {
    fun getDownloadsPath(): String {
        return File(System.getProperty("user.home"), "Downloads").absolutePath
    }

    fun getFileInfo(path: String): FileToTransfer? {
        val file = File(path)
        return if (file.exists() && file.isFile) {
            FileToTransfer(
                uri = file.absolutePath,
                name = file.name,
                size = file.length(),
                mimeType = "application/octet-stream"
            )
        } else {
            null
        }
    }

    fun resolveFolderToOpen(path: String?): File {
        return path
            ?.let(::File)
            ?.let { if (it.isDirectory) it else it.parentFile }
            ?: File(getDownloadsPath())
    }

    fun openContainingFolder(path: String?) {
        val folder = resolveFolderToOpen(path)
        if (folder.exists() && Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(folder)
        }
    }
}
