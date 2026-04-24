package com.arny.filetransfer.data.network.server

import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import com.arny.filetransfer.data.network.protocol.PingResponse
import com.arny.filetransfer.data.network.protocol.TransferMetadata
import com.arny.filetransfer.data.network.protocol.TransferResponse
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.ServerRepository
import com.arny.filetransfer.network.appJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

actual class TransferServer actual constructor(
    private val getDownloadsPath: () -> String
) : ServerRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = MutableStateFlow(false)
    private val clients = MutableStateFlow<List<ConnectedClient>>(emptyList())
    private val incoming = MutableSharedFlow<FileToTransfer>()
    private val incomingProgressFlow = MutableSharedFlow<com.arny.filetransfer.domain.repository.TransferProgress>()
    private val serverErrors = MutableSharedFlow<String>()
    private val activeTransfers = ConcurrentHashMap<String, TransferMetadata>()
    private val clientJobs = mutableSetOf<Job>()
    private val activeSockets = mutableSetOf<Socket>()
    private var clientMonitorJob: Job? = null
    private var serverSocket: ServerSocket? = null

    // Chunked transfer state tracking
    private val chunkedTransfers = ConcurrentHashMap<String, ChunkedTransferContext>()

    actual override val isRunning: StateFlow<Boolean> = running.asStateFlow()
    actual override val connectedClients: StateFlow<List<ConnectedClient>> = clients.asStateFlow()
    actual override val incomingFiles: SharedFlow<FileToTransfer> = incoming.asSharedFlow()
    actual override val incomingProgress: SharedFlow<com.arny.filetransfer.domain.repository.TransferProgress> = incomingProgressFlow.asSharedFlow()
    actual override val errors: SharedFlow<String> = serverErrors.asSharedFlow()

    actual override suspend fun start(port: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (running.value) {
                return@withContext Result.Success(Unit)
            }

            val socket = ServerSocket(port)
            serverSocket = socket
            running.value = true

            clientMonitorJob?.cancel()
            clientMonitorJob = scope.launch {
                monitorClientTimeouts()
            }

            scope.launch {
                while (running.value) {
                    runCatching {
                        val client = socket.accept()
                        synchronized(activeSockets) {
                            activeSockets.add(client)
                        }
                        val job = launch { handleClient(client) }
                        synchronized(clientJobs) {
                            clientJobs.add(job)
                        }
                        job.invokeOnCompletion {
                            synchronized(clientJobs) {
                                clientJobs.remove(job)
                            }
                        }
                    }.onFailure { error ->
                        if (running.value) {
                            serverErrors.emit("Ошибка соединения: ${error.message}")
                        }
                    }
                }
            }

            Result.Success(Unit)
        } catch (e: Exception) {
            running.value = false
            clientMonitorJob?.cancel()
            clientMonitorJob = null
            clients.value = emptyList()
            serverErrors.emit("Не удалось запустить сервер: ${e.message}")
            Result.Error("Не удалось запустить сервер: ${e.message}", e)
        }
    }

    actual override suspend fun stop() {
        running.value = false
        clientMonitorJob?.cancel()
        clientMonitorJob = null
        serverSocket?.close()
        serverSocket = null
        activeTransfers.clear()
        clients.value = emptyList()
        chunkedTransfers.values.forEach { it.outputFile.delete() }
        chunkedTransfers.clear()
        synchronized(activeSockets) {
            activeSockets.forEach { socket ->
                runCatching { socket.close() }
            }
            activeSockets.clear()
        }
        synchronized(clientJobs) {
            clientJobs.forEach { it.cancel() }
            clientJobs.clear()
        }
    }

    actual override suspend fun acceptFile(file: FileToTransfer): Result<FileInfo> {
        return Result.Success(
            FileInfo(
                name = file.name,
                size = file.size,
                mimeType = file.mimeType
            )
        )
    }

    actual override suspend fun rejectFile(fileId: String) {
        activeTransfers.remove(fileId)
        cancelChunkedTransfer(fileId)
    }

    private suspend fun handleClient(socket: Socket) {
        val clientId = socket.inetAddress?.hostAddress ?: socket.remoteSocketAddress.toString()
        var trackedClient = false
        socket.use { client ->
            try {
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            val requestLine = input.readHttpLine()
            if (requestLine.isBlank()) {
                output.respondText(400, "Bad Request")
                return
            }

            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                output.respondText(400, "Bad Request")
                return
            }

            val method = parts[0]
            val path = parts[1]
            val headers = readHeaders(input)
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val isPing = method == "GET" && path == NetworkConstants.PING_ENDPOINT
            if (!isPing) {
                registerClient(clientId, socket.port)
                trackedClient = true
            }

            when {
                method == "GET" && path == NetworkConstants.PING_ENDPOINT -> {
                    touchClient(clientId, socket.port)
                    output.respondJson(
                        PingResponse(
                            success = true,
                            version = NetworkConstants.PROTOCOL_VERSION,
                            ready = true
                        )
                    )
                }
                method == "POST" && path == NetworkConstants.DISCONNECT_ENDPOINT -> {
                    markClientDisconnected(clientId)
                    output.respondJson(
                        TransferResponse(
                            success = true,
                            message = "Disconnected"
                        )
                    )
                }
                // ===== CHUNKED UPLOAD ENDPOINTS =====
                method == "POST" && path == NetworkConstants.UPLOAD_INIT_ENDPOINT -> {
                    val body = input.readExactly(contentLength).decodeToString()
                    val request = appJson().decodeFromString<TransferInitRequest>(body)
                    val response = initializeChunkedTransfer(request)
                    output.respondJson(response)
                }
                method == "POST" && path.startsWith(NetworkConstants.UPLOAD_CHUNK_ENDPOINT + "/") -> {
                    val transferId = path.substringAfterLast("/")
                    val chunkIndex = headers["x-chunk-index"]?.toIntOrNull() ?: 0
                    val totalChunks = headers["x-total-chunks"]?.toIntOrNull() ?: 0
                    val bytes = input.readExactly(contentLength)

                    val response = handleChunk(transferId, bytes, chunkIndex, totalChunks)
                    output.respondJson(response)
                }
                method == "POST" && path.startsWith(NetworkConstants.UPLOAD_FINALIZE_ENDPOINT + "/") -> {
                    val transferId = path.substringAfterLast("/")
                    val body = input.readExactly(contentLength).decodeToString()
                    val request = appJson().decodeFromString<TransferFinalizeRequest>(body)
                    val response = finalizeChunkedTransfer(request)
                    output.respondJson(response)
                }
                method == "POST" && path.startsWith(NetworkConstants.UPLOAD_CANCEL_ENDPOINT + "/") -> {
                    val transferId = path.substringAfterLast("/")
                    val cancelled = cancelChunkedTransfer(transferId)
                    output.respondJson(
                        TransferResponse(
                            success = cancelled,
                            transferId = transferId,
                            message = if (cancelled) "Transfer cancelled" else null,
                            error = if (cancelled) null else "Transfer not found"
                        )
                    )
                }
                // ===== LEGACY ENDPOINTS (for compatibility) =====
                method == "POST" && path == NetworkConstants.UPLOAD_META_ENDPOINT -> {
                    val body = input.readExactly(contentLength).decodeToString()
                    val metadata = appJson().decodeFromString<TransferMetadata>(body)
                    activeTransfers[metadata.transferId] = metadata
                    output.respondJson(
                        TransferResponse(
                            success = true,
                            transferId = metadata.transferId,
                            message = "Готов к приёму"
                        )
                    )
                }
                method == "POST" && path == NetworkConstants.UPLOAD_DATA_ENDPOINT -> {
                    val transferId = headers["x-transfer-id"]
                    val metadata = transferId?.let(activeTransfers::remove)
                    val bytes = input.readExactly(contentLength)

                    if (metadata == null) {
                        output.respondJson(
                            TransferResponse(
                                success = false,
                                transferId = transferId,
                                error = "Метаданные передачи не найдены"
                            )
                        )
                        return
                    }

                    val outputFile = uniqueFile(File(getDownloadsPath()), metadata.fileName)
                    outputFile.parentFile?.mkdirs()
                    outputFile.writeBytes(bytes)

                    incoming.emit(
                        FileToTransfer(
                            uri = outputFile.absolutePath,
                            name = outputFile.name,
                            size = outputFile.length(),
                            mimeType = metadata.mimeType
                        )
                    )

                    output.respondJson(
                        TransferResponse(
                            success = true,
                            transferId = transferId,
                            message = "Файл получен"
                        )
                    )
                }
                else -> output.respondText(404, "Not Found")
            }
            } finally {
                if (trackedClient) {
                    unregisterClient(clientId)
                }
                synchronized(activeSockets) {
                    activeSockets.remove(socket)
                }
            }
        }
    }

    private fun registerClient(host: String, port: Int?) {
        val now = System.currentTimeMillis()
        clients.update { current ->
            val existing = current.firstOrNull { it.id == host }
            val updated = existing?.copy(
                port = port,
                activeRequests = existing.activeRequests + 1,
                lastSeenMillis = now,
                status = ClientConnectionStatus.CONNECTED
            ) ?: ConnectedClient(
                id = host,
                host = host,
                port = port,
                activeRequests = 1,
                lastSeenMillis = now,
                status = ClientConnectionStatus.CONNECTED
            )

            (current.filterNot { it.id == host } + updated)
                .sortedByDescending { it.lastSeenMillis }
        }
    }

    private fun touchClient(host: String, port: Int?) {
        val now = System.currentTimeMillis()
        clients.update { current ->
            val existing = current.firstOrNull { it.id == host }
            val updated = existing?.copy(
                port = port,
                lastSeenMillis = now,
                status = ClientConnectionStatus.CONNECTED
            ) ?: ConnectedClient(
                id = host,
                host = host,
                port = port,
                activeRequests = 0,
                lastSeenMillis = now,
                status = ClientConnectionStatus.CONNECTED
            )

            (current.filterNot { it.id == host } + updated)
                .sortedByDescending { it.lastSeenMillis }
        }
    }

    private fun unregisterClient(host: String) {
        val now = System.currentTimeMillis()
        clients.update { current ->
            current.map { client ->
                if (client.id == host) {
                    client.copy(
                        activeRequests = (client.activeRequests - 1).coerceAtLeast(0),
                        lastSeenMillis = now
                    )
                } else {
                    client
                }
            }.sortedByDescending { it.lastSeenMillis }
        }
    }

    private fun markClientDisconnected(host: String) {
        val now = System.currentTimeMillis()
        clients.update { current ->
            current.map { client ->
                if (client.id == host) {
                    client.copy(
                        activeRequests = 0,
                        lastSeenMillis = now,
                        status = ClientConnectionStatus.DISCONNECTED
                    )
                } else {
                    client
                }
            }.sortedByDescending { it.lastSeenMillis }
        }
    }

    private suspend fun monitorClientTimeouts() {
        while (running.value) {
            delay(NetworkConstants.HEARTBEAT_INTERVAL_MS)
            val now = System.currentTimeMillis()
            clients.update { current ->
                current.map { client ->
                    if (
                        client.status == ClientConnectionStatus.CONNECTED &&
                        client.activeRequests == 0 &&
                        now - client.lastSeenMillis > NetworkConstants.CLIENT_TIMEOUT_MS
                    ) {
                        client.copy(status = ClientConnectionStatus.DISCONNECTED)
                    } else {
                        client
                    }
                }.sortedByDescending { it.lastSeenMillis }
            }
        }
    }

    private fun readHeaders(input: BufferedInputStream): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readHttpLine()
            if (line.isBlank()) break
            val separator = line.indexOf(':')
            if (separator > 0) {
                headers[line.substring(0, separator).lowercase()] = line.substring(separator + 1).trim()
            }
        }
        return headers
    }

    private fun BufferedInputStream.readHttpLine(): String {
        val bytes = mutableListOf<Byte>()
        while (true) {
            val next = read()
            if (next == -1 || next == '\n'.code) break
            if (next != '\r'.code) {
                bytes.add(next.toByte())
            }
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun BufferedInputStream.readExactly(length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = read(bytes, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) bytes else bytes.copyOf(offset)
    }

    private inline fun <reified T> OutputStream.respondJson(body: T) {
        val json = appJson().encodeToString(body).encodeToByteArray()
        writeResponse(200, "application/json; charset=utf-8", json)
    }

    private fun OutputStream.respondText(status: Int, body: String) {
        writeResponse(status, "text/plain; charset=utf-8", body.encodeToByteArray())
    }

    private fun OutputStream.writeResponse(status: Int, contentType: String, body: ByteArray) {
        val statusText = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        write(header.encodeToByteArray())
        write(body)
        flush()
    }

    private fun uniqueFile(directory: File, fileName: String): File {
        val initial = File(directory, fileName)
        if (!initial.exists()) return initial

        val nameWithoutExtension = initial.nameWithoutExtension
        val extension = initial.extension
        var index = 1
        while (true) {
            val candidateName = if (extension.isEmpty()) {
                "${nameWithoutExtension}_$index"
            } else {
                "${nameWithoutExtension}_$index.$extension"
            }
            val candidate = File(directory, candidateName)
            if (!candidate.exists()) return candidate
            index++
        }
    }

    fun close() {
        scope.cancel()
        serverSocket?.close()
        synchronized(activeSockets) {
            activeSockets.forEach { socket ->
                runCatching { socket.close() }
            }
            activeSockets.clear()
        }
        chunkedTransfers.values.forEach { it.outputFile.delete() }
        chunkedTransfers.clear()
    }

    // ==================== Chunked Transfer Support ====================

    /**
     * Context for tracking chunked transfer state
     */
    data class ChunkedTransferContext(
        val transferId: String,
        val fileName: String,
        val totalSize: Long,
        val totalChunks: Int,
        val mimeType: String,
        val outputFile: File,
        val receivedChunks: Int = 0,
        val receivedBytes: Long = 0,
        val md5Digest: MessageDigest? = null,
        val createdAt: Long = System.currentTimeMillis()
    )

    /**
     * Initialize a chunked transfer
     */
    suspend fun initializeChunkedTransfer(request: TransferInitRequest): TransferInitResponse {
        val outputFile = uniqueFile(File(getDownloadsPath()), request.fileName)
        outputFile.parentFile?.mkdirs()

        // Check if we can resume (same file already exists partially)
        val existingContext = chunkedTransfers[request.transferId]
        val resumeFromChunk = existingContext?.receivedChunks?.takeIf {
            existingContext.fileName == request.fileName &&
            existingContext.totalSize == request.fileSize
        }

        val context = ChunkedTransferContext(
            transferId = request.transferId,
            fileName = request.fileName,
            totalSize = request.fileSize,
            totalChunks = request.fileSize.let {
                ((it + request.chunkSize - 1) / request.chunkSize).toInt()
            },
            mimeType = request.mimeType,
            outputFile = outputFile,
            receivedChunks = resumeFromChunk ?: 0,
            receivedBytes = resumeFromChunk?.let { it * request.chunkSize.toLong() } ?: 0L,
            md5Digest = if (request.fileSize <= 100 * 1024 * 1024) {
                // Only use MD5 for files under 100MB to avoid memory issues
                MessageDigest.getInstance("MD5")
            } else null
        )

        chunkedTransfers[request.transferId] = context

        return TransferInitResponse(
            success = true,
            transferId = request.transferId,
            resumeFromChunk = resumeFromChunk,
            message = if (resumeFromChunk != null) {
                "Resuming from chunk $resumeFromChunk"
            } else {
                "Transfer initialized"
            }
        )
    }

    /**
     * Handle incoming chunk
     */
    suspend fun handleChunk(
        transferId: String,
        chunkData: ByteArray,
        chunkIndex: Int,
        totalChunks: Int
    ): ChunkResponse {
        val context = chunkedTransfers[transferId]
            ?: return ChunkResponse(
                success = false,
                chunkIndex = chunkIndex,
                bytesReceived = 0,
                error = "Transfer not found"
            )

        return try {
            // Append chunk to file
            FileOutputStream(context.outputFile, true).use { fos ->
                fos.write(chunkData)
            }

            // Update MD5 if enabled
            context.md5Digest?.update(chunkData)

            // Update context
            val updatedContext = context.copy(
                receivedChunks = context.receivedChunks + 1,
                receivedBytes = context.receivedBytes + chunkData.size
            )
            chunkedTransfers[transferId] = updatedContext

            // Emit progress
            val progress = updatedContext.receivedBytes.toFloat() / context.totalSize.toFloat()
            incomingProgressFlow.emit(
                com.arny.filetransfer.domain.repository.TransferProgress(
                    transferId = transferId,
                    fileName = context.fileName,
                    progress = progress,
                    bytesTransferred = updatedContext.receivedBytes,
                    totalBytes = context.totalSize
                )
            )

            ChunkResponse(
                success = true,
                chunkIndex = chunkIndex,
                bytesReceived = chunkData.size.toLong(),
                message = "Chunk $chunkIndex received (${updatedContext.receivedChunks}/$totalChunks)"
            )
        } catch (e: Exception) {
            ChunkResponse(
                success = false,
                chunkIndex = chunkIndex,
                bytesReceived = 0,
                error = e.message ?: "Failed to write chunk"
            )
        }
    }

    /**
     * Finalize chunked transfer and emit incoming file
     */
    suspend fun finalizeChunkedTransfer(request: TransferFinalizeRequest): TransferFinalizeResponse {
        val context = chunkedTransfers.remove(request.transferId)
            ?: return TransferFinalizeResponse(
                success = false,
                transferId = request.transferId,
                finalSize = 0,
                error = "Transfer not found"
            )

        // Verify file size
        val finalSize = context.outputFile.length()
        val sizeMatch = finalSize == request.expectedSize

        // Calculate checksum if available
        val checksum = context.md5Digest?.digest()?.let { digest ->
            digest.joinToString("") { "%02x".format(it) }
        }

        if (!sizeMatch) {
            context.outputFile.delete()
            return TransferFinalizeResponse(
                success = false,
                transferId = request.transferId,
                finalSize = finalSize,
                error = "Size mismatch: expected ${request.expectedSize}, got $finalSize"
            )
        }

        // Emit incoming file event
        incoming.emit(
            FileToTransfer(
                uri = context.outputFile.absolutePath,
                name = context.outputFile.name,
                size = finalSize,
                mimeType = context.mimeType
            )
        )

        return TransferFinalizeResponse(
            success = true,
            transferId = request.transferId,
            finalSize = finalSize,
            checksum = checksum,
            message = "Transfer completed successfully"
        )
    }

    /**
     * Cancel chunked transfer and cleanup
     */
    fun cancelChunkedTransfer(transferId: String): Boolean {
        val context = chunkedTransfers.remove(transferId)
        context?.outputFile?.delete()
        return context != null
    }
}
