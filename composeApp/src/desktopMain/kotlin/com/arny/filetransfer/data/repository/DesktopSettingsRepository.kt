package com.arny.filetransfer.data.repository

import com.arny.filetransfer.core.model.AppSettings
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.UserRole
import com.arny.filetransfer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DesktopSettingsRepository(
    private val settingsDir: File,
    private val json: Json
) : SettingsRepository {

    private val settingsFile: File
        get() = File(settingsDir, "settings.json")

    private val settingsFlow = MutableStateFlow(AppSettings.DEFAULT)

    init {
        loadSettings()
    }

    private fun loadSettings() {
        settingsFlow.value = runCatching {
            if (settingsFile.exists()) {
                json.decodeFromString<AppSettings>(settingsFile.readText())
            } else {
                AppSettings.DEFAULT
            }
        }.getOrDefault(AppSettings.DEFAULT)
    }

    private fun saveSettings(settings: AppSettings) {
        runCatching {
            settingsFile.parentFile?.mkdirs()
            settingsFile.writeText(json.encodeToString(settings))
            settingsFlow.value = settings
        }
    }

    override fun getSettings(): Flow<AppSettings> = settingsFlow.asStateFlow()

    override suspend fun updateSettings(settings: AppSettings) {
        saveSettings(settings)
    }

    override suspend fun saveLastAddress(address: NetworkAddress) {
        settingsFlow.update { it.copy(savedAddress = address) }
        saveSettings(settingsFlow.value)
    }

    override suspend fun saveLastRole(role: UserRole) {
        settingsFlow.update { it.copy(lastRole = role) }
        saveSettings(settingsFlow.value)
    }
}
