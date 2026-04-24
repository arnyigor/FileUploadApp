package com.arny.filetransfer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.arny.filetransfer.presentation.ui.screens.MainScreen
import com.arny.filetransfer.presentation.ui.theme.FileTransferTheme
import com.arny.filetransfer.presentation.viewmodel.MainViewModel
import org.koin.compose.koinInject

@Composable
fun App(
    onSelectFiles: () -> Unit,
    onOpenReceivedFile: (uri: String?, mimeType: String, fileName: String) -> Unit = { _, _, _ -> }
) {
    FileTransferTheme {
        val viewModel: MainViewModel = koinInject()
        val state by viewModel.state.collectAsState()
        
        MainScreen(
            state = state,
            effect = viewModel.effect,
            onIntent = viewModel::processIntent,
            onSelectFiles = onSelectFiles,
            onOpenReceivedFile = onOpenReceivedFile
        )
    }
}
