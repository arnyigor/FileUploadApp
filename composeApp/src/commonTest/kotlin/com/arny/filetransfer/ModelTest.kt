package com.arny.filetransfer

import com.arny.filetransfer.core.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModelTest {
    @Test
    fun `ConnectedClient exposes address and active state`() {
        val activeClient = ConnectedClient(
            id = "192.168.1.20",
            host = "192.168.1.20",
            port = 45123,
            activeRequests = 1,
            lastSeenMillis = 0
        )
        val inactiveClient = activeClient.copy(activeRequests = 0, port = null)

        assertEquals("192.168.1.20:45123", activeClient.address)
        assertTrue(activeClient.isActive)
        assertTrue(activeClient.isConnected)
        assertEquals("192.168.1.20", inactiveClient.address)
        assertFalse(inactiveClient.isActive)
        assertFalse(inactiveClient.copy(status = ClientConnectionStatus.DISCONNECTED).isConnected)
    }

    @Test
    fun `NetworkAddress parse valid addresses`() {
        assertEquals(
            NetworkAddress("192.168.1.100", 8080),
            NetworkAddress.parse("192.168.1.100:8080")
        )
        assertEquals(
            NetworkAddress("localhost", 3000),
            NetworkAddress.parse("localhost:3000")
        )
        assertEquals(
            NetworkAddress("example.com", 443),
            NetworkAddress.parse("example.com:443")
        )
    }
    
    @Test
    fun `NetworkAddress parse invalid addresses`() {
        assertEquals(null, NetworkAddress.parse("invalid"))
        assertEquals(null, NetworkAddress.parse("192.168.1.100"))
        assertEquals(null, NetworkAddress.parse("192.168.1.100:70000"))
        assertEquals(null, NetworkAddress.parse("192.168.1.100:-1"))
        assertEquals(null, NetworkAddress.parse(""))
    }
    
    @Test
    fun `FileInfo formatFileSize`() {
        assertEquals("100 Б", FileInfo.formatFileSize(100))
        assertEquals("1.0 КБ", FileInfo.formatFileSize(1024))
        assertEquals("1.5 КБ", FileInfo.formatFileSize(1536))
        assertEquals("1.0 МБ", FileInfo.formatFileSize(1024 * 1024))
        assertEquals("1.5 МБ", FileInfo.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("1.00 ГБ", FileInfo.formatFileSize(1024 * 1024 * 1024))
    }
    
    @Test
    fun `TransferStatus isActive`() {
        assertFalse(TransferStatus.IDLE.isActive)
        assertTrue(TransferStatus.CONNECTING.isActive)
        assertTrue(TransferStatus.SENDING.isActive)
        assertTrue(TransferStatus.RECEIVING.isActive)
        assertFalse(TransferStatus.COMPLETED.isActive)
        assertFalse(TransferStatus.FAILED.isActive)
        assertFalse(TransferStatus.CANCELLED.isActive)
    }
    
    @Test
    fun `TransferStatus isFinished`() {
        assertFalse(TransferStatus.IDLE.isFinished)
        assertFalse(TransferStatus.CONNECTING.isFinished)
        assertFalse(TransferStatus.SENDING.isFinished)
        assertFalse(TransferStatus.RECEIVING.isFinished)
        assertTrue(TransferStatus.COMPLETED.isFinished)
        assertTrue(TransferStatus.FAILED.isFinished)
        assertTrue(TransferStatus.CANCELLED.isFinished)
    }
    
    @Test
    fun `Transfer model`() {
        val fileInfo = FileInfo(name = "test.pdf", size = 1024 * 1024)
        val transfer = Transfer(
            id = "123",
            fileInfo = fileInfo,
            direction = TransferDirection.OUTGOING,
            status = TransferStatus.SENDING,
            progress = 0.5f,
            bytesTransferred = 512 * 1024
        )
        
        assertEquals("123", transfer.id)
        assertEquals(fileInfo, transfer.fileInfo)
        assertTrue(transfer.direction.isOutgoing)
        assertFalse(transfer.direction.isIncoming)
        assertTrue(transfer.isActive)
        assertFalse(transfer.isCompleted)
        assertFalse(transfer.isFailed)
        assertFalse(transfer.isCancelled)
    }
    
    @Test
    fun `TransferDirection`() {
        assertTrue(TransferDirection.OUTGOING.isOutgoing)
        assertFalse(TransferDirection.OUTGOING.isIncoming)
        assertFalse(TransferDirection.INCOMING.isOutgoing)
        assertTrue(TransferDirection.INCOMING.isIncoming)
    }
    
    @Test
    fun `UserRole`() {
        assertTrue(UserRole.SERVER.isServer)
        assertFalse(UserRole.SERVER.isClient)
        assertFalse(UserRole.CLIENT.isServer)
        assertTrue(UserRole.CLIENT.isClient)
    }
    
    @Test
    fun `AppSettings default values`() {
        val settings = AppSettings.DEFAULT
        assertEquals(UserRole.CLIENT, settings.lastRole)
        assertEquals(null, settings.savedAddress)
        assertEquals(8080, settings.lastPort)
    }

    @Test
    fun `MainState localServerAddress combines ip and port`() {
        val state = com.arny.filetransfer.presentation.mvi.MainState(
            localIpAddress = "192.168.1.10",
            serverPort = 8080
        )

        assertEquals("192.168.1.10:8080", state.localServerAddress)
    }

    @Test
    fun `MainState localServerAddress is null without ip`() {
        val state = com.arny.filetransfer.presentation.mvi.MainState(
            localIpAddress = null,
            serverPort = 8080
        )

        assertEquals(null, state.localServerAddress)
    }
    
    @Test
    fun `Result sealed class`() {
        val success = Result.Success("data")
        val error = Result.Error("message")
        
        assertTrue(success.isSuccess)
        assertFalse(success.isError)
        assertFalse(success.isLoading)
        assertEquals("data", success.getOrNull())
        
        assertFalse(error.isSuccess)
        assertTrue(error.isError)
        assertFalse(error.isLoading)
        assertEquals("message", error.errorMessageOrNull())
    }
    
    @Test
    fun `TransferHistoryItem from Transfer`() {
        val transfer = Transfer(
            id = "test-id",
            fileInfo = FileInfo(name = "file.txt", size = 100),
            direction = TransferDirection.INCOMING,
            status = TransferStatus.COMPLETED,
            localUri = "/tmp/file.txt"
        )
        
        val historyItem = TransferHistoryItem.from(transfer)
        
        assertEquals("test-id", historyItem.id)
        assertEquals("file.txt", historyItem.fileName)
        assertEquals(100, historyItem.fileSize)
        assertEquals(TransferDirection.INCOMING, historyItem.direction)
        assertEquals(TransferStatus.COMPLETED, historyItem.status)
        assertEquals("/tmp/file.txt", historyItem.localUri)
        assertEquals("application/octet-stream", historyItem.mimeType)
        assertTrue(historyItem.canOpen)
        assertTrue(historyItem.canTryOpen)
        assertTrue(historyItem.canShowOpenAction)
    }

    @Test
    fun `TransferHistoryItem canOpen for incoming completed legacy entry without uri`() {
        val historyItem = TransferHistoryItem(
            id = "legacy-id",
            fileName = "old-file.txt",
            fileSize = 100,
            fileSizeFormatted = "100 Б",
            direction = TransferDirection.INCOMING,
            status = TransferStatus.COMPLETED,
            localUri = null,
            timestamp = 0
        )

        assertTrue(historyItem.canOpen)
        assertFalse(historyItem.canTryOpen)
        assertTrue(historyItem.canShowOpenAction)
    }

    @Test
    fun `TransferHistoryItem canOpen for outgoing completed entry with uri`() {
        val historyItem = TransferHistoryItem(
            id = "outgoing-id",
            fileName = "sent-file.txt",
            fileSize = 100,
            fileSizeFormatted = "100 Б",
            direction = TransferDirection.OUTGOING,
            status = TransferStatus.COMPLETED,
            localUri = "/tmp/sent-file.txt",
            timestamp = 0
        )

        assertTrue(historyItem.canOpen)
        assertTrue(historyItem.canTryOpen)
        assertTrue(historyItem.canShowOpenAction)
    }

    @Test
    fun `TransferHistoryItem cannotOpen for outgoing completed entry without uri`() {
        val historyItem = TransferHistoryItem(
            id = "outgoing-id",
            fileName = "sent-file.txt",
            fileSize = 100,
            fileSizeFormatted = "100 Б",
            direction = TransferDirection.OUTGOING,
            status = TransferStatus.COMPLETED,
            localUri = null,
            timestamp = 0
        )

        assertFalse(historyItem.canOpen)
        assertFalse(historyItem.canTryOpen)
        assertTrue(historyItem.canShowOpenAction)
    }

    @Test
    fun `TransferHistoryItem cannotOpen for failed entry with uri`() {
        val historyItem = TransferHistoryItem(
            id = "failed-id",
            fileName = "failed-file.txt",
            fileSize = 100,
            fileSizeFormatted = "100 Б",
            direction = TransferDirection.INCOMING,
            status = TransferStatus.FAILED,
            localUri = "/tmp/failed-file.txt",
            timestamp = 0
        )

        assertFalse(historyItem.canOpen)
        assertTrue(historyItem.canTryOpen)
        assertFalse(historyItem.canShowOpenAction)
    }

    @Test
    fun `TransferHistoryItem canTryOpen for android content uri`() {
        val historyItem = TransferHistoryItem(
            id = "android-content-id",
            fileName = "document.pdf",
            fileSize = 100,
            fileSizeFormatted = "100 Б",
            direction = TransferDirection.OUTGOING,
            status = TransferStatus.COMPLETED,
            localUri = "content://com.android.providers.downloads.documents/document/123",
            mimeType = "application/pdf",
            timestamp = 0
        )

        assertTrue(historyItem.canOpen)
        assertTrue(historyItem.canTryOpen)
        assertTrue(historyItem.canShowOpenAction)
    }
}
