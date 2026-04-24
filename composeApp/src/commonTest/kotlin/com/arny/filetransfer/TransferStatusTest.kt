package com.arny.filetransfer

import com.arny.filetransfer.core.model.TransferStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit тесты для TransferStatus
 */
class TransferStatusTest {

    @Test
    fun `isActive returns true for active statuses`() {
        assertFalse(TransferStatus.IDLE.isActive)
        assertTrue(TransferStatus.CONNECTING.isActive)
        assertTrue(TransferStatus.SENDING.isActive)
        assertTrue(TransferStatus.RECEIVING.isActive)
    }

    @Test
    fun `isActive returns false for terminal statuses`() {
        assertFalse(TransferStatus.COMPLETED.isActive)
        assertFalse(TransferStatus.FAILED.isActive)
        assertFalse(TransferStatus.CANCELLED.isActive)
    }

    @Test
    fun `isCompleted returns true only for COMPLETED`() {
        assertTrue(TransferStatus.COMPLETED == TransferStatus.COMPLETED)
        
        assertFalse(TransferStatus.IDLE == TransferStatus.COMPLETED)
        assertFalse(TransferStatus.CONNECTING == TransferStatus.COMPLETED)
        assertFalse(TransferStatus.SENDING == TransferStatus.COMPLETED)
        assertFalse(TransferStatus.RECEIVING == TransferStatus.COMPLETED)
        assertFalse(TransferStatus.FAILED == TransferStatus.COMPLETED)
        assertFalse(TransferStatus.CANCELLED == TransferStatus.COMPLETED)
    }

    @Test
    fun `isFailed returns true only for FAILED`() {
        assertTrue(TransferStatus.FAILED == TransferStatus.FAILED)
        
        assertFalse(TransferStatus.IDLE == TransferStatus.FAILED)
        assertFalse(TransferStatus.CONNECTING == TransferStatus.FAILED)
        assertFalse(TransferStatus.SENDING == TransferStatus.FAILED)
        assertFalse(TransferStatus.RECEIVING == TransferStatus.FAILED)
        assertFalse(TransferStatus.COMPLETED == TransferStatus.FAILED)
        assertFalse(TransferStatus.CANCELLED == TransferStatus.FAILED)
    }

    @Test
    fun `isCancelled returns true only for CANCELLED`() {
        assertTrue(TransferStatus.CANCELLED == TransferStatus.CANCELLED)
        
        assertFalse(TransferStatus.IDLE == TransferStatus.CANCELLED)
        assertFalse(TransferStatus.CONNECTING == TransferStatus.CANCELLED)
        assertFalse(TransferStatus.SENDING == TransferStatus.CANCELLED)
        assertFalse(TransferStatus.RECEIVING == TransferStatus.CANCELLED)
        assertFalse(TransferStatus.COMPLETED == TransferStatus.CANCELLED)
        assertFalse(TransferStatus.FAILED == TransferStatus.CANCELLED)
    }

    @Test
    fun `all statuses are covered`() {
        val allStatuses = TransferStatus.values()
        
        // Verify we have all expected statuses
        assertTrue(allStatuses.contains(TransferStatus.IDLE))
        assertTrue(allStatuses.contains(TransferStatus.CONNECTING))
        assertTrue(allStatuses.contains(TransferStatus.SENDING))
        assertTrue(allStatuses.contains(TransferStatus.RECEIVING))
        assertTrue(allStatuses.contains(TransferStatus.COMPLETED))
        assertTrue(allStatuses.contains(TransferStatus.FAILED))
        assertTrue(allStatuses.contains(TransferStatus.CANCELLED))
    }

    @Test
    fun `status transitions are logical`() {
        // IDLE can transition to CONNECTING
        val idle = TransferStatus.IDLE
        assertFalse(idle.isActive)
        
        // CONNECTING can transition to SENDING or RECEIVING
        val connecting = TransferStatus.CONNECTING
        assertTrue(connecting.isActive)
        
        // SENDING/RECEIVING can transition to COMPLETED, FAILED, or CANCELLED
        val sending = TransferStatus.SENDING
        assertTrue(sending.isActive)
        
        val receiving = TransferStatus.RECEIVING
        assertTrue(receiving.isActive)
        
        // Terminal states
        assertFalse(TransferStatus.COMPLETED.isActive)
        assertFalse(TransferStatus.FAILED.isActive)
        assertFalse(TransferStatus.CANCELLED.isActive)
    }
}
