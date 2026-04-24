package com.arny.filetransfer

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.arny.filetransfer.di.desktopModule
import com.arny.filetransfer.platform.DesktopFileManager
import com.arny.filetransfer.presentation.mvi.MainIntent
import com.arny.filetransfer.presentation.ui.screens.MainScreen
import com.arny.filetransfer.presentation.viewmodel.MainViewModel
import org.koin.compose.koinInject
import org.koin.core.context.startKoin
import java.awt.FileDialog
import java.awt.Frame

fun main() = application {
    startKoin {
        modules(desktopModule)
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "FileTransfer"
    ) {
        var selectedFiles by remember { mutableStateOf<List<String>>(emptyList()) }
        val viewModel: MainViewModel = koinInject()

        fun selectFiles() {
            val dialog = FileDialog(null as Frame?, "Выберите файлы", FileDialog.LOAD).apply {
                isMultipleMode = true
            }
            dialog.isVisible = true

            if (dialog.files.isNotEmpty()) {
                selectedFiles = dialog.files.map { it.absolutePath }
            }
        }

        LaunchedEffect(selectedFiles) {
            if (selectedFiles.isNotEmpty()) {
                val fileManager = DesktopFileManager()
                val files = selectedFiles.mapNotNull { fileManager.getFileInfo(it) }
                if (files.isNotEmpty()) {
                    viewModel.processIntent(MainIntent.AddFiles(files))
                }
                selectedFiles = emptyList()
            }
        }

        MainScreen(
            state = viewModel.state.collectAsState().value,
            effect = viewModel.effect,
            onIntent = viewModel::processIntent,
            onSelectFiles = { selectFiles() },
            onOpenReceivedFile = { uri, _, _ ->
                DesktopFileManager().openContainingFolder(uri)
            }
        )
    }
}
