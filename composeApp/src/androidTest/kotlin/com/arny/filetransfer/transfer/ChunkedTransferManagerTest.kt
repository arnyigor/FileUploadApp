package com.arny.filetransfer.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.domain.model.FileToTransfer
import com.arny.filetransfer.platform.AndroidFileContentReader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Integration тесты для ChunkedTransferManager
 * Проверяет orchestration, progress tracking, pause/resume/cancel
 */
@RunWith(AndroidJUnit4::class)
class ChunkedTransferManagerTest {

    private lateinit var context: Context
    private lateinit var fileContentReader: AndroidFileContentReader
    private lateinit var transferStateRepository: TransferStateRepository
    private lateinit var chunkedTransferManager: ChunkedTransferManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        fileContentReader = AndroidFileContentReader(context)
        transferStateRepository = TransferStateRepositoryImpl(context)
        chunkedTransferManager = ChunkedTransferManager(
            context = context,
            fileContentReader = fileContentReader,
            transferStateRepository = transferStateRepository
        )
        
        // Clean up before each test
        runBlocking {
            clearRepository()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            clearRepository()
        }
        chunkedTransferManager.release()
    }

    @Test
    fun activeTransfers_initiallyEmpty() = runBlocking {
        val transfers = chunkedTransferManager.activeTransfers.first()
        
        assertTrue(transfers.isEmpty())
    }

    @Test
    fun getPendingTransfersFlow_returnsEmptyInitially() = runBlocking {
        val pending = chunkedTransferManager.getPendingTransfersFlow().first()
        
        assertTrue(pending.isEmpty())
    }

    @Test
    fun pauseTransfer_updatesStateCorrectly() = runBlocking {
        // Create a test transfer state
        val testState = createTestTransferState(
            transferId = "test-pause",
            status = ChunkedTransferStatus.IN_PROGRESS
        )
        transferStateRepository.saveTransferState(testState)
        
        // Pause the transfer
        chunkedTransferManager.pauseTransfer("test-pause")
        
        // Wait a bit for state update
        kotlinx.coroutines.delay(100)
        
        // Verify state was updated to PAUSED
        val updatedState = transferStateRepository.getTransfer("test-pause")
        assertNotNull(updatedState)
        assertEquals(ChunkedTransferStatus.PAUSED, updatedState.status)
    }

    @Test
    fun cancelTransfer_removesFromRepository() = runBlocking {
        // Create a test transfer state
        val testState = createTestTransferState(
            transferId = "test-cancel",
            status = ChunkedTransferStatus.IN_PROGRESS
        )
        transferStateRepository.saveTransferState(testState)
        
        // Cancel the transfer
        chunkedTransferManager.cancelTransfer("test-cancel")
        
        // Wait a bit for removal
        kotlinx.coroutines.delay(100)
        
        // Verify state was removed
        val removedState = transferStateRepository.getTransfer("test-cancel")
        assertTrue(removedState == null)
    }

    @Test
    fun cleanupTransfers_removesCompletedTransfers() = runBlocking {
        // Create completed and pending transfers
        val completed = createTestTransferState(
            transferId = "completed",
            status = ChunkedTransferStatus.COMPLETED
        )
        val pending = createTestTransferState(
            transferId = "pending",
            status = ChunkedTransferStatus.PENDING
        )
        
        transferStateRepository.saveTransferState(completed)
        transferStateRepository.saveTransferState(pending)
        
        // Cleanup
        chunkedTransferManager.cleanupTransfers()
        
        // Verify only pending remains
        val transfers = transferStateRepository.getPendingTransfers().first()
        assertEquals(1, transfers.size)
        assertEquals("pending", transfers[0].transferId)
    }

    @Test
    fun resumeAllPendingTransfers_handlesEmptyList() = runBlocking {
        // Should not crash with empty list
        chunkedTransferManager.resumeAllPendingTransfers()
        
        assertTrue(true)
    }

    @Test
    fun transferProgress_emitsCorrectData() = runBlocking {
        // This test verifies the TransferProgress data class structure
        val progress = TransferProgress(
            transferId = "test-id",
            fileName = "test.txt",
            status = ChunkedTransferStatus.IN_PROGRESS,
            bytesTransferred = 512L,
            totalBytes = 1024L,
            progress = 0.5f,
            currentChunk = 1,
            totalChunks = 2,
            error = null
        )
        
        assertEquals("test-id", progress.transferId)
        assertEquals("test.txt", progress.fileName)
        assertEquals(ChunkedTransferStatus.IN_PROGRESS, progress.status)
        assertEquals(512L, progress.bytesTransferred)
        assertEquals(1024L, progress.totalBytes)
        assertEquals(0.5f, progress.progress)
        assertEquals(50, progress.progressPercent)
        assertEquals(1, progress.currentChunk)
        assertEquals(2, progress.totalChunks)
    }

    @Test
    fun transferProgress_calculatesPercentCorrectly() {
        val testCases = listOf(
            Triple(0L, 1000L, 0),
            Triple(250L, 1000L, 25),
            Triple(500L, 1000L, 50),
            Triple(750L, 1000L, 75),
            Triple(1000L, 1000L, 100)
        )
        
        testCases.forEach { (transferred, total, expectedPercent) ->
            val progress = TransferProgress(
                transferId = "test",
                fileName = "test.txt",
                status = ChunkedTransferStatus.IN_PROGRESS,
                bytesTransferred = transferred,
                totalBytes = total,
                progress = transferred.toFloat() / total
            )
            
            assertEquals(expectedPercent, progress.progressPercent)
        }
    }

    @Test
    fun chunkedTransferJob_containsCorrectData() {
        val job = kotlinx.coroutines.Job()
        val transferJob = ChunkedTransferManager.ChunkedTransferJob(
            transferId = "test-job",
            job = job
        )
        
        assertEquals("test-job", transferJob.transferId)
        assertEquals(job, transferJob.job)
    }

    // Helper functions
    private fun createTestTransferState(
        transferId: String,
        fileName: String = "test.txt",
        fileUri: String = "content://test.txt",
        totalSize: Long = 1024L,
        transferredBytes: Long = 0L,
        status: ChunkedTransferStatus = ChunkedTransferStatus.PENDING
    ) = com.arny.filetransfer.core.model.ChunkedTransferState(
        transferId = transferId,
        fileName = fileName,
        fileUri = fileUri,
        mimeType = "text/plain",
        totalSize = totalSize,
        transferredBytes = transferredBytes,
        status = status,
        serverAddress = "192.168.1.100",
        serverPort = 8080
    )

    private suspend fun clearRepository() {
        val transfers = transferStateRepository.getPendingTransfers().first()
        transfers.forEach { transfer ->
            transferStateRepository.removeTransfer(transfer.transferId)
        }
    }
}
