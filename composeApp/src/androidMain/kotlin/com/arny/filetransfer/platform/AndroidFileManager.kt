package com.arny.filetransfer.platform

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.arny.filetransfer.domain.model.FileToTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class AndroidFileManager(private val context: Context) {
    
    private val downloadsDir: File
        get() = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) 
            ?: context.filesDir
    
    fun getDownloadsPath(): String = downloadsDir.absolutePath

    fun resolveUriForHistoryFile(fileName: String): Uri? {
        val targetName = fileName.takeIf { it.isNotBlank() } ?: return null

        val appFile = File(downloadsDir, targetName)
        if (appFile.exists() && appFile.isFile) {
            return getUriForFile(appFile)
        }

        val publicDownloadsFile = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            targetName
        )
        if (publicDownloadsFile.exists() && publicDownloadsFile.isFile) {
            return getUriForFile(publicDownloadsFile)
        }

        return findMediaStoreUriByName(targetName)
    }
    
    suspend fun getFileInfo(uri: Uri): FileToTransfer? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    
                    val name = if (nameIndex >= 0) cursor.getString(nameIndex) else "file"
                    val size = if (sizeIndex >= 0) cursor.getLong(sizeIndex) else 0L
                    val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    
                    FileToTransfer(
                        uri = uri.toString(),
                        name = name,
                        size = size,
                        mimeType = mimeType
                    )
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }
    
    suspend fun copyToDownloads(uri: Uri, fileName: String): File? = withContext(Dispatchers.IO) {
        try {
            val outputFile = File(downloadsDir, fileName)
            
            // Handle name conflicts
            val uniqueFile = generateUniqueFile(outputFile)
            
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(uniqueFile).use { output ->
                    input.copyTo(output)
                }
            }
            
            uniqueFile
        } catch (e: Exception) {
            null
        }
    }
    
    private fun generateUniqueFile(file: File): File {
        if (!file.exists()) return file
        
        val parent = file.parentFile ?: return file
        val nameWithoutExt = file.nameWithoutExtension
        val extension = file.extension
        
        var counter = 1
        var newFile: File
        do {
            val newName = if (extension.isNotEmpty()) {
                "${nameWithoutExt}_$counter.$extension"
            } else {
                "${nameWithoutExt}_$counter"
            }
            newFile = File(parent, newName)
            counter++
        } while (newFile.exists())
        
        return newFile
    }
    
    suspend fun openFile(file: File): Uri = withContext(Dispatchers.IO) {
        getUriForFile(file)
    }

    fun getUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun findMediaStoreUriByName(fileName: String): Uri? {
        val collections = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Files.getContentUri("external"))
        }

        collections.forEach { collection ->
            val uri = runCatching {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                    arrayOf(fileName),
                    null
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        null
                    } else {
                        val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        ContentUris.withAppendedId(collection, cursor.getLong(idIndex))
                    }
                }
            }.getOrNull()

            if (uri != null) return uri
        }

        return null
    }
}
