package com.arny.filetransfer.presentation.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arny.filetransfer.core.model.UserRole
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.presentation.mvi.*
import com.arny.filetransfer.presentation.ui.components.*
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MainState,
    effect: Flow<MainEffect>,
    onIntent: (MainIntent) -> Unit,
    onSelectFiles: () -> Unit,
    onOpenReceivedFile: (uri: String?, mimeType: String, fileName: String) -> Unit,
    onShareReceivedFile: ((uri: String?, mimeType: String, fileName: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(effect) {
        effect.collect { effect ->
            when (effect) {
                is MainEffect.ShowToast -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
                is MainEffect.FileReceived -> {
                    snackbarHostState.showSnackbar("Получен файл: ${effect.file.name}")
                }
                is MainEffect.TransferComplete -> {
                    snackbarHostState.showSnackbar("Отправлен: ${effect.fileName}")
                }
                is MainEffect.TransferError -> {
                    snackbarHostState.showSnackbar("Ошибка: ${effect.message}")
                }
                else -> {}
            }
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let { error ->
            snackbarHostState.showSnackbar(error)
            onIntent(MainIntent.DismissError)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("FileTransfer") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Role Switcher
            item {
                RoleSwitcher(
                    currentRole = state.role,
                    onRoleChange = { onIntent(MainIntent.SetRole(it)) }
                )
            }

            // Connection/Server Section based on role
            item {
                when (state.role) {
                    UserRole.CLIENT -> {
                        ConnectionSection(
                            role = state.role,
                            addressInput = state.addressInput,
                            savedAddress = state.savedAddress?.fullAddress,
                            connectionStatus = state.connectionStatus,
                            onAddressChange = { onIntent(MainIntent.SetAddressInput(it)) },
                            onConnect = { onIntent(MainIntent.Connect) },
                            onDisconnect = { onIntent(MainIntent.Disconnect) },
                            onSaveAddress = { onIntent(MainIntent.SaveAddress) }
                        )
                    }
                    UserRole.SERVER -> {
                        ServerSection(
                            isRunning = state.isServerRunning,
                            port = state.serverPort,
                            onPortChange = { onIntent(MainIntent.SetServerPort(it)) },
                            onStartServer = { onIntent(MainIntent.StartServer) },
                            onStopServer = { onIntent(MainIntent.StopServer) },
                            localIpAddress = state.localIpAddress,
                            localServerAddress = state.localServerAddress,
                            connectedClients = state.connectedClients
                        )
                    }
                }
            }

            // File Selection (for CLIENT mode)
            if (state.role == UserRole.CLIENT) {
                item {
                    FileSelectionCard(
                        selectedFiles = state.selectedFiles,
                        onAddFiles = onSelectFiles,
                        onRemoveFile = { onIntent(MainIntent.RemoveFile(it)) },
                        onClearFiles = { onIntent(MainIntent.ClearFiles) },
                        onSendFiles = { onIntent(MainIntent.SendFiles) },
                        canSend = state.canSend,
                        isSending = state.activeTransfers.any { it.direction == com.arny.filetransfer.core.model.TransferDirection.OUTGOING && it.isActive }
                    )
                }
            }

            // Active Transfers
            if (state.activeTransfers.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Текущие передачи",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }

                items(state.activeTransfers, key = { it.id }) { transfer ->
                    TransferItem(
                        transfer = transfer,
                        onCancel = { onIntent(MainIntent.CancelTransfer(transfer.id)) },
                        onOpen = { opened ->
                            onOpenReceivedFile(opened.localUri, opened.fileInfo.mimeType, opened.fileInfo.name)
                        },
                        onShare = onShareReceivedFile?.let { share ->
                            { shared ->
                                share(shared.localUri, shared.fileInfo.mimeType, shared.fileInfo.name)
                            }
                        }
                    )
                }
            }

            // History
            item {
                HistorySection(
                    history = state.history,
                    fileAvailability = state.historyFileAvailability,
                    onRefresh = { onIntent(MainIntent.RefreshHistoryFiles) },
                    onClearHistory = { onIntent(MainIntent.ClearHistory) },
                    onOpenItem = { item ->
                        onOpenReceivedFile(item.localUri, item.mimeType, item.fileName)
                    },
                    onShareItem = onShareReceivedFile?.let { share ->
                        { item ->
                            share(item.localUri, item.mimeType, item.fileName)
                        }
                    },
                    onDeleteItem = { item, deleteFile ->
                        onIntent(MainIntent.DeleteHistoryItem(item, deleteFile))
                    }
                )
            }

            // Bottom spacing
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
