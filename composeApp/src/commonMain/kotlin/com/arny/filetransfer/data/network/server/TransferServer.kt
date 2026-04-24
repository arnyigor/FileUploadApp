package com.arny.filetransfer.data.network.server

import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.ServerRepository
import com.arny.filetransfer.domain.repository.TransferProgress
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

expect class TransferServer(getDownloadsPath: () -> String) : ServerRepository {
    override val isRunning: StateFlow<Boolean>
    override val connectedClients: StateFlow<List<ConnectedClient>>
    override val incomingFiles: SharedFlow<FileToTransfer>
    override val incomingProgress: SharedFlow<TransferProgress>
    override val errors: SharedFlow<String>
    
    override suspend fun start(port: Int): Result<Unit>
    override suspend fun stop()
    
    override suspend fun acceptFile(file: FileToTransfer): Result<FileInfo>
    override suspend fun rejectFile(fileId: String)
}
