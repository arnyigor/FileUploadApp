package com.arny.filetransfer.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

/**
 * Helper для binding к TransferForegroundService и получения updates
 */
class TransferServiceConnection(private val context: Context) {

    private var service: TransferForegroundService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val localBinder = binder as? TransferForegroundService.LocalBinder
            service = localBinder?.getService()
            isBound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            isBound = false
        }
    }

    fun bind(): Boolean {
        return try {
            val intent = Intent(context, TransferForegroundService::class.java)
            context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            false
        }
    }

    fun unbind() {
        if (isBound) {
            context.unbindService(serviceConnection)
            isBound = false
            service = null
        }
    }

    fun getService(): TransferForegroundService? = service

    fun isBound(): Boolean = isBound

    companion object {
        fun withBoundService(context: Context, block: (TransferForegroundService) -> Unit) {
            val connection = TransferServiceConnection(context)
            if (connection.bind()) {
                connection.getService()?.let(block)
                connection.unbind()
            }
        }
    }
}
