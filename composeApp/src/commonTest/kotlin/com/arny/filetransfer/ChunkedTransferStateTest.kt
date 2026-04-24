package com.arny.filetransfer

import com.arny.filetransfer.core.model.ChunkedTransferState
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import com.arny.filetransfer.core.model.TransferDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit тесты для ChunkedTransferState
 */
class ChunkedTransferStateTest {

    @Test
    fun `progressPercent calculates correctly for zero bytes`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 0L
        )
        
        assertEquals(0f, state.progressPercent)
    }

    @Test
    fun `progressPercent calculates correctly for partial transfer`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 250L
        )
        
        assertEquals(25f, state.progressPercent)
    }

    @Test
    fun `progressPercent calculates correctly for complete transfer`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 1000L
        )
        
        assertEquals(100f, state.progressPercent)
    }

    @Test
    fun `progressPercent handles zero total size`() {
        val state = createTestState(
            totalSize = 0L,
            transferredBytes = 0L
        )
        
        assertEquals(0f, state.progressPercent)
    }

    @Test
    fun `remainingBytes calculates correctly`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 300L
        )
        
        assertEquals(700L, state.remainingBytes)
    }

    @Test
    fun `remainingBytes returns zero when complete`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 1000L
        )
        
        assertEquals(0L, state.remainingBytes)
    }

    @Test
    fun `remainingBytes never goes negative`() {
        val state = createTestState(
            totalSize = 1000L,
            transferredBytes = 1100L // Somehow transferred more than total
        )
        
        assertEquals(0L, state.remainingBytes)
    }

    @Test
    fun `totalChunks calculates correctly for exact division`() {
        val state = createTestState(
            totalSize = 1024L * 1024L, // 1MB
            chunkSize = 512 * 1024 // 512KB
        )
        
        assertEquals(2, state.totalChunks)
    }

    @Test
    fun `totalChunks calculates correctly with remainder`() {
        val state = createTestState(
            totalSize = 1000L,
            chunkSize = 300
        )
        
        // 1000 / 300 = 3.33... -> 4 chunks needed
        assertEquals(4, state.totalChunks)
    }

    @Test
    fun `totalChunks for small file`() {
        val state = createTestState(
            totalSize = 100L,
            chunkSize = 512 * 1024
        )
        
        assertEquals(1, state.totalChunks)
    }

    @Test
    fun `totalChunks for large file`() {
        val state = createTestState(
            totalSize = 2L * 1024L * 1024L * 1024L, // 2GB
            chunkSize = 512 * 1024 // 512KB
        )
        
        assertEquals(4096, state.totalChunks)
    }

    @Test
    fun `isResumable returns true for PAUSED status with progress`() {
        val state = createTestState(
            status = ChunkedTransferStatus.PAUSED,
            transferredBytes = 500L
        )
        
        assertTrue(state.isResumable)
    }

    @Test
    fun `isResumable returns true for IN_PROGRESS status with progress`() {
        val state = createTestState(
            status = ChunkedTransferStatus.IN_PROGRESS,
            transferredBytes = 500L
        )
        
        assertTrue(state.isResumable)
    }

    @Test
    fun `isResumable returns true for RESUMING status with progress`() {
        val state = createTestState(
            status = ChunkedTransferStatus.RESUMING,
            transferredBytes = 500L
        )
        
        assertTrue(state.isResumable)
    }

    @Test
    fun `isResumable returns false for PAUSED status without progress`() {
        val state = createTestState(
            status = ChunkedTransferStatus.PAUSED,
            transferredBytes = 0L
        )
        
        assertFalse(state.isResumable)
    }

    @Test
    fun `isResumable returns false for COMPLETED status`() {
        val state = createTestState(
            status = ChunkedTransferStatus.COMPLETED,
            transferredBytes = 1000L
        )
        
        assertFalse(state.isResumable)
    }

    @Test
    fun `isResumable returns false for FAILED status`() {
        val state = createTestState(
            status = ChunkedTransferStatus.FAILED,
            transferredBytes = 500L
        )
        
        assertFalse(state.isResumable)
    }

    @Test
    fun `isResumable returns false for CANCELLED status`() {
        val state = createTestState(
            status = ChunkedTransferStatus.CANCELLED,
            transferredBytes = 500L
        )
        
        assertFalse(state.isResumable)
    }

    @Test
    fun `isResumable returns false for PENDING status`() {
        val state = createTestState(
            status = ChunkedTransferStatus.PENDING,
            transferredBytes = 0L
        )
        
        assertFalse(state.isResumable)
    }

    @Test
    fun `default values are set correctly`() {
        val state = ChunkedTransferState(
            transferId = "test-id",
            fileName = "test.txt",
            fileUri = "file://test.txt",
            mimeType = "text/plain",
            totalSize = 1000L
        )
        
        assertEquals(0L, state.transferredBytes)
        assertEquals(ChunkedTransferState.DEFAULT_CHUNK_SIZE, state.chunkSize)
        assertEquals(0, state.currentChunkIndex)
        assertEquals(ChunkedTransferStatus.PENDING, state.status)
        assertEquals(TransferDirection.OUTGOING, state.direction)
        assertEquals("", state.serverAddress)
        assertEquals(0, state.serverPort)
        assertEquals(null, state.errorMessage)
        assertEquals(null, state.checksum)
    }

    @Test
    fun `copy with updated values works correctly`() {
        val original = createTestState(
            transferredBytes = 500L,
            currentChunkIndex = 1,
            status = ChunkedTransferStatus.IN_PROGRESS
        )
        
        val updated = original.copy(
            transferredBytes = 1000L,
            currentChunkIndex = 2,
            status = ChunkedTransferStatus.COMPLETED
        )
        
        assertEquals(1000L, updated.transferredBytes)
        assertEquals(2, updated.currentChunkIndex)
        assertEquals(ChunkedTransferStatus.COMPLETED, updated.status)
        
        // Original unchanged
        assertEquals(500L, original.transferredBytes)
        assertEquals(1, original.currentChunkIndex)
        assertEquals(ChunkedTransferStatus.IN_PROGRESS, original.status)
    }

    @Test
    fun `chunk size constants are valid`() {
        assertTrue(ChunkedTransferState.DEFAULT_CHUNK_SIZE == 512 * 1024)
        assertTrue(ChunkedTransferState.MIN_CHUNK_SIZE == 64 * 1024)
        assertTrue(ChunkedTransferState.MAX_CHUNK_SIZE == 2 * 1024 * 1024)
        
        // Validate relationships
        assertTrue(ChunkedTransferState.MIN_CHUNK_SIZE < ChunkedTransferState.DEFAULT_CHUNK_SIZE)
        assertTrue(ChunkedTransferState.DEFAULT_CHUNK_SIZE < ChunkedTransferState.MAX_CHUNK_SIZE)
    }

    @Test
    fun `progressPercent handles large files correctly`() {
        val state = createTestState(
            totalSize = 2L * 1024L * 1024L * 1024L, // 2GB
            transferredBytes = 1L * 1024L * 1024L * 1024L // 1GB
        )
        
        assertEquals(50f, state.progressPercent)
    }

    @Test
    fun `currentChunkIndex tracks progress correctly`() {
        val state = createTestState(
            totalSize = 1000L,
            chunkSize = 100,
            currentChunkIndex = 5
        )
        
        assertEquals(5, state.currentChunkIndex)
        assertEquals(10, state.totalChunks)
    }

    // Helper function
    private fun createTestState(
        transferId: String = "test-transfer-id",
        fileName: String = "test-file.txt",
        fileUri: String = "file://test-file.txt",
        mimeType: String = "text/plain",
        totalSize: Long = 1000L,
        transferredBytes: Long = 0L,
        chunkSize: Int = 512 * 1024,
        currentChunkIndex: Int = 0,
        status: ChunkedTransferStatus = ChunkedTransferStatus.PENDING,
        direction: TransferDirection = TransferDirection.OUTGOING,
        serverAddress: String = "192.168.1.100",
        serverPort: Int = 8080
    ): ChunkedTransferState {
        return ChunkedTransferState(
            transferId = transferId,
            fileName = fileName,
            fileUri = fileUri,
            mimeType = mimeType,
            totalSize = totalSize,
            transferredBytes = transferredBytes,
            chunkSize = chunkSize,
            currentChunkIndex = currentChunkIndex,
            status = status,
            direction = direction,
            serverAddress = serverAddress,
            serverPort = serverPort
        )
    }
}
