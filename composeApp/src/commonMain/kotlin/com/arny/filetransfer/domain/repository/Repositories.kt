package com.arny.filetransfer.domain.repository

import com.arny.filetransfer.core.model.AppSettings
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.TransferHistoryItem
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun getSettings(): Flow<AppSettings>
    suspend fun updateSettings(settings: AppSettings)
    suspend fun saveLastAddress(address: NetworkAddress)
    suspend fun saveLastRole(role: com.arny.filetransfer.core.model.UserRole)
}

interface HistoryRepository {
    fun getHistory(): Flow<List<TransferHistoryItem>>
    suspend fun addEntry(entry: TransferHistoryItem)
    suspend fun removeEntry(id: String)
    suspend fun clearHistory()
}
