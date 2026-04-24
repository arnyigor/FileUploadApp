package com.arny.filetransfer

import android.app.Application
import com.arny.filetransfer.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class FileTransferApp : Application() {
    override fun onCreate() {
        super.onCreate()
        
        startKoin {
            androidLogger(Level.ERROR)
            androidContext(this@FileTransferApp)
            modules(appModule)
        }
    }
}
