package com.arny.filetransfer.core.constants

object NetworkConstants {
    const val DEFAULT_PORT = 8080
    const val PROTOCOL_VERSION = "1.0"
    const val BUFFER_SIZE = 8192 * 4  // 32KB буфер для стриминга
    const val CONNECTION_TIMEOUT_MS = 10_000L
    const val HEARTBEAT_INTERVAL_MS = 10_000L
    const val CLIENT_TIMEOUT_MS = 25_000L
    const val READ_TIMEOUT_MS = 300_000L  // 5 минут на большой файл
    const val PING_ENDPOINT = "/api/ping"
    const val DISCONNECT_ENDPOINT = "/api/disconnect"
    const val READY_ENDPOINT = "/api/ready"
    const val UPLOAD_META_ENDPOINT = "/api/upload/meta"
    const val UPLOAD_DATA_ENDPOINT = "/api/upload/data"
    const val COMPLETE_ENDPOINT = "/api/upload/complete"
    const val DOWNLOAD_ENDPOINT = "/api/download"
    const val DOWNLOAD_META_ENDPOINT = "/api/download/meta"
    const val CHECKSUM_ALGORITHM = "MD5"

    // Chunked transfer endpoints
    const val UPLOAD_INIT_ENDPOINT = "/upload/init"
    const val UPLOAD_CHUNK_ENDPOINT = "/upload/chunk"
    const val UPLOAD_FINALIZE_ENDPOINT = "/upload/finalize"
    const val UPLOAD_CANCEL_ENDPOINT = "/upload/cancel"
    const val DOWNLOAD_INIT_ENDPOINT = "/download/init"
    const val DOWNLOAD_CHUNK_ENDPOINT = "/download/chunk"
    const val DOWNLOAD_FINALIZE_ENDPOINT = "/download/finalize"

    // Default chunk size: 512KB (balance between overhead and memory)
    const val DEFAULT_CHUNK_SIZE = 512 * 1024
    const val MIN_CHUNK_SIZE = 64 * 1024
    const val MAX_CHUNK_SIZE = 2 * 1024 * 1024
}
