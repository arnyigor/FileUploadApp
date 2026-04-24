package com.arny.filetransfer.data.network.client

import com.arny.filetransfer.core.model.ChunkedTransferStatus
import com.arny.filetransfer.core.model.FileInfo
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.TransferRepository
import com.arny.filetransfer.transfer.ChunkedTransferManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class AndroidTransferRepository(
    private val delegate: TransferRepository,
    private val chunkedTransferManager: ChunkedTransferManager
) : TransferRepository {

    override suspend fun ping(address: NetworkAddress): Result<Boolean> {
        return delegate.ping(address)
    }

    override suspend fun disconnect(address: NetworkAddress): Result<Unit> {
        return delegate.disconnect(address)
    }

    override suspend fun checkServerReady(address: NetworkAddress): Result<Boolean> {
        return delegate.checkServerReady(address)
    }

    override suspend fun sendFile(address: NetworkAddress, file: FileToTransfer): Flow<Result<FileInfo>> = flow {
        chunkedTransferManager.startUpload(address, file).collect { progress ->
            when (progress.status) {
                ChunkedTransferStatus.COMPLETED -> {
                    emit(
                        Result.Success(
                            FileInfo(
                                name = file.name,
                                size = file.size,
                                mimeType = file.mimeType
                            )
                        )
                    )
                }
                ChunkedTransferStatus.FAILED -> {
                    emit(Result.Error(progress.error ?: "Ошибка передачи файла"))
                }
                ChunkedTransferStatus.CANCELLED -> {
                    throw CancellationException(progress.error ?: "Transfer cancelled")
                }
                else -> emit(Result.Loading)
            }
        }
    }

    override suspend fun requestFile(address: NetworkAddress, fileId: String): Flow<Result<FileToTransfer>> {
        return delegate.requestFile(address, fileId)
    }

    override suspend fun cancelTransfer(transferId: String) {
        chunkedTransferManager.cancelTransfer(transferId)
        delegate.cancelTransfer(transferId)
    }
}
