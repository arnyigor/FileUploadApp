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
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

actual class TransferServer actual constructor(
    private val getDownloadsPath: () -> String
) : ServerRepository {

    private var server: NettyApplicationEngine? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var clientMonitorJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    actual override val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _connectedClients = MutableStateFlow<List<ConnectedClient>>(emptyList())
    actual override val connectedClients: StateFlow<List<ConnectedClient>> = _connectedClients.asStateFlow()

    private val _incomingFiles = MutableSharedFlow<FileToTransfer>(replay = 0)
    actual override val incomingFiles: SharedFlow<FileToTransfer> = _incomingFiles.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(replay = 0)
    actual override val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val activeTransfers = ConcurrentHashMap<String, ActiveTransfer>()

    data class ActiveTransfer(
        val id: String,
        val metadata: TransferMetadata,
        var bytesReceived: Long = 0
    )

    actual override suspend fun start(port: Int): Result<Unit> {
        return try {
            if (_isRunning.value) {
                return Result.Success(Unit)
            }

            server = embeddedServer(Netty, port = port) {
                install(ContentNegotiation) {
                    json(appJson())
                }

                install(CORS) {
                    anyHost()
                    allowMethod(HttpMethod.Options)
                    allowMethod(HttpMethod.Get)
                    allowMethod(HttpMethod.Post)
                    allowHeader(HttpHeaders.ContentType)
                    allowHeader(HttpHeaders.ContentLength)
                    allowHeader("X-Transfer-Id")
                }

                routing {
                    get(NetworkConstants.PING_ENDPOINT) {
                        call.withTrackedClient {
                            call.respond(
                                PingResponse(
                                    success = true,
                                    version = NetworkConstants.PROTOCOL_VERSION,
                                    ready = true
                                )
                            )
                        }
                    }

                    post(NetworkConstants.DISCONNECT_ENDPOINT) {
                        call.withTrackedClient {
                            markClientDisconnected(call.request.origin.remoteHost)
                            call.respond(
                                TransferResponse(
                                    success = true,
                                    message = "Disconnected"
                                )
                            )
                        }
                    }

                    post(NetworkConstants.UPLOAD_META_ENDPOINT) {
                        call.withTrackedClient {
                            try {
                                val meta = call.receive<TransferMetadata>()
                                val transferId = meta.transferId

                                activeTransfers[transferId] = ActiveTransfer(
                                    id = transferId,
                                    metadata = meta
                                )

                                call.respond(
                                    TransferResponse(
                                        success = true,
                                        transferId = transferId,
                                        message = "Готов к приёму"
                                    )
                                )
                            } catch (e: Exception) {
                                call.respond(
                                    TransferResponse(
                                        success = false,
                                        error = "Invalid metadata: ${e.message}"
                                    )
                                )
                            }
                        }
                    }

                    post(NetworkConstants.UPLOAD_DATA_ENDPOINT) {
                        call.withTrackedClient {
                            try {
                                val transferId = call.request.header("X-Transfer-Id") ?: UUID.randomUUID().toString()
                                val bytes = call.receive<ByteArray>()
                                val activeTransfer = activeTransfers[transferId]

                                if (activeTransfer != null) {
                                    val outputFile = uniqueFile(File(getDownloadsPath()), activeTransfer.metadata.fileName)
                                    outputFile.parentFile?.mkdirs()
                                    outputFile.writeBytes(bytes)

                                    _incomingFiles.emit(
                                        FileToTransfer(
                                            uri = outputFile.absolutePath,
                                            name = outputFile.name,
                                            size = outputFile.length(),
                                            mimeType = activeTransfer.metadata.mimeType
                                        )
                                    )

                                    activeTransfers.remove(transferId)
                                }

                                call.respond(
                                    TransferResponse(
                                        success = true,
                                        message = "Файл получен"
                                    )
                                )
                            } catch (e: Exception) {
                                call.respond(
                                    TransferResponse(
                                        success = false,
                                        error = "Transfer failed: ${e.message}"
                                    )
                                )
                            }
                        }
                    }

                    get(NetworkConstants.DOWNLOAD_ENDPOINT) {
                        call.withTrackedClient {
                            call.parameters["fileId"] ?: return@withTrackedClient call.respond(HttpStatusCode.BadRequest)
                            call.respondText("Download endpoint - implement as needed")
                        }
                    }
                }
            }

            server?.start()
            _isRunning.value = true
            clientMonitorJob?.cancel()
            clientMonitorJob = scope.launch {
                monitorClientTimeouts()
            }

            Result.Success(Unit)
        } catch (e: Exception) {
            clientMonitorJob?.cancel()
            clientMonitorJob = null
            _connectedClients.value = emptyList()
            _errors.emit("Failed to start server: ${e.message}")
            Result.Error("Не удалось запустить сервер: ${e.message}", e)
        }
    }

    actual override suspend fun stop() {
        try {
            server?.stop(0, 0, TimeUnit.SECONDS)
            server = null
            _isRunning.value = false
            clientMonitorJob?.cancel()
            clientMonitorJob = null
            _connectedClients.value = emptyList()
            activeTransfers.clear()
        } catch (e: Exception) {
            _errors.emit("Error stopping server: ${e.message}")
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

    private suspend fun ApplicationCall.withTrackedClient(block: suspend () -> Unit) {
        val host = request.origin.remoteHost
        val port = request.origin.remotePort.takeIf { it > 0 }
        registerClient(host, port)
        try {
            block()
        } finally {
            unregisterClient(host)
        }
    }

    private fun registerClient(host: String, port: Int?) {
        val now = System.currentTimeMillis()
        _connectedClients.update { current ->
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
        _connectedClients.update { current ->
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
        _connectedClients.update { current ->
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
        while (_isRunning.value) {
            delay(NetworkConstants.HEARTBEAT_INTERVAL_MS)
            val now = System.currentTimeMillis()
            _connectedClients.update { current ->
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
        server?.stop(0, 0, TimeUnit.SECONDS)
    }
}
