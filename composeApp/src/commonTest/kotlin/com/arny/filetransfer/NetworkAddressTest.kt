package com.arny.filetransfer

import com.arny.filetransfer.core.model.NetworkAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit тесты для парсинга и валидации IP:PORT адресов
 */
class NetworkAddressTest {

    @Test
    fun `parse valid IPv4 address with port`() {
        val address = NetworkAddress.parse("192.168.1.100:8080")
        
        assertNotNull(address)
        assertEquals("192.168.1.100", address.host)
        assertEquals(8080, address.port)
        assertEquals("192.168.1.100:8080", address.fullAddress)
    }

    @Test
    fun `parse localhost with port`() {
        val address = NetworkAddress.parse("localhost:8080")
        
        assertNotNull(address)
        assertEquals("localhost", address.host)
        assertEquals(8080, address.port)
    }

    @Test
    fun `parse 127_0_0_1 with port`() {
        val address = NetworkAddress.parse("127.0.0.1:9090")
        
        assertNotNull(address)
        assertEquals("127.0.0.1", address.host)
        assertEquals(9090, address.port)
    }

    @Test
    fun `parse address with minimum port`() {
        val address = NetworkAddress.parse("192.168.1.1:1")
        
        assertNotNull(address)
        assertEquals(1, address.port)
    }

    @Test
    fun `parse address with maximum port`() {
        val address = NetworkAddress.parse("192.168.1.1:65535")
        
        assertNotNull(address)
        assertEquals(65535, address.port)
    }

    @Test
    fun `parse fails for invalid format without colon`() {
        val address = NetworkAddress.parse("192.168.1.100")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for invalid format without port`() {
        val address = NetworkAddress.parse("192.168.1.100:")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for invalid format without host`() {
        val address = NetworkAddress.parse(":8080")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for port zero`() {
        val address = NetworkAddress.parse("192.168.1.100:0")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for negative port`() {
        val address = NetworkAddress.parse("192.168.1.100:-1")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for port above 65535`() {
        val address = NetworkAddress.parse("192.168.1.100:65536")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for non-numeric port`() {
        val address = NetworkAddress.parse("192.168.1.100:abc")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for empty string`() {
        val address = NetworkAddress.parse("")
        
        assertNull(address)
    }

    @Test
    fun `parse fails for blank string`() {
        val address = NetworkAddress.parse("   ")
        
        assertNull(address)
    }

    @Test
    fun `parse trims whitespace`() {
        val address = NetworkAddress.parse("  192.168.1.100:8080  ")
        
        assertNotNull(address)
        assertEquals("192.168.1.100", address.host)
        assertEquals(8080, address.port)
    }

    @Test
    fun `parse fails for multiple colons`() {
        val address = NetworkAddress.parse("192.168.1.100:8080:9090")
        
        assertNull(address)
    }

    @Test
    fun `isValidAddress returns true for valid address`() {
        assertTrue(NetworkAddress.isValidAddress("192.168.1.100:8080"))
        assertTrue(NetworkAddress.isValidAddress("localhost:8080"))
        assertTrue(NetworkAddress.isValidAddress("10.0.0.1:1"))
        assertTrue(NetworkAddress.isValidAddress("255.255.255.255:65535"))
    }

    @Test
    fun `isValidAddress returns false for invalid address`() {
        assertFalse(NetworkAddress.isValidAddress(""))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100"))
        assertFalse(NetworkAddress.isValidAddress(":8080"))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100:"))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100:0"))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100:-1"))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100:65536"))
        assertFalse(NetworkAddress.isValidAddress("192.168.1.100:abc"))
    }

    @Test
    fun `constructor creates valid address`() {
        val address = NetworkAddress("192.168.1.100", 8080)
        
        assertEquals("192.168.1.100", address.host)
        assertEquals(8080, address.port)
        assertEquals("192.168.1.100:8080", address.fullAddress)
    }

    @Test
    fun `fullAddress property formats correctly`() {
        val address1 = NetworkAddress("192.168.1.100", 8080)
        assertEquals("192.168.1.100:8080", address1.fullAddress)
        
        val address2 = NetworkAddress("localhost", 9090)
        assertEquals("localhost:9090", address2.fullAddress)
    }

    @Test
    fun `parse handles IPv4 edge cases`() {
        // Valid edge cases
        assertNotNull(NetworkAddress.parse("0.0.0.0:8080"))
        assertNotNull(NetworkAddress.parse("255.255.255.255:8080"))
        
        // Note: We don't validate IPv4 format strictly, just parse host:port
        // So these will parse successfully even if IP is technically invalid
        assertNotNull(NetworkAddress.parse("999.999.999.999:8080"))
    }

    @Test
    fun `parse handles hostname formats`() {
        assertNotNull(NetworkAddress.parse("example.com:8080"))
        assertNotNull(NetworkAddress.parse("sub.example.com:8080"))
        assertNotNull(NetworkAddress.parse("my-server:8080"))
        assertNotNull(NetworkAddress.parse("server_name:8080"))
    }

    @Test
    fun `equality works correctly`() {
        val address1 = NetworkAddress("192.168.1.100", 8080)
        val address2 = NetworkAddress("192.168.1.100", 8080)
        val address3 = NetworkAddress("192.168.1.100", 9090)
        val address4 = NetworkAddress("192.168.1.101", 8080)
        
        assertEquals(address1, address2)
        assertTrue(address1 != address3)
        assertTrue(address1 != address4)
    }

    @Test
    fun `hashCode works correctly`() {
        val address1 = NetworkAddress("192.168.1.100", 8080)
        val address2 = NetworkAddress("192.168.1.100", 8080)
        
        assertEquals(address1.hashCode(), address2.hashCode())
    }
}
