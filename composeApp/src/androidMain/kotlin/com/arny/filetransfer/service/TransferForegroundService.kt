package com.arny.filetransfer.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.arny.filetransfer.MainActivity
import com.arny.filetransfer.R
import com.arny.filetransfer.core.model.ChunkedTransferState
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Foreground Service для передачи файлов в background.
 * Обеспечивает survival при выходе на home screen и переключении приложений.
 */
class TransferForegroundService : Service() {

    private val binder = LocalBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var stopServiceJob: Job? = null

    private val _activeTransfers = MutableStateFlow<List<ChunkedTransferState>>(emptyList())
    val activeTransfers: StateFlow<List<ChunkedTransferState>> = _activeTransfers.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    inner class LocalBinder : Binder() {
        fun getService(): TransferForegroundService = this@TransferForegroundService
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStartService(intent)
            ACTION_STOP -> stopForegroundService()
            ACTION_UPDATE_TRANSFER -> updateTransfer(intent)
            ACTION_PAUSE_TRANSFER -> pauseTransfer(intent)
            ACTION_RESUME_TRANSFER -> resumeTransfer(intent)
            ACTION_CANCEL_TRANSFER -> cancelTransfer(intent)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun handleStartService(intent: Intent) {
        val notification = createNotification(null)
        startForeground(NOTIFICATION_ID, notification)
        _isRunning.value = true
    }

    private fun stopForegroundService() {
        _activeTransfers.value.forEach { transfer ->
            broadcastTransferCancelled(transfer.transferId)
        }
        _isRunning.value = false
        _activeTransfers.value = emptyList()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateTransfer(intent: Intent) {
        val transferId = intent.getStringExtra(EXTRA_TRANSFER_ID) ?: return
        val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: ""
        val progress = intent.getIntExtra(EXTRA_PROGRESS, 0)
        val status = intent.getStringExtra(EXTRA_STATUS)?.let {
            runCatching { ChunkedTransferStatus.valueOf(it) }.getOrNull()
        } ?: ChunkedTransferStatus.IN_PROGRESS

        // Update notification
        val notification = createNotification(
            TransferProgressInfo(
                transferId = transferId,
                fileName = fileName,
                progress = progress,
                status = status
            )
        )
        notifyTransfer(notification)

        // Update internal state
        _activeTransfers.update { current ->
            val updated = current.map { transfer ->
                if (transfer.transferId == transferId) {
                    transfer.copy(
                        transferredBytes = (transfer.totalSize * progress / 100).toLong(),
                        status = status,
                        lastUpdateAt = System.currentTimeMillis()
                    )
                } else transfer
            }

            if (current.any { it.transferId == transferId }) {
                updated
            } else {
                updated + ChunkedTransferState(
                    transferId = transferId,
                    fileName = fileName,
                    fileUri = "",
                    mimeType = "",
                    totalSize = 100L,
                    transferredBytes = progress.coerceIn(0, 100).toLong(),
                    status = status
                )
            }
        }

        // Auto-cleanup finished transfers with delay
        if (status in TERMINAL_STATUSES) {
            scheduleTransferRemoval(transferId)
        }
    }

    private fun pauseTransfer(intent: Intent) {
        val transferId = intent.getStringExtra(EXTRA_TRANSFER_ID) ?: return
        _activeTransfers.value = _activeTransfers.value.map { transfer ->
            if (transfer.transferId == transferId) {
                transfer.copy(status = ChunkedTransferStatus.PAUSED)
            } else transfer
        }
    }

    private fun resumeTransfer(intent: Intent) {
        val transferId = intent.getStringExtra(EXTRA_TRANSFER_ID) ?: return
        _activeTransfers.value = _activeTransfers.value.map { transfer ->
            if (transfer.transferId == transferId) {
                transfer.copy(status = ChunkedTransferStatus.RESUMING)
            } else transfer
        }
    }

    private fun cancelTransfer(intent: Intent) {
        val transferId = intent.getStringExtra(EXTRA_TRANSFER_ID) ?: return
        _activeTransfers.value = _activeTransfers.value.filterNot { it.transferId == transferId }

        broadcastTransferCancelled(transferId)

        if (_activeTransfers.value.isEmpty()) {
            stopForegroundService()
        } else {
            updateNotification()
        }
    }

    private fun broadcastTransferCancelled(transferId: String) {
        val broadcastIntent = Intent(ACTION_TRANSFER_CANCELLED).apply {
            putExtra(EXTRA_TRANSFER_ID, transferId)
            setPackage(packageName)
        }
        sendBroadcast(broadcastIntent)
    }

    // Public API для добавления/обновления transfers
    fun addTransfer(transfer: ChunkedTransferState) {
        _activeTransfers.value = _activeTransfers.value + transfer
        updateNotification()
    }

    fun updateTransferState(transfer: ChunkedTransferState) {
        _activeTransfers.value = _activeTransfers.value.map {
            if (it.transferId == transfer.transferId) transfer else it
        }
        updateNotification()
    }

    fun removeTransfer(transferId: String) {
        _activeTransfers.value = _activeTransfers.value.filterNot { it.transferId == transferId }
        
        if (_activeTransfers.value.isEmpty()) {
            stopForegroundService()
        } else {
            updateNotification()
        }
    }

    fun getTransfer(transferId: String): ChunkedTransferState? {
        return _activeTransfers.value.find { it.transferId == transferId }
    }

    private fun updateNotification() {
        val firstTransfer = _activeTransfers.value.firstOrNull()
        val notification = createNotification(
            firstTransfer?.let {
                TransferProgressInfo(
                    transferId = it.transferId,
                    fileName = it.fileName,
                    progress = it.progressPercent.toInt(),
                    status = it.status
                )
            }
        )
        notifyTransfer(notification)
    }

    private fun notifyTransfer(notification: Notification) {
        if (!canPostNotifications()) return
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Передача файлов",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Уведомления о передаче файлов"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(progressInfo: TransferProgressInfo?): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Передача файлов")
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        if (progressInfo != null) {
            builder.setContentText(progressInfo.fileName)

            val statusText = when (progressInfo.status) {
                ChunkedTransferStatus.IN_PROGRESS -> "Отправка: ${progressInfo.progress}%"
                ChunkedTransferStatus.RESUMING -> "Возобновление..."
                ChunkedTransferStatus.PAUSED -> "Приостановлено: ${progressInfo.progress}%"
                ChunkedTransferStatus.COMPLETED -> "Завершено"
                ChunkedTransferStatus.FAILED -> "Ошибка"
                else -> "Обработка..."
            }

            builder.setSubText(statusText)

            if (progressInfo.status == ChunkedTransferStatus.COMPLETED ||
                progressInfo.status == ChunkedTransferStatus.FAILED) {
                // Don't show progress bar for terminal states
                builder.setProgress(100, progressInfo.progress, false)
            } else {
                builder.setProgress(100, progressInfo.progress, false)
            }

            // Add action buttons
            if (progressInfo.status == ChunkedTransferStatus.IN_PROGRESS ||
                progressInfo.status == ChunkedTransferStatus.RESUMING) {

                val pauseIntent = Intent(this, TransferForegroundService::class.java).apply {
                    action = ACTION_PAUSE_TRANSFER
                    putExtra(EXTRA_TRANSFER_ID, progressInfo.transferId)
                }
                val pausePendingIntent = PendingIntent.getService(
                    this, 1, pauseIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(android.R.drawable.ic_media_pause, "Пауза", pausePendingIntent)
            }

            if (progressInfo.status == ChunkedTransferStatus.PAUSED) {
                val resumeIntent = Intent(this, TransferForegroundService::class.java).apply {
                    action = ACTION_RESUME_TRANSFER
                    putExtra(EXTRA_TRANSFER_ID, progressInfo.transferId)
                }
                val resumePendingIntent = PendingIntent.getService(
                    this, 2, resumeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(android.R.drawable.ic_media_play, "Продолжить", resumePendingIntent)
            }

            val cancelIntent = Intent(this, TransferForegroundService::class.java).apply {
                action = ACTION_CANCEL_TRANSFER
                putExtra(EXTRA_TRANSFER_ID, progressInfo.transferId)
            }
            val cancelPendingIntent = PendingIntent.getService(
                this, 3, cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Отмена", cancelPendingIntent)
        } else {
            builder.setContentText("Ожидание...")
            builder.setProgress(0, 0, true)
        }

        return builder.build()
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "FileTransfer::TransferWakeLock"
        ).apply {
            acquire(60 * 60 * 1000L) // Max 1 hour
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                it.release()
            }
        }
        wakeLock = null
    }

    /**
     * Schedule removal of finished transfer with delay to show final notification
     */
    private fun scheduleTransferRemoval(transferId: String) {
        scope.launch {
            kotlinx.coroutines.delay(FINISHED_TRANSFER_DISPLAY_DURATION_MS)
            removeTransfer(transferId)
        }
    }

    /**
     * Check if all transfers are finished and schedule service stop
     */
    private fun checkAndStopIfAllFinished() {
        val allFinished = _activeTransfers.value.all { it.status in TERMINAL_STATUSES }
        
        if (allFinished && _activeTransfers.value.isNotEmpty()) {
            // Cancel any pending stop job
            stopServiceJob?.cancel()
            
            // Schedule new stop with delay
            stopServiceJob = scope.launch {
                kotlinx.coroutines.delay(FINISHED_TRANSFER_DISPLAY_DURATION_MS)
                
                // Double-check before stopping
                if (_activeTransfers.value.all { it.status in TERMINAL_STATUSES }) {
                    _activeTransfers.value = emptyList()
                    stopForegroundService()
                }
            }
        }
    }

    data class TransferProgressInfo(
        val transferId: String,
        val fileName: String,
        val progress: Int,
        val status: ChunkedTransferStatus
    )

    companion object {
        const val CHANNEL_ID = "transfer_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.arny.filetransfer.action.START"
        const val ACTION_STOP = "com.arny.filetransfer.action.STOP"
        const val ACTION_UPDATE_TRANSFER = "com.arny.filetransfer.action.UPDATE_TRANSFER"
        const val ACTION_PAUSE_TRANSFER = "com.arny.filetransfer.action.PAUSE_TRANSFER"
        const val ACTION_RESUME_TRANSFER = "com.arny.filetransfer.action.RESUME_TRANSFER"
        const val ACTION_CANCEL_TRANSFER = "com.arny.filetransfer.action.CANCEL_TRANSFER"
        const val ACTION_TRANSFER_CANCELLED = "com.arny.filetransfer.action.TRANSFER_CANCELLED"

        const val EXTRA_TRANSFER_ID = "transfer_id"
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_PROGRESS = "progress"
        const val EXTRA_STATUS = "status"

        // Duration to display finished transfer notification before auto-cleanup
        private const val FINISHED_TRANSFER_DISPLAY_DURATION_MS = 3000L

        // Terminal statuses that indicate transfer completion
        private val TERMINAL_STATUSES = setOf(
            ChunkedTransferStatus.COMPLETED,
            ChunkedTransferStatus.FAILED,
            ChunkedTransferStatus.CANCELLED
        )

        fun startService(context: Context) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateTransfer(
            context: Context,
            transferId: String,
            fileName: String,
            progress: Int,
            status: ChunkedTransferStatus
        ) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_UPDATE_TRANSFER
                putExtra(EXTRA_TRANSFER_ID, transferId)
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_PROGRESS, progress)
                putExtra(EXTRA_STATUS, status.name)
            }
            context.startService(intent)
        }

        fun cancelTransfer(context: Context, transferId: String) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_CANCEL_TRANSFER
                putExtra(EXTRA_TRANSFER_ID, transferId)
            }
            context.startService(intent)
        }
    }
}
