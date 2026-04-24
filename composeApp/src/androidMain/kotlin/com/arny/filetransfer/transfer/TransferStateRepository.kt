package com.arny.filetransfer.transfer

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.arny.filetransfer.core.model.ChunkedTransferState
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// Extension для создания DataStore
private val Context.transferDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "transfer_state"
)

/**
 * Repository для persistence состояния chunked transfers.
 * Позволяет восстанавливать прерванные transfers после restart приложения/device.
 */
interface TransferStateRepository {
    /**
     * Получить все pending/active transfers
     */
    fun getPendingTransfers(): Flow<List<ChunkedTransferState>>
    
    /**
     * Сохранить состояние transfer
     */
    suspend fun saveTransferState(state: ChunkedTransferState)
    
    /**
     * Обновить состояние transfer по id
     */
    suspend fun updateTransferState(transferId: String, update: (ChunkedTransferState) -> ChunkedTransferState)
    
    /**
     * Удалить transfer из storage
     */
    suspend fun removeTransfer(transferId: String)
    
    /**
     * Очистить все completed/failed transfers
     */
    suspend fun cleanupCompletedTransfers()
    
    /**
     * Получить конкретный transfer по id
     */
    suspend fun getTransfer(transferId: String): ChunkedTransferState?
}

class TransferStateRepositoryImpl(
    private val context: Context
) : TransferStateRepository {

    private object Keys {
        val TRANSFERS = stringPreferencesKey("transfers_json")
    }

    override fun getPendingTransfers(): Flow<List<ChunkedTransferState>> {
        return context.transferDataStore.data.map { preferences ->
            val json = preferences[Keys.TRANSFERS] ?: return@map emptyList()
            runCatching {
                decodeTransfersFromJson(json)
            }.getOrDefault(emptyList())
        }
    }

    override suspend fun saveTransferState(state: ChunkedTransferState) {
        context.transferDataStore.edit { preferences ->
            val currentJson = preferences[Keys.TRANSFERS] ?: "[]"
            val currentList = runCatching {
                decodeTransfersFromJson(currentJson)
            }.getOrDefault(emptyList())
            
            val updatedList = currentList.filterNot { it.transferId == state.transferId } + state
            preferences[Keys.TRANSFERS] = encodeTransfersToJson(updatedList)
        }
    }

    override suspend fun updateTransferState(transferId: String, update: (ChunkedTransferState) -> ChunkedTransferState) {
        context.transferDataStore.edit { preferences ->
            val currentJson = preferences[Keys.TRANSFERS] ?: "[]"
            val currentList = runCatching {
                decodeTransfersFromJson(currentJson)
            }.getOrDefault(emptyList())
            
            val updatedList = currentList.map { state ->
                if (state.transferId == transferId) {
                    update(state).copy(lastUpdateAt = System.currentTimeMillis())
                } else state
            }
            preferences[Keys.TRANSFERS] = encodeTransfersToJson(updatedList)
        }
    }

    override suspend fun removeTransfer(transferId: String) {
        context.transferDataStore.edit { preferences ->
            val currentJson = preferences[Keys.TRANSFERS] ?: "[]"
            val currentList = runCatching {
                decodeTransfersFromJson(currentJson)
            }.getOrDefault(emptyList())
            
            val updatedList = currentList.filterNot { it.transferId == transferId }
            preferences[Keys.TRANSFERS] = encodeTransfersToJson(updatedList)
        }
    }

    override suspend fun cleanupCompletedTransfers() {
        context.transferDataStore.edit { preferences ->
            val currentJson = preferences[Keys.TRANSFERS] ?: "[]"
            val currentList = runCatching {
                decodeTransfersFromJson(currentJson)
            }.getOrDefault(emptyList())
            
            // Keep only non-terminal states (except CANCELLED which should be cleaned)
            val updatedList = currentList.filter { state ->
                state.status !in listOf(
                    ChunkedTransferStatus.COMPLETED,
                    ChunkedTransferStatus.FAILED,
                    ChunkedTransferStatus.CANCELLED
                )
            }
            preferences[Keys.TRANSFERS] = encodeTransfersToJson(updatedList)
        }
    }

    override suspend fun getTransfer(transferId: String): ChunkedTransferState? {
        val currentJson = context.transferDataStore.data.first()[Keys.TRANSFERS] ?: return null
        return runCatching {
            decodeTransfersFromJson(currentJson).find { it.transferId == transferId }
        }.getOrNull()
    }

    // Simple JSON serialization without kotlinx.serialization to avoid complexity
    // Using manual JSON building for DataStore storage
    
    private fun encodeTransfersToJson(transfers: List<ChunkedTransferState>): String {
        val sb = StringBuilder()
        sb.append("[")
        transfers.forEachIndexed { index, transfer ->
            if (index > 0) sb.append(",")
            sb.append(encodeTransferToJson(transfer))
        }
        sb.append("]")
        return sb.toString()
    }
    
    private fun encodeTransferToJson(transfer: ChunkedTransferState): String {
        return buildString {
            append("{")
            append("\"transferId\":\"${escapeJson(transfer.transferId)}\",")
            append("\"fileName\":\"${escapeJson(transfer.fileName)}\",")
            append("\"fileUri\":\"${escapeJson(transfer.fileUri)}\",")
            append("\"mimeType\":\"${escapeJson(transfer.mimeType)}\",")
            append("\"totalSize\":${transfer.totalSize},")
            append("\"transferredBytes\":${transfer.transferredBytes},")
            append("\"chunkSize\":${transfer.chunkSize},")
            append("\"currentChunkIndex\":${transfer.currentChunkIndex},")
            append("\"status\":\"${transfer.status.name}\",")
            append("\"direction\":\"${transfer.direction.name}\",")
            append("\"serverAddress\":\"${escapeJson(transfer.serverAddress)}\",")
            append("\"serverPort\":${transfer.serverPort},")
            append("\"errorMessage\":${transfer.errorMessage?.let { "\"${escapeJson(it)}\"" } ?: "null"},")
            append("\"checksum\":${transfer.checksum?.let { "\"${escapeJson(it)}\"" } ?: "null"},")
            append("\"createdAt\":${transfer.createdAt},")
            append("\"lastUpdateAt\":${transfer.lastUpdateAt}")
            append("}")
        }
    }
    
    private fun decodeTransfersFromJson(json: String): List<ChunkedTransferState> {
        if (json.isBlank() || json == "[]") return emptyList()
        
        val result = mutableListOf<ChunkedTransferState>()
        // Simple manual parsing - find each object
        var depth = 0
        var startIndex = -1
        
        for (i in json.indices) {
            when (json[i]) {
                '{' -> {
                    if (depth == 0) startIndex = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && startIndex >= 0) {
                        val objStr = json.substring(startIndex, i + 1)
                        parseTransferFromJson(objStr)?.let { result.add(it) }
                        startIndex = -1
                    }
                }
            }
        }
        return result
    }
    
    private fun parseTransferFromJson(json: String): ChunkedTransferState? {
        return try {
            ChunkedTransferState(
                transferId = getStringValue(json, "transferId") ?: return null,
                fileName = getStringValue(json, "fileName") ?: "",
                fileUri = getStringValue(json, "fileUri") ?: "",
                mimeType = getStringValue(json, "mimeType") ?: "application/octet-stream",
                totalSize = getLongValue(json, "totalSize") ?: 0L,
                transferredBytes = getLongValue(json, "transferredBytes") ?: 0L,
                chunkSize = getIntValue(json, "chunkSize") ?: ChunkedTransferState.DEFAULT_CHUNK_SIZE,
                currentChunkIndex = getIntValue(json, "currentChunkIndex") ?: 0,
                status = getStringValue(json, "status")?.let {
                    runCatching { ChunkedTransferStatus.valueOf(it) }.getOrNull()
                } ?: ChunkedTransferStatus.PENDING,
                direction = getStringValue(json, "direction")?.let {
                    runCatching { com.arny.filetransfer.core.model.TransferDirection.valueOf(it) }.getOrNull()
                } ?: com.arny.filetransfer.core.model.TransferDirection.OUTGOING,
                serverAddress = getStringValue(json, "serverAddress") ?: "",
                serverPort = getIntValue(json, "serverPort") ?: 0,
                errorMessage = getStringValue(json, "errorMessage"),
                checksum = getStringValue(json, "checksum"),
                createdAt = getLongValue(json, "createdAt") ?: System.currentTimeMillis(),
                lastUpdateAt = getLongValue(json, "lastUpdateAt") ?: System.currentTimeMillis()
            )
        } catch (e: Exception) {
            null
        }
    }
    
    private fun getStringValue(json: String, key: String): String? {
        val pattern = "\"$key\":\""
        val startIdx = json.indexOf(pattern)
        if (startIdx < 0) return null
        
        val valueStart = startIdx + pattern.length
        var valueEnd = valueStart
        while (valueEnd < json.length) {
            if (json[valueEnd] == '"' && json[valueEnd - 1] != '\\') break
            valueEnd++
        }
        return json.substring(valueStart, valueEnd).replace("\\\"", "\"")
    }
    
    private fun getLongValue(json: String, key: String): Long? {
        val pattern = "\"$key\":"
        val startIdx = json.indexOf(pattern)
        if (startIdx < 0) return null
        
        val valueStart = startIdx + pattern.length
        var valueEnd = valueStart
        while (valueEnd < json.length && (json[valueEnd].isDigit() || json[valueEnd] == '-')) {
            valueEnd++
        }
        return json.substring(valueStart, valueEnd).toLongOrNull()
    }
    
    private fun getIntValue(json: String, key: String): Int? {
        return getLongValue(json, key)?.toInt()
    }
    
    private fun escapeJson(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }
}
