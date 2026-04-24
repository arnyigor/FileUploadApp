package com.arny.filetransfer.di

import android.content.Context
import com.arny.filetransfer.data.network.client.AndroidTransferRepository
import com.arny.filetransfer.data.network.client.TransferClient
import com.arny.filetransfer.data.network.server.TransferServer
import com.arny.filetransfer.data.repository.AndroidSettingsRepository
import com.arny.filetransfer.data.repository.HistoryRepositoryImpl
import com.arny.filetransfer.domain.repository.HistoryRepository
import com.arny.filetransfer.domain.repository.ServerRepository
import com.arny.filetransfer.domain.repository.SettingsRepository
import com.arny.filetransfer.domain.repository.TransferRepository
import com.arny.filetransfer.domain.usecase.*
import com.arny.filetransfer.platform.AndroidFileManager
import com.arny.filetransfer.platform.AndroidHistoryFileDeleter
import com.arny.filetransfer.platform.AndroidHistoryFileChecker
import com.arny.filetransfer.platform.AndroidFileContentReader
import com.arny.filetransfer.platform.AndroidNetworkInfo
import com.arny.filetransfer.platform.FileContentReader
import com.arny.filetransfer.platform.HistoryFileDeleter
import com.arny.filetransfer.platform.HistoryFileChecker
import com.arny.filetransfer.platform.NetworkInfoProvider
import com.arny.filetransfer.presentation.viewmodel.MainViewModel
import com.arny.filetransfer.transfer.ChunkedTransferManager
import com.arny.filetransfer.transfer.TransferStateRepository
import com.arny.filetransfer.transfer.TransferStateRepositoryImpl
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
import java.io.File

val appModule = module {
    // JSON
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            prettyPrint = false
            encodeDefaults = true
        }
    }
    
    // Platform-specific
    single { AndroidFileManager(androidContext()) }
    single<FileContentReader> { AndroidFileContentReader(androidContext()) }
    single<NetworkInfoProvider> { AndroidNetworkInfo(androidContext()) }
    single<HistoryFileChecker> { AndroidHistoryFileChecker(androidContext()) }
    single<HistoryFileDeleter> { AndroidHistoryFileDeleter(androidContext()) }
    
    // Repositories
    single<SettingsRepository> { AndroidSettingsRepository(androidContext()) }
    single<HistoryRepository> { 
        HistoryRepositoryImpl(
            historyFile = File(androidContext().filesDir, "history.json"),
            json = get()
        )
    }
    single { TransferClient(get()) }
    single<TransferRepository> { AndroidTransferRepository(get<TransferClient>(), get()) }
    single<ServerRepository> { TransferServer { get<AndroidFileManager>().getDownloadsPath() } }
    
    // Chunked Transfer (Android-specific for Foreground Service)
    single<TransferStateRepository> { TransferStateRepositoryImpl(androidContext()) }
    single { ChunkedTransferManager(androidContext(), get(), get()) }
    
    // Use Cases
    factory { CheckConnectionUseCase(get()) }
    factory { DisconnectFromServerUseCase(get()) }
    factory { SendFileUseCase(get()) }
    factory { StartServerUseCase(get()) }
    factory { StopServerUseCase(get()) }
    factory { GetSettingsUseCase(get()) }
    factory { SaveSettingsUseCase(get()) }
    factory { SaveAddressUseCase(get()) }
    factory { SaveRoleUseCase(get()) }
    
    // ViewModel
    viewModel { MainViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
