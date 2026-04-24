package com.arny.filetransfer.domain.usecase

import com.arny.filetransfer.core.model.AppSettings
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.UserRole
import com.arny.filetransfer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class GetSettingsUseCase(
    private val settingsRepository: SettingsRepository
) {
    operator fun invoke(): Flow<AppSettings> = settingsRepository.getSettings()
}

class SaveSettingsUseCase(
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(settings: AppSettings) = settingsRepository.updateSettings(settings)
}

class SaveAddressUseCase(
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(address: NetworkAddress) = settingsRepository.saveLastAddress(address)
}

class SaveRoleUseCase(
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(role: UserRole) = settingsRepository.saveLastRole(role)
}
