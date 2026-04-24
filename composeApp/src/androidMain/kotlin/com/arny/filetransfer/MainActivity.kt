package com.arny.filetransfer

import android.net.Uri
import android.os.Bundle
import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
                        }
                    )
                }
            }
        }
    }

    private fun openReceivedFile(uri: String?, mimeType: String, fileName: String) {
        Log.d("FileOpen", "openReceivedFile: uri=$uri, mimeType=$mimeType, fileName=$fileName")

        try {
            val rawUri = uri?.takeIf { it.isNotBlank() }
            val fileUri = when {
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
            } ?: run {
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
}
