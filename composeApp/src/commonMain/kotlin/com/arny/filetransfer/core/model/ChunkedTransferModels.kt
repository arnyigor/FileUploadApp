package com.arny.filetransfer.core.model

import kotlinx.serialization.Serializable

/**
 * Статус chunked transfer
 */
@Serializable
enum class ChunkedTransferStatus {
    PENDING,          // Transfer создан, ожидает старта
    IN_PROGRESS,      // Активно передаётся
    PAUSED,           // Приостановлен пользователем
    RESUMING,         // Возобновление после паузы/рестарта
    COMPLETED,        // Успешно завершён
    FAILED,           // Ошибка передачи
    CANCELLED          // Отменён пользователем
}

/**
 * Состояние chunked transfer для persistence
 */
@Serializable
data class ChunkedTransferState(
    val transferId: String,
    val fileName: String,
    val fileUri: String,
    val mimeType: String,
    val totalSize: Long,
    val transferredBytes: Long = 0,
    val chunkSize: Int = DEFAULT_CHUNK_SIZE,
    val currentChunkIndex: Int = 0,
    val status: ChunkedTransferStatus = ChunkedTransferStatus.PENDING,
    val direction: TransferDirection = TransferDirection.OUTGOING, // UPLOAD = отправка
    val serverAddress: String = "",
    val serverPort: Int = 0,
    val errorMessage: String? = null,
    val checksum: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUpdateAt: Long = System.currentTimeMillis()
) {
    val progressPercent: Float
        get() = if (totalSize > 0) (transferredBytes.toFloat() / totalSize * 100) else 0f

    val remainingBytes: Long
        get() = (totalSize - transferredBytes).coerceAtLeast(0)

    val totalChunks: Int
        get() = ((totalSize + chunkSize - 1) / chunkSize).toInt()

    val isResumable: Boolean
        get() = status in listOf(
            ChunkedTransferStatus.PAUSED,
            ChunkedTransferStatus.RESUMING,
            ChunkedTransferStatus.IN_PROGRESS
        ) && transferredBytes > 0

    companion object {
        const val DEFAULT_CHUNK_SIZE = 512 * 1024  // 512KB - баланс между overhead и памятью
        const val MIN_CHUNK_SIZE = 64 * 1024       // 64KB минимум
        const val MAX_CHUNK_SIZE = 2 * 1024 * 1024 // 2MB максимум
    }
}

/**
 * Метаданные chunk для передачи
 */
@Serializable
data class ChunkInfo(
    val transferId: String,
    val chunkIndex: Int,
    val totalChunks: Int,
    val offset: Long,
    val size: Int,
    val hash: String? = null
)

/**
 * Ответ сервера на chunk
 */
@Serializable
data class ChunkResponse(
    val success: Boolean,
    val chunkIndex: Int,
    val bytesReceived: Long,
    val message: String? = null,
    val error: String? = null
)

/**
 * Запрос на инициализацию transfer
 */
@Serializable
data class TransferInitRequest(
    val transferId: String,
    val fileName: String,
    val fileSize: Long,
    val mimeType: String,
    val chunkSize: Int = ChunkedTransferState.DEFAULT_CHUNK_SIZE
)

/**
 * Ответ сервера на инициализацию
 */
@Serializable
data class TransferInitResponse(
    val success: Boolean,
    val transferId: String,
    val serverChunksExpected: Int? = null,
    val resumeFromChunk: Int? = null,  // Для возобновления прерванного transfer
    val message: String? = null,
    val error: String? = null
)

/**
 * Запрос на финализацию transfer
 */
@Serializable
data class TransferFinalizeRequest(
    val transferId: String,
    val totalChunks: Int,
    val expectedSize: Long,
    val checksum: String? = null
)

/**
 * Ответ на финализацию
 */
@Serializable
data class TransferFinalizeResponse(
    val success: Boolean,
    val transferId: String,
    val finalSize: Long,
    val checksum: String? = null,
    val message: String? = null,
    val error: String? = null
)