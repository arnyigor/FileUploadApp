package com.arny.filetransfer.domain.repository

import com.arny.filetransfer.core.model.FileInfo
import com.arny.filetransfer.core.model.ConnectedClient
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.domain.model.FileToTransfer
import kotlinx.coroutines.flow.Flow

interface TransferRepository {
    suspend fun ping(address: NetworkAddress): Result<Boolean>
    suspend fun disconnect(address: NetworkAddress): Result<Unit>
    suspend fun checkServerReady(address: NetworkAddress): Result<Boolean>
    suspend fun sendFile(address: NetworkAddress, file: FileToTransfer): Flow<Result<FileInfo>>
    suspend fun requestFile(address: NetworkAddress, fileId: String): Flow<Result<FileToTransfer>>
    suspend fun cancelTransfer(transferId: String)
}

interface ServerRepository {
    val isRunning: Flow<Boolean>
    val connectedClients: Flow<List<ConnectedClient>>
    val incomingFiles: Flow<FileToTransfer>
    val incomingProgress: Flow<TransferProgress>
    val errors: Flow<String>
    
    suspend fun start(port: Int): Result<Unit>
    suspend fun stop()
    suspend fun acceptFile(file: FileToTransfer): Result<FileInfo>
    suspend fun rejectFile(fileId: String)
}

data class TransferProgress(
    val transferId: String,
    val fileName: String,
    val progress: Float,
    val bytesTransferred: Long,
    val totalBytes: Long
)
