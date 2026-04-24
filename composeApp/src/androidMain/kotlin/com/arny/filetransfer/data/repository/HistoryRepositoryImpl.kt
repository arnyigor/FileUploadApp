package com.arny.filetransfer.data.repository

import com.arny.filetransfer.core.model.TransferHistoryItem
import com.arny.filetransfer.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class HistoryRepositoryImpl(
    private val historyFile: File,
    private val json: Json
) : HistoryRepository {

    private val historyFlow = MutableStateFlow<List<TransferHistoryItem>>(emptyList())

    init {
        loadHistory()
    }

    private fun loadHistory() {
        historyFlow.value = runCatching {
            if (historyFile.exists()) {
                json.decodeFromString<List<TransferHistoryItem>>(historyFile.readText())
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(history: List<TransferHistoryItem>) {
        runCatching {
            historyFile.parentFile?.mkdirs()
            historyFile.writeText(json.encodeToString(history))
            historyFlow.value = history
        }
    }

    override fun getHistory(): Flow<List<TransferHistoryItem>> = historyFlow.asStateFlow()

    override suspend fun addEntry(entry: TransferHistoryItem) {
        saveHistory((listOf(entry) + historyFlow.value).take(100))
    }

    override suspend fun removeEntry(id: String) {
        saveHistory(historyFlow.value.filterNot { it.id == id })
    }

    override suspend fun clearHistory() {
        saveHistory(emptyList())
    }
}
