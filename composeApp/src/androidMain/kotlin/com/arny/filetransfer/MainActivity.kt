package com.arny.filetransfer

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.arny.filetransfer.platform.AndroidFileManager
import com.arny.filetransfer.presentation.mvi.MainIntent
import com.arny.filetransfer.presentation.ui.screens.MainScreen
import com.arny.filetransfer.presentation.ui.theme.FileTransferTheme
import com.arny.filetransfer.presentation.viewmodel.MainViewModel
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import java.io.File

class MainActivity : ComponentActivity() {

    private val androidFileManager: AndroidFileManager by inject()
    private val viewModel: MainViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        setContent {
            FileTransferTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

                    val filePickerLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenMultipleDocuments()
                    ) { uris ->
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                        }
                        selectedUris = uris
                    }

                    LaunchedEffect(selectedUris) {
                        val files = selectedUris.mapNotNull { uri ->
                            androidFileManager.getFileInfo(uri)
                        }
                        if (files.isNotEmpty()) {
                            viewModel.processIntent(MainIntent.AddFiles(files))
                        }
                        selectedUris = emptyList()
                    }

                    val state by viewModel.state.collectAsState()

                    MainScreen(
                        state = state,
                        effect = viewModel.effect,
                        onIntent = viewModel::processIntent,
                        onSelectFiles = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onOpenReceivedFile = { uri, mimeType, fileName ->
                            openReceivedFile(uri, mimeType, fileName)
                        },
                        onShareReceivedFile = { uri, mimeType, fileName ->
                            shareReceivedFile(uri, mimeType, fileName)
                        }
                    )
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val isGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

        if (!isGranted) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
    }

    private fun openReceivedFile(uri: String?, mimeType: String, fileName: String) {
        Log.d("FileOpen", "openReceivedFile: uri=$uri, mimeType=$mimeType, fileName=$fileName")

        try {
            val fileUri = resolveShareableUri(uri, fileName) ?: run {
                Toast.makeText(this, "Файл не найден: $fileName", Toast.LENGTH_SHORT).show()
                return
            }

            val resolvedMimeType = mimeType
                .takeIf { it.isNotBlank() && it != "null" }
                ?: contentResolver.getType(fileUri)
                ?: "*/*"

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, resolvedMimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Открыть файл"))
        } catch (e: ActivityNotFoundException) {
            Log.e("FileOpen", "No app found for file: uri=$uri, mimeType=$mimeType, fileName=$fileName", e)
            Toast.makeText(this, "Нет приложения для открытия файла", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e("FileOpen", "Failed to open file: uri=$uri, mimeType=$mimeType, fileName=$fileName", e)
            Toast.makeText(this, "Не удалось открыть файл: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareReceivedFile(uri: String?, mimeType: String, fileName: String) {
        Log.d("FileShare", "shareReceivedFile: uri=$uri, mimeType=$mimeType, fileName=$fileName")

        try {
            val fileUri = resolveShareableUri(uri, fileName) ?: run {
                Toast.makeText(this, "Файл не найден: $fileName", Toast.LENGTH_SHORT).show()
                return
            }

            val resolvedMimeType = mimeType
                .takeIf { it.isNotBlank() && it != "null" }
                ?: contentResolver.getType(fileUri)
                ?: "*/*"

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = resolvedMimeType
                putExtra(Intent.EXTRA_STREAM, fileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Поделиться файлом"))
        } catch (e: Exception) {
            Log.e("FileShare", "Failed to share file: uri=$uri, mimeType=$mimeType, fileName=$fileName", e)
            Toast.makeText(this, "Не удалось поделиться файлом: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun resolveShareableUri(uri: String?, fileName: String): Uri? {
        val rawUri = uri?.takeIf { it.isNotBlank() }
        return when {
            rawUri == null -> androidFileManager.resolveUriForHistoryFile(fileName)
            rawUri.startsWith("content://") -> Uri.parse(rawUri)
            rawUri.startsWith("file://") -> {
                val file = File(Uri.parse(rawUri).path ?: "")
                if (file.exists()) {
                    androidFileManager.getUriForFile(file)
                } else {
                    androidFileManager.resolveUriForHistoryFile(file.name.ifBlank { fileName })
                }
            }
            else -> {
                val file = File(rawUri)
                if (file.exists()) {
                    androidFileManager.getUriForFile(file)
                } else {
                    androidFileManager.resolveUriForHistoryFile(file.name.ifBlank { fileName })
                }
            }
        }
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1001
    }
}
