package com.arny.filetransfer.domain.model

data class FileToTransfer(
    val uri: String,
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream"
) {
    val sizeFormatted: String
        get() = com.arny.filetransfer.core.model.FileInfo.formatFileSize(size)
}
