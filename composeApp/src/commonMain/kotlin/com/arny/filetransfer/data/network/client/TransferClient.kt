package com.arny.filetransfer.data.network.client

import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.ChunkResponse
import com.arny.filetransfer.core.model.FileInfo
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.core.model.TransferError
import com.arny.filetransfer.core.model.TransferFinalizeRequest
import com.arny.filetransfer.core.model.TransferFinalizeResponse
import com.arny.filetransfer.core.model.TransferInitRequest
import com.arny.filetransfer.core.model.TransferInitResponse
import com.arny.filetransfer.core.util.createTransferId
import com.arny.filetransfer.data.network.protocol.PingResponse
import com.arny.filetransfer.data.network.protocol.TransferMetadata
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.TransferRepository
import com.arny.filetransfer.network.HttpClientFactory
import com.arny.filetransfer.platform.FileContentReader
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class TransferClient(
    private val fileContentReader: FileContentReader
) : TransferRepository {

    private var httpClient: HttpClient? = null

    private fun getClient(): HttpClient {
        return httpClient ?: HttpClientFactory.create().also { httpClient = it }
    }

    private fun buildUrl(address: NetworkAddress, endpoint: String): String {
        return "http://${address.fullAddress}$endpoint"
    }

    override suspend fun ping(address: NetworkAddress): Result<Boolean> {
        return try {
            val response: PingResponse = getClient().get(buildUrl(address, NetworkConstants.PING_ENDPOINT)).body()
            Result.Success(response.success && response.version == NetworkConstants.PROTOCOL_VERSION)
        } catch (e: Exception) {
            Result.Error(TransferError.ConnectionFailed(address.host, address.port).message, e)
        }
    }

    override suspend fun disconnect(address: NetworkAddress): Result<Unit> {
        return try {
            getClient().post(buildUrl(address, NetworkConstants.DISCONNECT_ENDPOINT))
            Result.Success(Unit)
        } catch (e: Exception) {
            Result.Error(TransferError.ConnectionFailed(address.host, address.port).message, e)
        }
    }

    override suspend fun checkServerReady(address: NetworkAddress): Result<Boolean> {
        return try {
            val response: PingResponse = getClient().get(buildUrl(address, NetworkConstants.PING_ENDPOINT)).body()
            Result.Success(response.ready)
        } catch (e: Exception) {
            Result.Error(TransferError.ConnectionFailed(address.host, address.port).message, e)
        }
    }

    override suspend fun sendFile(address: NetworkAddress, file: FileToTransfer): Flow<Result<FileInfo>> = flow {
        val transferId = createTransferId()
        emit(Result.Loading)

        try {
            val chunkSize = NetworkConstants.DEFAULT_CHUNK_SIZE
            val totalChunks = ((file.size + chunkSize - 1) / chunkSize).toInt()
            val initResponse: TransferInitResponse = getClient().post(
                buildUrl(address, NetworkConstants.UPLOAD_INIT_ENDPOINT)
            ) {
                contentType(ContentType.Application.Json)
                setBody(
                    TransferInitRequest(
                        transferId = transferId,
                        fileName = file.name,
                        fileSize = file.size,
                        mimeType = file.mimeType,
                        chunkSize = chunkSize
                    )
                )
            }.body()

            if (!initResponse.success) {
                emit(Result.Error(initResponse.error ?: "Server rejected file"))
                return@flow
            }

            var currentChunk = initResponse.resumeFromChunk ?: 0
            var totalBytesTransferred = currentChunk.toLong() * chunkSize
            var lastEmitTime = 0L

            while (currentChunk < totalChunks) {
                coroutineContext.ensureActive()

                val offset = currentChunk.toLong() * chunkSize
                val currentChunkSize = minOf(chunkSize, (file.size - offset).toInt())
                val chunk = fileContentReader.readChunk(file.uri, offset, currentChunkSize)

                val chunkResponse: ChunkResponse = getClient().post(
                    buildUrl(address, "${NetworkConstants.UPLOAD_CHUNK_ENDPOINT}/$transferId")
                ) {
                    contentType(ContentType.Application.OctetStream)
                    header("X-Chunk-Index", currentChunk.toString())
                    header("X-Chunk-Number", (currentChunk + 1).toString())
                    header("X-Total-Chunks", totalChunks.toString())
                    setBody(chunk)
                }.body()

                if (!chunkResponse.success) {
                    if (chunkResponse.isCancellationResponse()) {
                        throw CancellationException("Cancelled by server")
                    }
                    emit(Result.Error(chunkResponse.error ?: "Chunk $currentChunk failed"))
                    return@flow
                }

                currentChunk++
                totalBytesTransferred += currentChunkSize

                val currentTime = System.currentTimeMillis()
                if (currentTime - lastEmitTime >= PROGRESS_THROTTLE_MS || currentChunk == totalChunks) {
                    lastEmitTime = currentTime
                    val progress = totalBytesTransferred.toFloat() / file.size.toFloat()

                    emit(
                        Result.Progress(
                            data = FileInfo(
                                name = file.name,
                                size = file.size,
                                mimeType = file.mimeType
                            ),
                            progress = progress,
                            bytesTransferred = totalBytesTransferred
                        )
                    )
                }
            }

            val finalizeResponse: TransferFinalizeResponse = getClient().post(
                buildUrl(address, "${NetworkConstants.UPLOAD_FINALIZE_ENDPOINT}/$transferId")
            ) {
                contentType(ContentType.Application.Json)
                setBody(
                    TransferFinalizeRequest(
                        transferId = transferId,
                        totalChunks = totalChunks,
                        expectedSize = file.size
                    )
                )
            }.body()

            if (finalizeResponse.success) {
                emit(
                    Result.Success(
                        FileInfo(
                            name = file.name,
                            size = file.size,
                            mimeType = file.mimeType,
                            checksum = finalizeResponse.checksum
                        )
                    )
                )
            } else {
                emit(Result.Error(finalizeResponse.error ?: "Transfer finalize failed"))
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                runCatching {
                    getClient().post(buildUrl(address, "${NetworkConstants.UPLOAD_CANCEL_ENDPOINT}/$transferId"))
                }
            }
            throw e
        } catch (e: Exception) {
            emit(Result.Error(TransferError.Unknown(e.message ?: "Unknown error", e).message, e))
        }
    }

    override suspend fun requestFile(address: NetworkAddress, fileId: String): Flow<Result<FileToTransfer>> = flow {
        emit(Result.Loading)

        try {
            val response: TransferMetadata = getClient().get(
                buildUrl(address, "${NetworkConstants.DOWNLOAD_META_ENDPOINT}/$fileId")
            ).body()

            emit(
                Result.Success(
                    FileToTransfer(
                        uri = "",
                        name = response.fileName,
                        size = response.fileSize,
                        mimeType = response.mimeType
                    )
                )
            )
        } catch (e: Exception) {
            emit(Result.Error(TransferError.ConnectionFailed(address.host, address.port).message, e))
        }
    }

    override suspend fun cancelTransfer(transferId: String) {
        // Cancellation is handled by the coroutine that owns the active HTTP request.
    }

    fun close() {
        httpClient?.close()
        httpClient = null
    }

    private fun ChunkResponse.isCancellationResponse(): Boolean {
        val message = error ?: return false
        return message == TRANSFER_NOT_FOUND || message.contains("cancel", ignoreCase = true)
    }

    private companion object {
        const val PROGRESS_THROTTLE_MS = 250L
        const val TRANSFER_NOT_FOUND = "Transfer not found"
    }
}
