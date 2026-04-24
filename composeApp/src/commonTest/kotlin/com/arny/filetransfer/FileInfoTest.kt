package com.arny.filetransfer

import com.arny.filetransfer.core.model.FileInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Unit тесты для FileInfo
 */
class FileInfoTest {

    @Test
    fun `FileInfo creates with valid data`() {
        val fileInfo = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertEquals("test.txt", fileInfo.name)
        assertEquals(1024L, fileInfo.size)
        assertEquals("text/plain", fileInfo.mimeType)
    }

    @Test
    fun `FileInfo with checksum`() {
        val fileInfo = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain",
            checksum = "abc123def456"
        )
        
        assertEquals("abc123def456", fileInfo.checksum)
    }

    @Test
    fun `FileInfo handles zero size`() {
        val fileInfo = FileInfo(
            name = "empty.txt",
            size = 0L,
            mimeType = "text/plain"
        )
        
        assertEquals(0L, fileInfo.size)
    }

    @Test
    fun `FileInfo handles large file size`() {
        val twoGB = 2L * 1024L * 1024L * 1024L
        val fileInfo = FileInfo(
            name = "large-file.bin",
            size = twoGB,
            mimeType = "application/octet-stream"
        )
        
        assertEquals(twoGB, fileInfo.size)
    }

    @Test
    fun `FileInfo handles various MIME types`() {
        val mimeTypes = listOf(
            "text/plain",
            "image/jpeg",
            "video/mp4",
            "application/pdf",
            "application/zip",
            "application/octet-stream"
        )
        
        mimeTypes.forEach { mimeType ->
            val fileInfo = FileInfo(
                name = "test-file",
                size = 1000L,
                mimeType = mimeType
            )
            assertEquals(mimeType, fileInfo.mimeType)
        }
    }

    @Test
    fun `FileInfo handles various file extensions`() {
        val files = listOf(
            "document.txt",
            "image.jpg",
            "video.mp4",
            "archive.zip",
            "data.json",
            "file.with.multiple.dots.txt",
            "no-extension"
        )
        
        files.forEach { fileName ->
            val fileInfo = FileInfo(
                name = fileName,
                size = 1000L,
                mimeType = "application/octet-stream"
            )
            assertEquals(fileName, fileInfo.name)
        }
    }

    @Test
    fun `FileInfo equality works correctly`() {
        val fileInfo1 = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        val fileInfo2 = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertEquals(fileInfo1, fileInfo2)
    }

    @Test
    fun `FileInfo with different names are not equal`() {
        val fileInfo1 = FileInfo(
            name = "test1.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        val fileInfo2 = FileInfo(
            name = "test2.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertTrue(fileInfo1 != fileInfo2)
    }

    @Test
    fun `FileInfo with different sizes are not equal`() {
        val fileInfo1 = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        val fileInfo2 = FileInfo(
            name = "test.txt",
            size = 2048L,
            mimeType = "text/plain"
        )
        
        assertTrue(fileInfo1 != fileInfo2)
    }

    @Test
    fun `FileInfo copy works correctly`() {
        val original = FileInfo(
            name = "test.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        val copy = original.copy(size = 2048L)
        
        assertEquals("test.txt", copy.name)
        assertEquals(2048L, copy.size)
        assertEquals("text/plain", copy.mimeType)
        
        // Original unchanged
        assertEquals(1024L, original.size)
    }

    @Test
    fun `FileInfo handles Unicode filenames`() {
        val fileInfo = FileInfo(
            name = "файл_тест_文件.txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertEquals("файл_тест_文件.txt", fileInfo.name)
    }

    @Test
    fun `FileInfo handles special characters in filename`() {
        val fileInfo = FileInfo(
            name = "file (1) [copy].txt",
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertEquals("file (1) [copy].txt", fileInfo.name)
    }

    @Test
    fun `FileInfo handles long filenames`() {
        val longName = "a".repeat(255) + ".txt"
        val fileInfo = FileInfo(
            name = longName,
            size = 1024L,
            mimeType = "text/plain"
        )
        
        assertEquals(longName, fileInfo.name)
    }

    @Test
    fun `FileInfo size boundaries`() {
        // Test various size boundaries
        val sizes = listOf(
            0L,                                    // Empty file
            1L,                                    // 1 byte
            1024L,                                 // 1 KB
            1024L * 1024L,                         // 1 MB
            100L * 1024L * 1024L,                  // 100 MB
            1024L * 1024L * 1024L,                 // 1 GB
            2L * 1024L * 1024L * 1024L,            // 2 GB
            Long.MAX_VALUE                         // Maximum
        )
        
        sizes.forEach { size ->
            val fileInfo = FileInfo(
                name = "test.bin",
                size = size,
                mimeType = "application/octet-stream"
            )
            assertEquals(size, fileInfo.size)
        }
    }
}
