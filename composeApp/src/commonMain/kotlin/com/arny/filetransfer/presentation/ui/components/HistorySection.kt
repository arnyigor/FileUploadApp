package com.arny.filetransfer.presentation.ui.components

import androidx.compose.foundation.clickable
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
import com.arny.filetransfer.core.model.FileAvailability
import com.arny.filetransfer.core.model.TransferHistoryItem
import com.arny.filetransfer.core.model.TransferStatus

@Composable
fun HistorySection(
    history: List<TransferHistoryItem>,
    fileAvailability: Map<String, FileAvailability>,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenItem: (TransferHistoryItem) -> Unit,
    onShareItem: ((TransferHistoryItem) -> Unit)? = null,
    onDeleteItem: (TransferHistoryItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var itemToDelete by remember { mutableStateOf<TransferHistoryItem?>(null) }
    var deletePhysicalFile by remember { mutableStateOf(false) }

    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = {
                itemToDelete = null
                deletePhysicalFile = false
            },
            title = { Text("Удалить из истории?") },
            text = {
                Column {
                    Text("Запись '${item.fileName}' будет удалена из истории передач.")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deletePhysicalFile,
                            onCheckedChange = { deletePhysicalFile = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Также удалить файл с устройства")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(item, deletePhysicalFile)
                        itemToDelete = null
                        deletePhysicalFile = false
                    }
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        itemToDelete = null
                        deletePhysicalFile = false
                    }
                ) {
                    Text("Отмена")
                }
            }
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "История передач",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (history.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onRefresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Обновить"
                            )
                        }
                        TextButton(onClick = onClearHistory) {
                            Text("Очистить")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "История пуста",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        HistoryItem(
                            item = item,
                            availability = fileAvailability[item.id] ?: FileAvailability.UNKNOWN,
                            onOpen = { onOpenItem(item) },
                            onShare = onShareItem?.let { share ->
                                { share(item) }
                            },
                            onDelete = {
                                itemToDelete = item
                                deletePhysicalFile = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(
    item: TransferHistoryItem,
    availability: FileAvailability,
    onOpen: () -> Unit,
    onShare: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canShowOpenAction = item.canShowOpenAction

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (canShowOpenAction) Modifier.clickable(onClick = onOpen) else Modifier),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (item.direction == com.arny.filetransfer.core.model.TransferDirection.OUTGOING)
                        Icons.Default.Upload else Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.fileSizeFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.timestampFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (canShowOpenAction) {
                    if (onShare != null) {
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Поделиться"
                            )
                        }
                    }
                    IconButton(onClick = onOpen) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = "Открыть"
                        )
                    }
                }
                FileAvailabilityIcon(availability = availability)
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Удалить из истории",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                HistoryStatusChip(status = item.status)
            }
        }
    }
}

@Composable
private fun FileAvailabilityIcon(
    availability: FileAvailability,
    modifier: Modifier = Modifier
) {
    val (icon, tint, description) = when (availability) {
        FileAvailability.EXISTS -> Triple(
            Icons.Default.InsertDriveFile,
            MaterialTheme.colorScheme.primary,
            "Файл доступен"
        )
        FileAvailability.MISSING -> Triple(
            Icons.Default.ReportProblem,
            MaterialTheme.colorScheme.error,
            "Файл не найден"
        )
        FileAvailability.UNKNOWN -> Triple(
            Icons.Default.HelpOutline,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Файл не проверен"
        )
    }

    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = tint,
        modifier = modifier.size(20.dp)
    )
}

@Composable
private fun HistoryStatusChip(
    status: TransferStatus,
    modifier: Modifier = Modifier
) {
    val (color, text) = when (status) {
        TransferStatus.COMPLETED -> MaterialTheme.colorScheme.primary to "✓"
        TransferStatus.FAILED -> MaterialTheme.colorScheme.error to "✗"
        TransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant to "○"
        else -> MaterialTheme.colorScheme.onSurfaceVariant to "?"
    }

    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.2f),
        shape = MaterialTheme.shapes.extraSmall
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}
