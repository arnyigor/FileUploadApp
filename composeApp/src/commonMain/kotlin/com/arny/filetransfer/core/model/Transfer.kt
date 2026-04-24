package com.arny.filetransfer.core.model

data class Transfer(
    val id: String,
    val fileInfo: FileInfo,
    val direction: TransferDirection,
    val status: TransferStatus = TransferStatus.IDLE,
    val progress: Float = 0f,
    val bytesTransferred: Long = 0,
    val speedBytesPerSecond: Long? = null,
    val error: TransferError? = null,
    val startTime: Long? = null,
    val endTime: Long? = null,
    val lastProgressUpdateTime: Long? = startTime,
    val localUri: String? = null
) {
    val isActive: Boolean get() = status.isActive
    val isCompleted: Boolean get() = status == TransferStatus.COMPLETED
    val isFailed: Boolean get() = status == TransferStatus.FAILED
    val isCancelled: Boolean get() = status == TransferStatus.CANCELLED
    val isFinished: Boolean get() = status.isFinished

    val durationMillis: Long?
        get() = startTime?.let { start ->
            val finish = endTime ?: if (isActive) System.currentTimeMillis() else return@let null
            (finish - start).coerceAtLeast(0)
        }

    val averageSpeedBytesPerSecond: Long?
        get() = durationMillis?.let { duration ->
            if (duration > 0) (bytesTransferred * 1000L) / duration else null
        }

    val speedFormatted: String?
        get() = (speedBytesPerSecond ?: averageSpeedBytesPerSecond)?.let { speed ->
            when {
                speed < 1024 -> "$speed B/s"
                speed < 1024 * 1024 -> "${speed / 1024} KB/s"
                else -> String.format("%.1f MB/s", speed / (1024.0 * 1024))
            }
        }
}

enum class TransferDirection {
    OUTGOING,
    INCOMING;

    val isOutgoing: Boolean get() = this == OUTGOING
    val isIncoming: Boolean get() = this == INCOMING
}
