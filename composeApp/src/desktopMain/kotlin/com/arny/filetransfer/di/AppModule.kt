package com.arny.filetransfer.di

import com.arny.filetransfer.data.network.client.TransferClient
import com.arny.filetransfer.data.network.server.TransferServer
import com.arny.filetransfer.data.repository.DesktopSettingsRepository
import com.arny.filetransfer.data.repository.HistoryRepositoryImpl
import com.arny.filetransfer.domain.repository.HistoryRepository
import com.arny.filetransfer.domain.repository.ServerRepository
import com.arny.filetransfer.domain.repository.SettingsRepository
import com.arny.filetransfer.domain.repository.TransferRepository
import com.arny.filetransfer.domain.usecase.CheckConnectionUseCase
import com.arny.filetransfer.domain.usecase.DisconnectFromServerUseCase
import com.arny.filetransfer.domain.usecase.GetSettingsUseCase
import com.arny.filetransfer.domain.usecase.SaveAddressUseCase
import com.arny.filetransfer.domain.usecase.SaveRoleUseCase
import com.arny.filetransfer.domain.usecase.SaveSettingsUseCase
import com.arny.filetransfer.domain.usecase.SendFileUseCase
import com.arny.filetransfer.domain.usecase.StartServerUseCase
import com.arny.filetransfer.domain.usecase.StopServerUseCase
import com.arny.filetransfer.platform.DesktopFileContentReader
import com.arny.filetransfer.platform.DesktopHistoryFileDeleter
import com.arny.filetransfer.platform.DesktopHistoryFileChecker
import com.arny.filetransfer.platform.DesktopFileManager
import com.arny.filetransfer.platform.DesktopNetworkInfo
import com.arny.filetransfer.platform.FileContentReader
import com.arny.filetransfer.platform.HistoryFileDeleter
import com.arny.filetransfer.platform.HistoryFileChecker
import com.arny.filetransfer.platform.NetworkInfoProvider
import com.arny.filetransfer.presentation.viewmodel.MainViewModel
import kotlinx.serialization.json.Json
import org.koin.dsl.module
import java.io.File

val desktopModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            prettyPrint = false
            encodeDefaults = true
        }
    }

    single { DesktopFileManager() }
    single<FileContentReader> { DesktopFileContentReader() }
    single<NetworkInfoProvider> { DesktopNetworkInfo }
    single<HistoryFileChecker> { DesktopHistoryFileChecker(get()) }
    single<HistoryFileDeleter> { DesktopHistoryFileDeleter(get()) }

    single<SettingsRepository> {
        DesktopSettingsRepository(
            settingsDir = File(System.getProperty("user.home"), ".filetransfer"),
            json = get()
        )
    }
    single<HistoryRepository> {
        HistoryRepositoryImpl(
            historyFile = File(System.getProperty("user.home"), ".filetransfer/history.json"),
            json = get()
        )
    }
    single<TransferRepository> { TransferClient(get()) }
    single<ServerRepository> { TransferServer { get<DesktopFileManager>().getDownloadsPath() } }

    factory { CheckConnectionUseCase(get()) }
    factory { DisconnectFromServerUseCase(get()) }
    factory { SendFileUseCase(get()) }
    factory { StartServerUseCase(get()) }
    factory { StopServerUseCase(get()) }
    factory { GetSettingsUseCase(get()) }
    factory { SaveSettingsUseCase(get()) }
    factory { SaveAddressUseCase(get()) }
    factory { SaveRoleUseCase(get()) }

    factory { MainViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
