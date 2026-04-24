package com.arny.filetransfer

import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.Result
import com.arny.filetransfer.core.model.TransferStatus
import com.arny.filetransfer.core.model.TransferDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreTest {
    
    @Test
    fun `test address parsing - valid cases`() {
        val validAddresses = listOf(
            "192.168.1.1:8080",
            "10.0.0.1:3000",
            "localhost:8080",
            "127.0.0.1:9000",
            "192.168.0.255:65535",
            "example.com:80",
            "my-server.local:3000"
        )
        
        for (addr in validAddresses) {
            val parsed = NetworkAddress.parse(addr)
            assertTrue(parsed != null, "Failed to parse: $addr")
        }
    }
    
    @Test
    fun `test address parsing - invalid cases`() {
        val invalidAddresses = listOf(
            "192.168.1.1",      // no port
            "192.168.1.1:",     // empty port
            ":8080",            // no host
            "192.168.1.1:abc",  // non-numeric port
            "192.168.1.1:0",    // port out of range
            "192.168.1.1:70000" // port too high
        )
        
        for (addr in invalidAddresses) {
            val parsed = NetworkAddress.parse(addr)
            assertTrue(parsed == null, "Should not parse: $addr")
        }
    }
    
    @Test
    fun `test NetworkAddress properties`() {
        val addr = NetworkAddress("192.168.1.100", 8080)
        assertEquals("192.168.1.100:8080", addr.fullAddress)
        assertEquals("192.168.1.100", addr.host)
        assertEquals(8080, addr.port)
    }
    
    @Test
    fun `test Result map transformation`() {
        val success = Result.Success(10)
        val result = success.map { it * 2 }
        
        assertTrue(result is Result.Success)
        assertEquals(20, (result as Result.Success).data)
    }
    
    @Test
    fun `test Result onSuccess callback`() {
        var called = false
        val success = Result.Success(10)
        success.onSuccess { called = true }
        assertTrue(called)
        
        called = false
        val error = Result.Error("test")
        error.onSuccess { called = true }
        assertFalse(called)
    }
    
    @Test
    fun `test TransferStatus transitions`() {
        val idle = TransferStatus.IDLE
        assertFalse(idle.isActive)
        assertFalse(idle.isFinished)
        
        val sending = TransferStatus.SENDING
        assertTrue(sending.isActive)
        assertFalse(sending.isFinished)
        
        val completed = TransferStatus.COMPLETED
        assertFalse(completed.isActive)
        assertTrue(completed.isFinished)
    }
    
    @Test
    fun `test TransferDirection`() {
        val outgoing = TransferDirection.OUTGOING
        assertTrue(outgoing.isOutgoing)
        assertFalse(outgoing.isIncoming)
        
        val incoming = TransferDirection.INCOMING
        assertFalse(incoming.isOutgoing)
        assertTrue(incoming.isIncoming)
    }
}
