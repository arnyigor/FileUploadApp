package com.arny.filetransfer.data.network.client

import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.data.network.protocol.PingResponse
import com.arny.filetransfer.data.network.protocol.TransferMetadata
import com.arny.filetransfer.data.network.protocol.TransferResponse
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.TransferRepository
import com.arny.filetransfer.core.util.createTransferId
import com.arny.filetransfer.network.HttpClientFactory
import com.arny.filetransfer.platform.FileContentReader
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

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
            // Отправляем метаданные
            val meta = TransferMetadata(
                transferId = transferId,
                fileName = file.name,
                fileSize = file.size,
                mimeType = file.mimeType
            )
            
            val metaResponse: TransferResponse = getClient().post(buildUrl(address, NetworkConstants.UPLOAD_META_ENDPOINT)) {
                contentType(ContentType.Application.Json)
                setBody(meta)
            }.body()
            
            if (!metaResponse.success) {
                emit(Result.Error(metaResponse.error ?: "Сервер отклонил файл"))
                return@flow
            }
            
            // Читаем файл байтами через RandomAccessFile для больших файлов
            val bytes = fileContentReader.readBytes(file.uri)
            
            // Отправляем данные файла
            val response: TransferResponse = getClient().post(buildUrl(address, NetworkConstants.UPLOAD_DATA_ENDPOINT)) {
                contentType(ContentType.Application.OctetStream)
                header("X-Transfer-Id", transferId)
                setBody(bytes)
            }.body()
            
            if (response.success) {
                emit(Result.Success(FileInfo(
                    name = file.name,
                    size = file.size,
                    mimeType = file.mimeType,
                    checksum = response.checksum
                )))
            } else {
                emit(Result.Error(response.error ?: "Ошибка при отправке файла"))
            }
        } catch (e: Exception) {
            emit(Result.Error(TransferError.Unknown(e.message ?: "Неизвестная ошибка", e).message, e))
        }
    }
    
    override suspend fun requestFile(address: NetworkAddress, fileId: String): Flow<Result<FileToTransfer>> = flow {
        emit(Result.Loading)
        
        try {
            val response: TransferMetadata = getClient().get(
                buildUrl(address, "${NetworkConstants.DOWNLOAD_META_ENDPOINT}/$fileId")
            ).body()
            
            emit(Result.Success(FileToTransfer(
                uri = "",
                name = response.fileName,
                size = response.fileSize,
                mimeType = response.mimeType
            )))
        } catch (e: Exception) {
            emit(Result.Error(TransferError.ConnectionFailed(address.host, address.port).message, e))
        }
    }
    
    override suspend fun cancelTransfer(transferId: String) {
        // Для клиента отмена реализуется через закрытие соединения
        // Это обрабатывается на уровне выше через cancellation
    }
    
    fun close() {
        httpClient?.close()
        httpClient = null
    }
}
