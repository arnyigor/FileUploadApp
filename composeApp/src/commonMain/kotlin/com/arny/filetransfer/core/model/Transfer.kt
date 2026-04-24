package com.arny.filetransfer.core.model

data class Transfer(
    val id: String,
    val fileInfo: FileInfo,
    val direction: TransferDirection,
    val status: TransferStatus = TransferStatus.IDLE,
    val progress: Float = 0f,
    val bytesTransferred: Long = 0,
    val error: TransferError? = null,
    val startTime: Long? = null,
    val endTime: Long? = null,
    val localUri: String? = null
) {
    val isActive: Boolean get() = status.isActive
    val isCompleted: Boolean get() = status == TransferStatus.COMPLETED
    val isFailed: Boolean get() = status == TransferStatus.FAILED
    val isCancelled: Boolean get() = status == TransferStatus.CANCELLED
    val isFinished: Boolean get() = status.isFinished
    
    val durationMillis: Long?
        get() = startTime?.let { start ->
            endTime?.let { end -> end - start }
        }
    
    val speedBytesPerSecond: Long?
        get() = durationMillis?.let { duration ->
            if (duration > 0) (bytesTransferred * 1000L) / duration else null
        }
    
    val speedFormatted: String?
        get() = speedBytesPerSecond?.let { speed ->
            when {
                speed < 1024 -> "$speed Б/с"
                speed < 1024 * 1024 -> "${speed / 1024} КБ/с"
                else -> String.format("%.1f МБ/с", speed / (1024.0 * 1024))
            }
        }
}

enum class TransferDirection {
    OUTGOING,  // Отправлен
    INCOMING;  // Получен
    
    val isOutgoing: Boolean get() = this == OUTGOING
    val isIncoming: Boolean get() = this == INCOMING
}
