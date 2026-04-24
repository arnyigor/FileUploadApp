package com.arny.filetransfer.data.network.protocol

import kotlinx.serialization.Serializable

@Serializable
data class TransferMetadata(
    val transferId: String,
    val fileName: String,
    val fileSize: Long,
    val mimeType: String,
    val checksum: String? = null,
    val protocolVersion: String = "1.0"
)

@Serializable
data class TransferResponse(
    val success: Boolean,
    val transferId: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val checksum: String? = null,
    val message: String? = null,
    val error: String? = null
)

@Serializable
data class PingResponse(
    val success: Boolean,
    val version: String,
    val ready: Boolean = false
)

object ProtocolMessages {
    const val MSG_PING = "PING"
    const val MSG_PONG = "PONG"
    const val MSG_READY = "READY"
    const val MSG_NOT_READY = "NOT_READY"
    const val MSG_SEND_META = "SEND_META"
    const val MSG_SEND_DATA = "SEND_DATA"
    const val MSG_COMPLETE = "COMPLETE"
    const val MSG_ERROR = "ERROR"
    const val MSG_CANCEL = "CANCEL"
}
