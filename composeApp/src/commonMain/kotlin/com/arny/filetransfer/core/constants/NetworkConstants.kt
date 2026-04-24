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
}
