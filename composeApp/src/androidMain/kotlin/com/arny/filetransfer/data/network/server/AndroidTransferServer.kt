package com.arny.filetransfer.data.network.server

import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.ClientConnectionStatus
import com.arny.filetransfer.core.model.ConnectedClient
import com.arny.filetransfer.core.model.FileInfo
import com.arny.filetransfer.core.model.Result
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
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

actual class TransferServer actual constructor(
    private val getDownloadsPath: () -> String
) : ServerRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = MutableStateFlow(false)
    private val clients = MutableStateFlow<List<ConnectedClient>>(emptyList())
    private val incoming = MutableSharedFlow<FileToTransfer>()
    private val serverErrors = MutableSharedFlow<String>()
    private val activeTransfers = ConcurrentHashMap<String, TransferMetadata>()
    private val clientJobs = mutableSetOf<Job>()
    private var clientMonitorJob: Job? = null
    private var serverSocket: ServerSocket? = null

    actual override val isRunning: StateFlow<Boolean> = running.asStateFlow()
    actual override val connectedClients: StateFlow<List<ConnectedClient>> = clients.asStateFlow()
    actual override val incomingFiles: SharedFlow<FileToTransfer> = incoming.asSharedFlow()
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
    }

    private suspend fun handleClient(socket: Socket) {
        val clientId = socket.inetAddress?.hostAddress ?: socket.remoteSocketAddress.toString()
        registerClient(clientId, socket.port)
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

            when {
                method == "GET" && path == NetworkConstants.PING_ENDPOINT -> {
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
                unregisterClient(clientId)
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
    }
}
