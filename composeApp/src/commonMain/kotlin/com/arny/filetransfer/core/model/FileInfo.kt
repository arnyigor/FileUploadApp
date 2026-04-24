package com.arny.filetransfer.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

@Serializable
data class FileInfo(
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream",
    val checksum: String? = null
) {
    val sizeFormatted: String
        get() = formatFileSize(size)
    
    companion object {
        fun formatFileSize(bytes: Long): String {
            return when {
                bytes < 1024 -> "$bytes Б"
                bytes < 1024 * 1024 -> "${formatDecimal(bytes / 1024.0, 1)} КБ"
                bytes < 1024 * 1024 * 1024 -> "${formatDecimal(bytes / (1024.0 * 1024), 1)} МБ"
                else -> "${formatDecimal(bytes / (1024.0 * 1024 * 1024), 2)} ГБ"
            }
        }

        private fun formatDecimal(value: Double, decimals: Int): String {
            val scale = when (decimals) {
                1 -> 10
                2 -> 100
                else -> 1
            }
            val rounded = (value * scale).roundToLong()
            val whole = rounded / scale
            val fraction = (rounded % scale).toString().padStart(decimals, '0')
            return "$whole.$fraction"
        }
    }
}
