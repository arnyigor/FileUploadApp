package com.arny.filetransfer.transfer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.core.util.createTransferId
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.network.HttpClientFactory
import com.arny.filetransfer.platform.FileContentReader
import com.arny.filetransfer.service.TransferForegroundService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive

class ChunkedTransferManager(
    private val context: Context,
    private val fileContentReader: FileContentReader,
    private val transferStateRepository: TransferStateRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient: HttpClient by lazy { HttpClientFactory.create() }

    private val _activeTransfers = MutableStateFlow<Map<String, ChunkedTransferJob>>(emptyMap())
    val activeTransfers: StateFlow<Map<String, ChunkedTransferJob>> = _activeTransfers.asStateFlow()

    private val _transferProgress = MutableSharedFlow<TransferProgress>()
    val transferProgress: SharedFlow<TransferProgress> = _transferProgress.asSharedFlow()

    private val cancellationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != TransferForegroundService.ACTION_TRANSFER_CANCELLED) return
            val transferId = intent.getStringExtra(TransferForegroundService.EXTRA_TRANSFER_ID) ?: return
            cancelTransfer(transferId, notifyService = false)
        }
    }

    init {
        ContextCompat.registerReceiver(
            context,
            cancellationReceiver,
            IntentFilter(TransferForegroundService.ACTION_TRANSFER_CANCELLED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    fun startUpload(
        address: NetworkAddress,
        file: FileToTransfer,
        chunkSize: Int = ChunkedTransferState.DEFAULT_CHUNK_SIZE
    ): Flow<TransferProgress> = channelFlow {
        val transferId = createTransferId()

        val initialState = ChunkedTransferState(
            transferId = transferId,
            fileName = file.name,
            fileUri = file.uri,
            mimeType = file.mimeType,
            totalSize = file.size,
            chunkSize = chunkSize,
            direction = TransferDirection.OUTGOING,
            serverAddress = address.host,
            serverPort = address.port,
            status = ChunkedTransferStatus.IN_PROGRESS
        )

        TransferForegroundService.startService(context)
        transferStateRepository.saveTransferState(initialState)

        val progressCollector = launch {
            _transferProgress
                .filter { it.transferId == transferId }
                .collect { progress ->
                    send(progress)
                    if (progress.status in TERMINAL_STATUSES) {
                        close()
                    }
                }
        }

        val job = scope.launch {
            try {
                executeChunkedUpload(address, transferId, file, chunkSize)
            } catch (e: CancellationException) {
                sendCancelToServer(address, transferId)
                transferStateRepository.updateTransferState(transferId) {
                    it.copy(status = ChunkedTransferStatus.CANCELLED)
                }
                TransferForegroundService.updateTransfer(
                    context = context,
                    transferId = transferId,
                    fileName = file.name,
                    progress = 0,
                    status = ChunkedTransferStatus.CANCELLED
                )
                _transferProgress.emit(
                    TransferProgress(
                        transferId = transferId,
                        fileName = file.name,
                        status = ChunkedTransferStatus.CANCELLED,
                        bytesTransferred = 0,
                        totalBytes = file.size,
                        progress = 0f,
                        error = "Transfer cancelled"
                    )
                )
            } catch (e: Exception) {
                transferStateRepository.updateTransferState(transferId) {
                    it.copy(
                        status = ChunkedTransferStatus.FAILED,
                        errorMessage = e.message
                    )
                }
                TransferForegroundService.updateTransfer(
                    context = context,
                    transferId = transferId,
                    fileName = file.name,
                    progress = 0,
                    status = ChunkedTransferStatus.FAILED
                )
                _transferProgress.emit(
                    TransferProgress(
                        transferId = transferId,
                        fileName = file.name,
                        status = ChunkedTransferStatus.FAILED,
                        bytesTransferred = 0,
                        totalBytes = file.size,
                        progress = 0f,
                        error = e.message
                    )
                )
            } finally {
                _activeTransfers.update { it - transferId }
            }
        }

        _activeTransfers.update { it + (transferId to ChunkedTransferJob(transferId, job)) }

        send(
            TransferProgress(
                transferId = transferId,
                fileName = file.name,
                status = ChunkedTransferStatus.IN_PROGRESS,
                bytesTransferred = 0,
                totalBytes = file.size,
                progress = 0f
            )
        )

        awaitClose {
            progressCollector.cancel()
            if (job.isActive) {
                job.cancel()
            }
        }
    }

    private suspend fun sendCancelToServer(address: NetworkAddress, transferId: String) {
        withContext(NonCancellable) {
            runCatching {
                val baseUrl = "http://${address.fullAddress}"
                httpClient.post("$baseUrl${NetworkConstants.UPLOAD_CANCEL_ENDPOINT}/$transferId")
            }
        }
    }

    private suspend fun executeChunkedUpload(
        address: NetworkAddress,
        transferId: String,
        file: FileToTransfer,
        chunkSize: Int
    ) {
        val baseUrl = "http://${address.fullAddress}"
        val totalChunks = ((file.size + chunkSize - 1) / chunkSize).toInt()

        val initRequest = TransferInitRequest(
            transferId = transferId,
            fileName = file.name,
            fileSize = file.size,
            mimeType = file.mimeType,
            chunkSize = chunkSize
        )

        val initResponse: TransferInitResponse = httpClient.post("$baseUrl${NetworkConstants.UPLOAD_INIT_ENDPOINT}") {
            contentType(ContentType.Application.Json)
            setBody(initRequest)
        }.body()

        if (!initResponse.success) {
            throw Exception(initResponse.error ?: "Server rejected transfer")
        }

        var currentChunk = initResponse.resumeFromChunk ?: 0
        var bytesSent = currentChunk.toLong() * chunkSize
        var lastEmitTime = 0L

        while (currentChunk < totalChunks) {
            currentCoroutineContext().ensureActive()

            val offset = currentChunk.toLong() * chunkSize
            val remainingBytes = file.size - offset
            val currentChunkSize = minOf(chunkSize, remainingBytes.toInt())
            val chunkData = fileContentReader.readChunk(file.uri, offset, currentChunkSize)

            val chunkResponse: ChunkResponse = httpClient.post("$baseUrl${NetworkConstants.UPLOAD_CHUNK_ENDPOINT}/$transferId") {
                contentType(ContentType.Application.OctetStream)
                header("X-Chunk-Index", currentChunk.toString())
                header("X-Chunk-Number", (currentChunk + 1).toString())
                header("X-Total-Chunks", totalChunks.toString())
                setBody(chunkData)
            }.body()

            if (!chunkResponse.success) {
                if (chunkResponse.isCancellationResponse()) {
                    throw CancellationException("Cancelled by server")
                }
                throw Exception(chunkResponse.error ?: "Chunk $currentChunk failed")
            }

            bytesSent += chunkData.size
            currentChunk++

            val currentTime = System.currentTimeMillis()
            if (currentTime - lastEmitTime >= PROGRESS_THROTTLE_MS || currentChunk == totalChunks) {
                lastEmitTime = currentTime

                transferStateRepository.updateTransferState(transferId) { state ->
                    state.copy(
                        transferredBytes = bytesSent,
                        currentChunkIndex = currentChunk
                    )
                }

                val progress = TransferProgress(
                    transferId = transferId,
                    fileName = file.name,
                    status = ChunkedTransferStatus.IN_PROGRESS,
                    bytesTransferred = bytesSent,
                    totalBytes = file.size,
                    progress = bytesSent.toFloat() / file.size,
                    currentChunk = currentChunk,
                    totalChunks = totalChunks
                )

                _transferProgress.emit(progress)
                TransferForegroundService.updateTransfer(
                    context = context,
                    transferId = transferId,
                    fileName = file.name,
                    progress = (progress.progress * 100).toInt(),
                    status = ChunkedTransferStatus.IN_PROGRESS
                )
            }
        }

        val finalizeRequest = TransferFinalizeRequest(
            transferId = transferId,
            totalChunks = totalChunks,
            expectedSize = file.size
        )

        val finalizeResponse: TransferFinalizeResponse = httpClient.post("$baseUrl${NetworkConstants.UPLOAD_FINALIZE_ENDPOINT}/$transferId") {
            contentType(ContentType.Application.Json)
            setBody(finalizeRequest)
        }.body()

        transferStateRepository.updateTransferState(transferId) { state ->
            state.copy(
                status = if (finalizeResponse.success) ChunkedTransferStatus.COMPLETED else ChunkedTransferStatus.FAILED,
                transferredBytes = finalizeResponse.finalSize,
                checksum = finalizeResponse.checksum,
                errorMessage = finalizeResponse.error
            )
        }

        _transferProgress.emit(
            TransferProgress(
                transferId = transferId,
                fileName = file.name,
                status = if (finalizeResponse.success) ChunkedTransferStatus.COMPLETED else ChunkedTransferStatus.FAILED,
                bytesTransferred = bytesSent,
                totalBytes = file.size,
                progress = 1f
            )
        )

        TransferForegroundService.updateTransfer(
            context = context,
            transferId = transferId,
            fileName = file.name,
            progress = 100,
            status = if (finalizeResponse.success) ChunkedTransferStatus.COMPLETED else ChunkedTransferStatus.FAILED
        )

        // Cleanup: remove from active transfers after completion
        // Service will auto-stop after delay if no more active transfers
        _activeTransfers.update { it - transferId }
    }

    suspend fun resumeTransfer(transferId: String) {
        val state = transferStateRepository.getTransfer(transferId) ?: return
        if (!state.isResumable) return

        TransferForegroundService.startService(context)

        val address = NetworkAddress(state.serverAddress, state.serverPort)
        val file = FileToTransfer(
            uri = state.fileUri,
            name = state.fileName,
            size = state.totalSize,
            mimeType = state.mimeType
        )

        scope.launch {
            executeChunkedUpload(address, transferId, file, state.chunkSize)
        }
    }

    suspend fun resumeAllPendingTransfers() {
        val pendingList = transferStateRepository.getPendingTransfers().first()
        pendingList.filter { it.isResumable }.forEach { state ->
            resumeTransfer(state.transferId)
        }
    }

    fun pauseTransfer(transferId: String) {
        _activeTransfers.value[transferId]?.job?.cancel()
        _activeTransfers.update { it - transferId }

        scope.launch {
            transferStateRepository.updateTransferState(transferId) { state ->
                val progress = ((state.transferredBytes.toFloat() / state.totalSize) * 100).toInt()
                TransferForegroundService.updateTransfer(
                    context = context,
                    transferId = transferId,
                    fileName = state.fileName,
                    progress = progress,
                    status = ChunkedTransferStatus.PAUSED
                )
                state.copy(status = ChunkedTransferStatus.PAUSED)
            }
        }
    }

    fun cancelTransfer(transferId: String) {
        cancelTransfer(transferId, notifyService = true)
    }

    private fun cancelTransfer(transferId: String, notifyService: Boolean) {
        _activeTransfers.value[transferId]?.job?.cancel()
        _activeTransfers.update { it - transferId }

        scope.launch {
            transferStateRepository.removeTransfer(transferId)
            if (notifyService) {
                TransferForegroundService.cancelTransfer(context, transferId)
            }
        }
    }

    fun getPendingTransfersFlow(): Flow<List<ChunkedTransferState>> {
        return transferStateRepository.getPendingTransfers()
    }

    suspend fun cleanupTransfers() {
        transferStateRepository.cleanupCompletedTransfers()
    }

    fun release() {
        runCatching {
            context.unregisterReceiver(cancellationReceiver)
        }
        scope.cancel()
        httpClient.close()
    }

    data class ChunkedTransferJob(
        val transferId: String,
        val job: Job
    )

    private fun ChunkResponse.isCancellationResponse(): Boolean {
        val message = error ?: return false
        return message == TRANSFER_NOT_FOUND || message.contains("cancel", ignoreCase = true)
    }

    private companion object {
        const val PROGRESS_THROTTLE_MS = 250L
        const val TRANSFER_NOT_FOUND = "Transfer not found"

        val TERMINAL_STATUSES = setOf(
            ChunkedTransferStatus.COMPLETED,
            ChunkedTransferStatus.FAILED,
            ChunkedTransferStatus.CANCELLED
        )
    }
}

data class TransferProgress(
    val transferId: String,
    val fileName: String,
    val status: ChunkedTransferStatus,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val progress: Float,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val error: String? = null
) {
    val progressPercent: Int
        get() = (progress * 100).toInt()
}
