package com.arny.filetransfer.transfer

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arny.filetransfer.core.model.ChunkedTransferState
import com.arny.filetransfer.core.model.ChunkedTransferStatus
import com.arny.filetransfer.core.model.TransferDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Integration тесты для TransferStateRepository
 * Проверяет persistence состояния через DataStore
 */
@RunWith(AndroidJUnit4::class)
class TransferStateRepositoryTest {

    private lateinit var context: Context
    private lateinit var repository: TransferStateRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        repository = TransferStateRepositoryImpl(context)
        
        // Clean up before each test
        runBlocking {
            clearDataStore()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            clearDataStore()
        }
    }

    @Test
    fun saveTransferState_savesSuccessfully() = runBlocking {
        val state = createTestState(transferId = "test-1")
        
        repository.saveTransferState(state)
        
        val transfers = repository.getPendingTransfers().first()
        assertEquals(1, transfers.size)
        assertEquals("test-1", transfers[0].transferId)
    }

    @Test
    fun saveTransferState_updatesExistingTransfer() = runBlocking {
        val state1 = createTestState(transferId = "test-1", transferredBytes = 100L)
        val state2 = createTestState(transferId = "test-1", transferredBytes = 200L)
        
        repository.saveTransferState(state1)
        repository.saveTransferState(state2)
        
        val transfers = repository.getPendingTransfers().first()
        assertEquals(1, transfers.size)
        assertEquals(200L, transfers[0].transferredBytes)
    }

    @Test
    fun saveTransferState_savesMultipleTransfers() = runBlocking {
        val state1 = createTestState(transferId = "test-1")
        val state2 = createTestState(transferId = "test-2")
        val state3 = createTestState(transferId = "test-3")
        
        repository.saveTransferState(state1)
        repository.saveTransferState(state2)
        repository.saveTransferState(state3)
        
        val transfers = repository.getPendingTransfers().first()
        assertEquals(3, transfers.size)
    }

    @Test
    fun getTransfer_returnsCorrectTransfer() = runBlocking {
        val state = createTestState(transferId = "test-1", fileName = "file1.txt")
        repository.saveTransferState(state)
        
        val retrieved = repository.getTransfer("test-1")
        
        assertNotNull(retrieved)
        assertEquals("test-1", retrieved.transferId)
        assertEquals("file1.txt", retrieved.fileName)
    }

    @Test
    fun getTransfer_returnsNullForNonExistent() = runBlocking {
        val retrieved = repository.getTransfer("non-existent")
        
        assertNull(retrieved)
    }

    @Test
    fun updateTransferState_updatesCorrectly() = runBlocking {
        val state = createTestState(transferId = "test-1", transferredBytes = 100L)
        repository.saveTransferState(state)
        
        repository.updateTransferState("test-1") { 
            it.copy(transferredBytes = 500L, currentChunkIndex = 5)
        }
        
        val updated = repository.getTransfer("test-1")
        assertNotNull(updated)
        assertEquals(500L, updated.transferredBytes)
        assertEquals(5, updated.currentChunkIndex)
    }

    @Test
    fun updateTransferState_updatesLastUpdateAt() = runBlocking {
        val state = createTestState(transferId = "test-1")
        repository.saveTransferState(state)
        
        val originalTime = state.lastUpdateAt
        Thread.sleep(10) // Ensure time difference
        
        repository.updateTransferState("test-1") { 
            it.copy(transferredBytes = 100L)
        }
        
        val updated = repository.getTransfer("test-1")
        assertNotNull(updated)
        assertTrue(updated.lastUpdateAt > originalTime)
    }

    @Test
    fun removeTransfer_removesCorrectly() = runBlocking {
        val state1 = createTestState(transferId = "test-1")
        val state2 = createTestState(transferId = "test-2")
        
        repository.saveTransferState(state1)
        repository.saveTransferState(state2)
        
        repository.removeTransfer("test-1")
        
        val transfers = repository.getPendingTransfers().first()
        assertEquals(1, transfers.size)
        assertEquals("test-2", transfers[0].transferId)
    }

    @Test
    fun cleanupCompletedTransfers_removesTerminalStates() = runBlocking {
        val pending = createTestState(transferId = "pending", status = ChunkedTransferStatus.PENDING)
        val inProgress = createTestState(transferId = "progress", status = ChunkedTransferStatus.IN_PROGRESS)
        val completed = createTestState(transferId = "completed", status = ChunkedTransferStatus.COMPLETED)
        val failed = createTestState(transferId = "failed", status = ChunkedTransferStatus.FAILED)
        val cancelled = createTestState(transferId = "cancelled", status = ChunkedTransferStatus.CANCELLED)
        
        repository.saveTransferState(pending)
        repository.saveTransferState(inProgress)
        repository.saveTransferState(completed)
        repository.saveTransferState(failed)
        repository.saveTransferState(cancelled)
        
        repository.cleanupCompletedTransfers()
        
        val transfers = repository.getPendingTransfers().first()
        assertEquals(2, transfers.size)
        assertTrue(transfers.any { it.transferId == "pending" })
        assertTrue(transfers.any { it.transferId == "progress" })
    }

    @Test
    fun getPendingTransfers_returnsEmptyListInitially() = runBlocking {
        val transfers = repository.getPendingTransfers().first()
        
        assertTrue(transfers.isEmpty())
    }

    @Test
    fun transferState_persistsAllFields() = runBlocking {
        val state = ChunkedTransferState(
            transferId = "test-id",
            fileName = "test-file.pdf",
            fileUri = "content://test/file.pdf",
            mimeType = "application/pdf",
            totalSize = 1024L * 1024L,
            transferredBytes = 512L * 1024L,
            chunkSize = 256 * 1024,
            currentChunkIndex = 2,
            status = ChunkedTransferStatus.IN_PROGRESS,
            direction = TransferDirection.OUTGOING,
            serverAddress = "192.168.1.100",
            serverPort = 8080,
            errorMessage = null,
            checksum = "abc123",
            createdAt = 1000L,
            lastUpdateAt = 2000L
        )
        
        repository.saveTransferState(state)
        val retrieved = repository.getTransfer("test-id")
        
        assertNotNull(retrieved)
        assertEquals("test-id", retrieved.transferId)
        assertEquals("test-file.pdf", retrieved.fileName)
        assertEquals("content://test/file.pdf", retrieved.fileUri)
        assertEquals("application/pdf", retrieved.mimeType)
        assertEquals(1024L * 1024L, retrieved.totalSize)
        assertEquals(512L * 1024L, retrieved.transferredBytes)
        assertEquals(256 * 1024, retrieved.chunkSize)
        assertEquals(2, retrieved.currentChunkIndex)
        assertEquals(ChunkedTransferStatus.IN_PROGRESS, retrieved.status)
        assertEquals(TransferDirection.OUTGOING, retrieved.direction)
        assertEquals("192.168.1.100", retrieved.serverAddress)
        assertEquals(8080, retrieved.serverPort)
        assertEquals("abc123", retrieved.checksum)
    }

    @Test
    fun transferState_handlesSpecialCharacters() = runBlocking {
        val state = createTestState(
            transferId = "test-id",
            fileName = "файл с пробелами (1).txt",
            fileUri = "content://test/файл.txt"
        )
        
        repository.saveTransferState(state)
        val retrieved = repository.getTransfer("test-id")
        
        assertNotNull(retrieved)
        assertEquals("файл с пробелами (1).txt", retrieved.fileName)
    }

    @Test
    fun transferState_handlesErrorMessage() = runBlocking {
        val state = createTestState(
            transferId = "test-id",
            status = ChunkedTransferStatus.FAILED,
            errorMessage = "Network connection lost"
        )
        
        repository.saveTransferState(state)
        val retrieved = repository.getTransfer("test-id")
        
        assertNotNull(retrieved)
        assertEquals("Network connection lost", retrieved.errorMessage)
    }

    @Test
    fun transferState_handlesNullValues() = runBlocking {
        val state = createTestState(
            transferId = "test-id",
            errorMessage = null,
            checksum = null
        )
        
        repository.saveTransferState(state)
        val retrieved = repository.getTransfer("test-id")
        
        assertNotNull(retrieved)
        assertNull(retrieved.errorMessage)
        assertNull(retrieved.checksum)
    }

    // Helper functions
    private fun createTestState(
        transferId: String = "test-transfer",
        fileName: String = "test.txt",
        fileUri: String = "content://test.txt",
        mimeType: String = "text/plain",
        totalSize: Long = 1000L,
        transferredBytes: Long = 0L,
        chunkSize: Int = 512 * 1024,
        currentChunkIndex: Int = 0,
        status: ChunkedTransferStatus = ChunkedTransferStatus.PENDING,
        direction: TransferDirection = TransferDirection.OUTGOING,
        serverAddress: String = "192.168.1.100",
        serverPort: Int = 8080,
        errorMessage: String? = null,
        checksum: String? = null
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
            serverPort = serverPort,
            errorMessage = errorMessage,
            checksum = checksum
        )
    }

    private suspend fun clearDataStore() {
        context.dataStore.edit { it.clear() }
    }

    private val Context.dataStore by lazy {
        androidx.datastore.preferences.preferencesDataStore(name = "transfer_state").getValue(this, Context::dataStore)
    }
}
