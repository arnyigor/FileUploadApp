package com.arny.filetransfer.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.domain.repository.HistoryRepository
import com.arny.filetransfer.domain.repository.ServerRepository
import com.arny.filetransfer.domain.usecase.*
import com.arny.filetransfer.core.util.createTransferId
import com.arny.filetransfer.platform.HistoryFileDeleter
import com.arny.filetransfer.platform.HistoryFileChecker
import com.arny.filetransfer.platform.NetworkInfoProvider
import com.arny.filetransfer.presentation.mvi.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class MainViewModel(
    private val checkConnectionUseCase: CheckConnectionUseCase,
    private val disconnectFromServerUseCase: DisconnectFromServerUseCase,
    private val sendFileUseCase: SendFileUseCase,
    private val startServerUseCase: StartServerUseCase,
    private val stopServerUseCase: StopServerUseCase,
    private val getSettingsUseCase: GetSettingsUseCase,
    private val saveSettingsUseCase: SaveSettingsUseCase,
    private val saveAddressUseCase: SaveAddressUseCase,
    private val saveRoleUseCase: SaveRoleUseCase,
    private val networkInfoProvider: NetworkInfoProvider,
    private val historyFileChecker: HistoryFileChecker,
    private val historyFileDeleter: HistoryFileDeleter,
) : ViewModel(), KoinComponent {

    private val historyRepository: HistoryRepository by inject()
    private val serverRepository: ServerRepository by inject()

    private val _state = MutableStateFlow(MainState())
    val state: StateFlow<MainState> = _state.asStateFlow()

    private val _effect = MutableSharedFlow<MainEffect>()
    val effect: SharedFlow<MainEffect> = _effect.asSharedFlow()

    private val activeJobs = mutableMapOf<String, Job>()
    private var heartbeatJob: Job? = null

    init {
        loadSettings()
        refreshLocalIpAddress()
        observeHistory()
        observeServer()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            getSettingsUseCase().collect { settings ->
                _state.update { state ->
                    state.copy(
                        role = settings.lastRole,
                        savedAddress = settings.savedAddress,
                        serverPort = settings.lastPort,
                        addressInput = settings.savedAddress?.fullAddress ?: ""
                    )
                }
            }
        }
    }

    private fun observeHistory() {
        viewModelScope.launch {
            historyRepository.getHistory().collect { history ->
                _state.update { it.copy(history = history) }
                refreshHistoryFiles()
            }
        }
    }

    private fun observeServer() {
        viewModelScope.launch {
            serverRepository.isRunning.collect { isRunning ->
                _state.update { it.copy(isServerRunning = isRunning) }
            }
        }

        viewModelScope.launch {
            serverRepository.connectedClients.collect { clients ->
                _state.update { it.copy(connectedClients = clients) }
            }
        }

        viewModelScope.launch {
            serverRepository.incomingFiles.collect { file ->
                handleIncomingFile(file)
            }
        }

        viewModelScope.launch {
            serverRepository.incomingProgress.collect { progress ->
                handleIncomingProgress(progress)
            }
        }

        viewModelScope.launch {
            serverRepository.errors.collect { error ->
                _state.update { it.copy(error = error) }
            }
        }
    }

    fun processIntent(intent: MainIntent) {
        when (intent) {
            is MainIntent.SetRole -> setRole(intent.role)
            is MainIntent.SetAddressInput -> setAddressInput(intent.address)
            is MainIntent.SaveAddress -> saveAddress()
            is MainIntent.SetServerPort -> setServerPort(intent.port)
            is MainIntent.StartServer -> startServer()
            is MainIntent.StopServer -> stopServer()
            is MainIntent.Connect -> connect()
            is MainIntent.Disconnect -> disconnect()
            is MainIntent.CheckConnection -> checkConnection()
            is MainIntent.AddFiles -> addFiles(intent.files)
            is MainIntent.RemoveFile -> removeFile(intent.file)
            is MainIntent.ClearFiles -> clearFiles()
            is MainIntent.SendFiles -> sendFiles()
            is MainIntent.CancelTransfer -> cancelTransfer(intent.transferId)
            is MainIntent.UpdateTransferProgress -> updateTransferProgress(intent.transfer)
            is MainIntent.TransferCompleted -> transferCompleted(intent.transfer)
            is MainIntent.TransferFailed -> transferFailed(intent.transferId, intent.error)
            is MainIntent.RefreshHistoryFiles -> refreshHistoryFiles()
            is MainIntent.DeleteHistoryItem -> deleteHistoryItem(intent.item, intent.deleteFile)
            is MainIntent.ClearHistory -> clearHistory()
            is MainIntent.DismissError -> dismissError()
        }
    }

    private fun setRole(role: UserRole) {
        viewModelScope.launch {
            saveRoleUseCase(role)
            if (role == UserRole.SERVER) {
                refreshLocalIpAddress()
            }
            _state.update { it.copy(role = role) }
        }
    }

    private fun setAddressInput(address: String) {
        _state.update { it.copy(addressInput = address) }
    }

    private fun saveAddress() {
        val address = _state.value.addressInput
        val parsed = NetworkAddress.parse(address)
        if (parsed != null) {
            viewModelScope.launch {
                saveAddressUseCase(parsed)
                _state.update { it.copy(savedAddress = parsed) }
                _effect.emit(MainEffect.ShowToast("Адрес сохранён"))
            }
        } else {
            _state.update { it.copy(error = "Неверный формат адреса") }
        }
    }

    private fun setServerPort(port: Int) {
        _state.update { it.copy(serverPort = port) }
    }

    private fun startServer() {
        viewModelScope.launch {
            refreshLocalIpAddress()
            _state.update { it.copy(isLoading = true, error = null) }
            val result = startServerUseCase(_state.value.serverPort)
            _state.update { it.copy(isLoading = false) }

            result.onError { message, _ ->
                _state.update { it.copy(error = message) }
            }
        }
    }

    private fun stopServer() {
        viewModelScope.launch {
            // Отменить все входящие передачи
            _state.value.activeTransfers
                .filter { it.direction == TransferDirection.INCOMING && it.isActive }
                .forEach { transfer ->
                    updateTransfer(transfer.id) {
                        it.copy(
                            status = TransferStatus.CANCELLED,
                            endTime = System.currentTimeMillis()
                        )
                    }
                }

            stopServerUseCase()
        }
    }

    private fun connect() {
        val address = NetworkAddress.parse(_state.value.addressInput)
        if (address == null) {
            _state.update { it.copy(error = "Неверный адрес") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(connectionStatus = ConnectionStatus.CONNECTING, isLoading = true, error = null) }

            val result = checkConnectionUseCase(address)

            _state.update { it.copy(isLoading = false) }

            result.onSuccess { success ->
                if (success) {
                    _state.update { it.copy(connectionStatus = ConnectionStatus.CONNECTED) }
                    startHeartbeat(address)
                    _effect.emit(MainEffect.ShowToast("Подключено"))
                } else {
                    _state.update { it.copy(connectionStatus = ConnectionStatus.ERROR, error = "Сервер не отвечает") }
                }
            }.onError { message, _ ->
                _state.update { it.copy(connectionStatus = ConnectionStatus.ERROR, error = message) }
            }
        }
    }

    private fun disconnect() {
        val address = NetworkAddress.parse(_state.value.addressInput)
        heartbeatJob?.cancel()
        heartbeatJob = null
        _state.update { it.copy(connectionStatus = ConnectionStatus.DISCONNECTED) }
        cancelAllTransfers()

        if (address != null) {
            viewModelScope.launch {
                disconnectFromServerUseCase(address)
            }
        }
    }

    private fun checkConnection() {
        connect()
    }

    private fun startHeartbeat(address: NetworkAddress) {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(NetworkConstants.HEARTBEAT_INTERVAL_MS)
                if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) {
                    break
                }

                val result = checkConnectionUseCase(address)
                val isServerAlive = result.getOrNull() == true
                if (!isServerAlive) {
                    // Обновляем state только при потере соединения
                    _state.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.ERROR,
                            error = "Соединение с сервером потеряно"
                        )
                    }
                    cancelAllTransfers()
                    break
                }
                // Если сервер жив — НЕ обновляем state, чтобы избежать дёргания UI
            }
        }
    }

    private fun addFiles(files: List<FileToTransfer>) {
        _state.update { state ->
            val currentFiles = state.selectedFiles.toMutableList()
            currentFiles.addAll(files)
            state.copy(selectedFiles = currentFiles)
        }
    }

    private fun removeFile(file: FileToTransfer) {
        _state.update { state ->
            val updated = state.selectedFiles.filter { it.uri != file.uri }
            state.copy(selectedFiles = updated)
        }
    }

    private fun clearFiles() {
        _state.update { it.copy(selectedFiles = emptyList()) }
    }

    private fun sendFiles() {
        val address = NetworkAddress.parse(_state.value.addressInput)
        if (address == null || _state.value.selectedFiles.isEmpty()) return

        viewModelScope.launch {
            for (file in _state.value.selectedFiles) {
                sendFile(address, file)
            }
        }
    }

    private fun sendFile(address: NetworkAddress, file: FileToTransfer) {
        val transferId = createTransferId()

        val transfer = Transfer(
            id = transferId,
            fileInfo = FileInfo(
                name = file.name,
                size = file.size,
                mimeType = file.mimeType
            ),
            direction = TransferDirection.OUTGOING,
            status = TransferStatus.CONNECTING,
            startTime = System.currentTimeMillis(),
            localUri = file.uri
        )

        _state.update { state ->
            state.copy(activeTransfers = state.activeTransfers + transfer)
        }

        val job = viewModelScope.launch {
            try {
                sendFileUseCase(address, file).collect { result ->
                    when (result) {
                        is Result.Loading -> {
                            updateTransfer(transferId) { it.copy(status = TransferStatus.SENDING) }
                        }
                        is Result.Progress -> {
                            val now = System.currentTimeMillis()
                            updateTransfer(transferId) {
                                it.copy(
                                    status = TransferStatus.SENDING,
                                    progress = result.progress,
                                    bytesTransferred = result.bytesTransferred,
                                    speedBytesPerSecond = calculateTransferSpeed(it, result.bytesTransferred, now),
                                    lastProgressUpdateTime = now
                                )
                            }
                        }
                        is Result.Success -> {
                            val completed = updateTransfer(transferId) {
                                it.copy(
                                    status = TransferStatus.COMPLETED,
                                    progress = 1f,
                                    bytesTransferred = file.size,
                                    endTime = System.currentTimeMillis()
                                )
                            }
                            if (completed != null) {
                                addToHistory(completed)
                            }
                            _effect.emit(MainEffect.TransferComplete(file.name))
                        }
                        is Result.Error -> {
                            transferFailed(transferId, TransferError.Unknown(result.message ?: "Ошибка"))
                        }
                    }
                }
            } catch (e: CancellationException) {
                // Передача отменена пользователем или при потере соединения
                updateTransfer(transferId) {
                    it.copy(
                        status = TransferStatus.CANCELLED,
                        endTime = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                transferFailed(transferId, TransferError.Unknown(e.message ?: "Неизвестная ошибка", e))
            } finally {
                activeJobs.remove(transferId)
            }
        }

        activeJobs[transferId] = job
    }

    private fun handleIncomingFile(file: FileToTransfer) {
        // Найти существующий transfer по имени файла
        val existingTransfer = _state.value.activeTransfers.find {
            it.direction == TransferDirection.INCOMING && it.fileInfo.name == file.name
        }

        if (existingTransfer != null) {
            // Обновить существующий transfer как завершённый
            viewModelScope.launch {
                val completed = updateTransfer(existingTransfer.id) {
                    it.copy(
                        status = TransferStatus.COMPLETED,
                        progress = 1f,
                        bytesTransferred = file.size,
                        endTime = System.currentTimeMillis(),
                        localUri = file.uri
                    )
                }
                if (completed != null) {
                    addToHistory(completed)
                }
                _effect.emit(MainEffect.FileReceived(file))
            }
        } else {
            // Создать новый transfer (если прогресс не отслеживался)
            val transferId = createTransferId()

            val transfer = Transfer(
                id = transferId,
                fileInfo = FileInfo(
                    name = file.name,
                    size = file.size,
                    mimeType = file.mimeType
                ),
                direction = TransferDirection.INCOMING,
                status = TransferStatus.COMPLETED,
                progress = 1f,
                bytesTransferred = file.size,
                startTime = System.currentTimeMillis(),
                endTime = System.currentTimeMillis(),
                localUri = file.uri
            )

            _state.update { state ->
                state.copy(activeTransfers = state.activeTransfers + transfer)
            }

            viewModelScope.launch {
                addToHistory(transfer)
                _effect.emit(MainEffect.FileReceived(file))
            }
        }
    }

    private fun handleIncomingProgress(progress: com.arny.filetransfer.domain.repository.TransferProgress) {
        // Найти или создать transfer для входящего файла
        val existingTransfer = _state.value.activeTransfers.find {
            it.direction == TransferDirection.INCOMING && it.fileInfo.name == progress.fileName
        }

        if (existingTransfer != null) {
            val now = System.currentTimeMillis()
            updateTransfer(existingTransfer.id) {
                it.copy(
                    status = TransferStatus.RECEIVING,
                    progress = progress.progress,
                    bytesTransferred = progress.bytesTransferred,
                    speedBytesPerSecond = calculateTransferSpeed(it, progress.bytesTransferred, now),
                    lastProgressUpdateTime = now
                )
            }
        } else {
            // Создать новый transfer для отображения прогресса
            val transferId = progress.transferId
            val now = System.currentTimeMillis()
            val transfer = Transfer(
                id = transferId,
                fileInfo = FileInfo(
                    name = progress.fileName,
                    size = progress.totalBytes,
                    mimeType = "application/octet-stream"
                ),
                direction = TransferDirection.INCOMING,
                status = TransferStatus.RECEIVING,
                progress = progress.progress,
                bytesTransferred = progress.bytesTransferred,
                startTime = now,
                lastProgressUpdateTime = now
            )

            _state.update { state ->
                state.copy(activeTransfers = state.activeTransfers + transfer)
            }
        }
    }

    private fun cancelTransfer(transferId: String) {
        val transfer = _state.value.activeTransfers.firstOrNull { it.id == transferId }

        activeJobs[transferId]?.cancel()
        activeJobs.remove(transferId)

        if (transfer?.direction == TransferDirection.INCOMING) {
            viewModelScope.launch {
                serverRepository.rejectFile(transferId)
            }
        }

        updateTransfer(transferId) {
            it.copy(
                status = TransferStatus.CANCELLED,
                endTime = System.currentTimeMillis()
            )
        }
    }

    private fun cancelAllTransfers() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()

        _state.update { state ->
            state.copy(
                activeTransfers = state.activeTransfers.map { transfer ->
                    if (transfer.isActive) {
                        transfer.copy(
                            status = TransferStatus.CANCELLED,
                            endTime = System.currentTimeMillis()
                        )
                    } else transfer
                }
            )
        }
    }

    private fun updateTransferProgress(transfer: Transfer) {
        updateTransfer(transfer.id) { transfer }
    }

    private fun transferCompleted(transfer: Transfer) {
        viewModelScope.launch {
            addToHistory(transfer)
            _effect.emit(MainEffect.TransferComplete(transfer.fileInfo.name))
        }
    }

    private fun transferFailed(transferId: String, error: TransferError) {
        updateTransfer(transferId) {
            it.copy(
                status = TransferStatus.FAILED,
                error = error,
                endTime = System.currentTimeMillis()
            )
        }
        viewModelScope.launch {
            _effect.emit(MainEffect.TransferError(error.message))
        }
    }

    private suspend fun addToHistory(transfer: Transfer) {
        historyRepository.addEntry(TransferHistoryItem.from(transfer))
    }

    private fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
            _state.update { it.copy(historyFileAvailability = emptyMap()) }
        }
    }

    private fun deleteHistoryItem(item: TransferHistoryItem, deleteFile: Boolean) {
        viewModelScope.launch {
            if (deleteFile) {
                val deleted = historyFileDeleter.delete(item)
                if (!deleted) {
                    _effect.emit(MainEffect.ShowToast("Не удалось удалить файл с устройства"))
                }
            }
            historyRepository.removeEntry(item.id)
            _state.update {
                it.copy(historyFileAvailability = it.historyFileAvailability - item.id)
            }
        }
    }

    private fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    private fun refreshLocalIpAddress() {
        _state.update { it.copy(localIpAddress = networkInfoProvider.getLocalIpAddress()) }
    }

    private fun refreshHistoryFiles() {
        val availability = _state.value.history.associate { item ->
            item.id to historyFileChecker.check(item)
        }
        _state.update { it.copy(historyFileAvailability = availability) }
    }

    private fun calculateTransferSpeed(
        transfer: Transfer,
        newBytesTransferred: Long,
        now: Long
    ): Long? {
        val previousTime = transfer.lastProgressUpdateTime ?: transfer.startTime ?: return null
        val elapsedMillis = now - previousTime
        val transferredDelta = newBytesTransferred - transfer.bytesTransferred

        return if (elapsedMillis > 0 && transferredDelta >= 0) {
            (transferredDelta * 1000L) / elapsedMillis
        } else {
            transfer.speedBytesPerSecond
        }
    }

    private inline fun updateTransfer(transferId: String, update: (Transfer) -> Transfer): Transfer? {
        var updatedTransfer: Transfer? = null
        _state.update { state ->
            val updated = state.activeTransfers.map { transfer ->
                if (transfer.id == transferId) {
                    updatedTransfer = update(transfer)
                    updatedTransfer!!
                } else transfer
            }
            state.copy(activeTransfers = updated)
        }
        return updatedTransfer
    }

    override fun onCleared() {
        super.onCleared()
        heartbeatJob?.cancel()
        cancelAllTransfers()
        viewModelScope.launch {
            stopServerUseCase()
        }
    }
}
