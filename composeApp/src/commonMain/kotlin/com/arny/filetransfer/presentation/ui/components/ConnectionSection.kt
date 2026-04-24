package com.arny.filetransfer.presentation.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arny.filetransfer.presentation.mvi.ConnectionStatus
import com.arny.filetransfer.core.model.ConnectedClient
import com.arny.filetransfer.core.model.UserRole

@Composable
fun ConnectionSection(
    role: UserRole,
    addressInput: String,
    savedAddress: String?,
    connectionStatus: ConnectionStatus,
    onAddressChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSaveAddress: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Подключение",
                style = MaterialTheme.typography.titleMedium
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            OutlinedTextField(
                value = addressInput,
                onValueChange = onAddressChange,
                label = { Text("Адрес (IP:PORT)") },
                placeholder = { Text("192.168.1.100:8080") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = connectionStatus != ConnectionStatus.CONNECTING,
                leadingIcon = {
                    Icon(Icons.Default.Lan, contentDescription = null)
                }
            )
            
            if (savedAddress != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Сохранённый: $savedAddress",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveAddress,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Сохранить")
                }
                
                when (connectionStatus) {
                    ConnectionStatus.CONNECTED -> {
                        Button(
                            onClick = onDisconnect,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Отключить")
                        }
                    }
                    ConnectionStatus.CONNECTING -> {
                        Button(
                            onClick = { },
                            modifier = Modifier.weight(1f),
                            enabled = false
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Подключение...")
                        }
                    }
                    else -> {
                        Button(
                            onClick = onConnect,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Подключиться")
                        }
                    }
                }
            }
            
            if (connectionStatus == ConnectionStatus.CONNECTED) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Подключено",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ServerSection(
    isRunning: Boolean,
    port: Int,
    onPortChange: (Int) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    localIpAddress: String?,
    localServerAddress: String?,
    connectedClients: List<ConnectedClient>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Сервер",
                style = MaterialTheme.typography.titleMedium
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            OutlinedTextField(
                value = port.toString(),
                onValueChange = { value ->
                    value.toIntOrNull()?.let { onPortChange(it) }
                },
                label = { Text("Порт") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isRunning,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                leadingIcon = {
                    Icon(Icons.Default.Router, contentDescription = null)
                }
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            AssistChip(
                onClick = {},
                enabled = false,
                leadingIcon = {
                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                label = {
                    Text(localServerAddress?.let { "Адрес для Android: $it" } ?: "IP адрес не найден")
                }
            )

            if (localIpAddress == null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Проверьте, что устройство подключено к Wi-Fi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            if (isRunning) {
                Button(
                    onClick = onStopServer,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Остановить сервер")
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Сервер запущен. Ждите входящих файлов...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ConnectedClientsSection(connectedClients = connectedClients)
            } else {
                Button(
                    onClick = onStartServer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Запустить сервер")
                }
            }
        }
    }
}

@Composable
private fun ConnectedClientsSection(
    connectedClients: List<ConnectedClient>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Devices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Клиенты: ${connectedClients.size}",
                style = MaterialTheme.typography.titleSmall
            )
        }

        if (connectedClients.isEmpty()) {
            Text(
                text = "Подключений пока нет",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            connectedClients.forEach { client ->
                ClientRow(client = client)
            }
        }
    }
}

@Composable
private fun ClientRow(
    client: ConnectedClient,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Lan,
                    contentDescription = null,
                    tint = if (client.isConnected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = client.address,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                    Text(
                        text = "Активность: ${client.lastSeenFormatted}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            AssistChip(
                onClick = {},
                enabled = false,
                label = {
                    Text(
                        when {
                            !client.isConnected -> "Отключен"
                            client.isActive -> "Активен"
                            else -> "Подключен"
                        }
                    )
                }
            )
        }
    }
}
