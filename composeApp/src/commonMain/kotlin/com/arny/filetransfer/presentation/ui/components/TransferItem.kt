package com.arny.filetransfer.presentation.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arny.filetransfer.core.model.*
import com.arny.filetransfer.presentation.ui.theme.*

@Composable
fun TransferItem(
    transfer: Transfer,
    onCancel: () -> Unit,
    onOpen: ((Transfer) -> Unit)? = null,
    onShare: ((Transfer) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val statusColor by animateColorAsState(
        targetValue = when (transfer.status) {
            TransferStatus.IDLE -> StatusIdle
            TransferStatus.CONNECTING -> StatusConnecting
            TransferStatus.SENDING, TransferStatus.RECEIVING -> StatusActive
            TransferStatus.COMPLETED -> StatusCompleted
            TransferStatus.FAILED -> StatusFailed
            TransferStatus.CANCELLED -> StatusCancelled
        },
        label = "statusColor"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transfer.fileInfo.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = transfer.fileInfo.sizeFormatted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TransferStatusChip(
                    status = transfer.status,
                    color = statusColor
                )
            }

            if (transfer.status.isActive) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { transfer.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${(transfer.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    transfer.speedFormatted?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (transfer.status.isFinished && transfer.status == TransferStatus.FAILED) {
                transfer.error?.let { error ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = error.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = Error
                    )
                }
            }

            if (transfer.isActive) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Отмена")
                }
            }

            if (transfer.isCompleted && transfer.direction.isIncoming && transfer.localUri != null && onOpen != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onShare != null) {
                        TextButton(onClick = { onShare(transfer) }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Поделиться")
                        }
                    }
                    TextButton(onClick = { onOpen(transfer) }) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Открыть")
                    }
                }
            }
        }
    }
}

@Composable
fun TransferStatusChip(
    status: TransferStatus,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = when (status) {
                TransferStatus.IDLE -> "Ожидание"
                TransferStatus.CONNECTING -> "Подключение"
                TransferStatus.SENDING -> "Отправка"
                TransferStatus.RECEIVING -> "Прием"
                TransferStatus.COMPLETED -> "Завершено"
                TransferStatus.FAILED -> "Ошибка"
                TransferStatus.CANCELLED -> "Отменено"
            },
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}
