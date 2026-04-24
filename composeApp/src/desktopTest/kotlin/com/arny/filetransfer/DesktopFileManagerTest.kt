package com.arny.filetransfer

import com.arny.filetransfer.platform.DesktopFileManager
import com.arny.filetransfer.platform.DesktopHistoryFileChecker
import com.arny.filetransfer.platform.DesktopHistoryFileDeleter
import com.arny.filetransfer.core.model.FileAvailability
import com.arny.filetransfer.core.model.TransferDirection
import com.arny.filetransfer.core.model.TransferHistoryItem
import com.arny.filetransfer.core.model.TransferStatus
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopFileManagerTest {

    @Test
    fun `resolveFolderToOpen returns parent folder for file path`() {
        val directory = Files.createTempDirectory("filetransfer-folder-open").toFile()
        val file = File(directory, "received.txt").apply { writeText("test") }

        try {
            assertEquals(directory.absoluteFile, DesktopFileManager().resolveFolderToOpen(file.absolutePath).absoluteFile)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `resolveFolderToOpen returns downloads folder when path is missing`() {
        val manager = DesktopFileManager()

        assertEquals(File(manager.getDownloadsPath()).absoluteFile, manager.resolveFolderToOpen(null).absoluteFile)
    }

    @Test
    fun `history checker detects existing file by local uri`() {
        val directory = Files.createTempDirectory("filetransfer-history-existing").toFile()
        val file = File(directory, "received.txt").apply { writeText("test") }
        val item = historyItem(localUri = file.absolutePath)

        try {
            assertEquals(FileAvailability.EXISTS, DesktopHistoryFileChecker(DesktopFileManager()).check(item))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `history checker detects missing file by local uri`() {
        val item = historyItem(localUri = "Z:\\missing\\filetransfer\\received.txt")

        assertEquals(FileAvailability.MISSING, DesktopHistoryFileChecker(DesktopFileManager()).check(item))
    }

    @Test
    fun `history deleter deletes existing file by local uri`() {
        val directory = Files.createTempDirectory("filetransfer-history-delete").toFile()
        val file = File(directory, "received.txt").apply { writeText("test") }
        val item = historyItem(localUri = file.absolutePath)

        try {
            assertTrue(DesktopHistoryFileDeleter(DesktopFileManager()).delete(item))
            assertFalse(file.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun historyItem(localUri: String?): TransferHistoryItem {
        return TransferHistoryItem(
            id = "history-id",
            fileName = "received.txt",
            fileSize = 4,
            fileSizeFormatted = "4 Б",
            direction = TransferDirection.INCOMING,
            status = TransferStatus.COMPLETED,
            localUri = localUri,
            timestamp = 0
        )
    }
}
