package com.arny.filetransfer.core.model

import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable

@Serializable
data class TransferHistoryItem(
    val id: String,
    val fileName: String,
    val fileSize: Long,
    val fileSizeFormatted: String,
    val direction: TransferDirection,
    val status: TransferStatus,
    val mimeType: String = "application/octet-stream",
    val localUri: String? = null,
    val checksum: String? = null,
    val timestamp: Long,
    val errorMessage: String? = null
) {
    val canOpen: Boolean
        get() = status == TransferStatus.COMPLETED &&
                (!localUri.isNullOrBlank() || direction.isIncoming)

    val canTryOpen: Boolean
        get() = !localUri.isNullOrBlank()

    val canShowOpenAction: Boolean
        get() = status == TransferStatus.COMPLETED

    val timestampFormatted: String
        get() {
            val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(timestamp)
            return instant.toString()
        }
    
    companion object {
        fun from(transfer: Transfer): TransferHistoryItem {
            return TransferHistoryItem(
                id = transfer.id,
                fileName = transfer.fileInfo.name,
                fileSize = transfer.fileInfo.size,
                fileSizeFormatted = transfer.fileInfo.sizeFormatted,
                direction = transfer.direction,
                status = transfer.status,
                mimeType = transfer.fileInfo.mimeType,
                localUri = transfer.localUri,
                checksum = transfer.fileInfo.checksum,
                timestamp = Clock.System.now().toEpochMilliseconds(),
                errorMessage = transfer.error?.message
            )
        }
    }
}
