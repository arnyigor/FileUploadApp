package com.arny.filetransfer.presentation.mvi

import com.arny.filetransfer.core.constants.NetworkConstants
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.domain.model.FileToTransfer

// ===== STATE =====

data class MainState(
    val role: UserRole = UserRole.CLIENT,
    val addressInput: String = "",
    val savedAddress: NetworkAddress? = null,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val isServerRunning: Boolean = false,
    val serverPort: Int = NetworkConstants.DEFAULT_PORT,
    val selectedFiles: List<FileToTransfer> = emptyList(),
    val activeTransfers: List<Transfer> = emptyList(),
    val history: List<TransferHistoryItem> = emptyList(),
    val historyFileAvailability: Map<String, FileAvailability> = emptyMap(),
    val connectedClients: List<ConnectedClient> = emptyList(),
    val localIpAddress: String? = null,
    val error: String? = null,
    val isLoading: Boolean = false
) {
    val canConnect: Boolean
        get() = NetworkAddress.isValidAddress(addressInput) && 
                connectionStatus != ConnectionStatus.CONNECTING &&
                !isLoading
    
    val canSend: Boolean
        get() = canConnect && selectedFiles.isNotEmpty() && connectionStatus == ConnectionStatus.CONNECTED
    
    val canStartServer: Boolean
        get() = !isServerRunning && serverPort in 1..65535
    
    val canStopServer: Boolean
        get() = isServerRunning

    val localServerAddress: String?
        get() = localIpAddress?.let { "$it:$serverPort" }
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR;
    
    val isConnected: Boolean get() = this == CONNECTED
    val isConnecting: Boolean get() = this == CONNECTING
    val isDisconnected: Boolean get() = this == DISCONNECTED
}

// ===== INTENT =====

sealed class MainIntent {
    // Role
    data class SetRole(val role: UserRole) : MainIntent()
    
    // Address
    data class SetAddressInput(val address: String) : MainIntent()
    data object SaveAddress : MainIntent()
    
    // Server
    data class SetServerPort(val port: Int) : MainIntent()
    data object StartServer : MainIntent()
    data object StopServer : MainIntent()
    
    // Connection
    data object Connect : MainIntent()
    data object Disconnect : MainIntent()
    data object CheckConnection : MainIntent()
    
    // Files
    data class AddFiles(val files: List<FileToTransfer>) : MainIntent()
    data class RemoveFile(val file: FileToTransfer) : MainIntent()
    data object ClearFiles : MainIntent()
    data object SendFiles : MainIntent()
    
    // Transfer
    data class CancelTransfer(val transferId: String) : MainIntent()
    data class UpdateTransferProgress(val transfer: Transfer) : MainIntent()
    data class TransferCompleted(val transfer: Transfer) : MainIntent()
    data class TransferFailed(val transferId: String, val error: TransferError) : MainIntent()
    
    // History
    data object RefreshHistoryFiles : MainIntent()
    data class DeleteHistoryItem(val item: TransferHistoryItem, val deleteFile: Boolean) : MainIntent()
    data object ClearHistory : MainIntent()
    
    // Errors
    data object DismissError : MainIntent()
}

// ===== EFFECT =====

sealed class MainEffect {
    data class ShowToast(val message: String) : MainEffect()
    data class NavigateToSettings(val route: String) : MainEffect()
    data object OpenFilePicker : MainEffect()
    data class FileReceived(val file: FileToTransfer) : MainEffect()
    data class TransferComplete(val fileName: String) : MainEffect()
    data class TransferError(val message: String) : MainEffect()
}
