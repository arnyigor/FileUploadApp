package com.arny.filetransfer

import com.arny.filetransfer.core.model.AppSettings
import com.arny.filetransfer.core.model.NetworkAddress
import com.arny.filetransfer.core.model.UserRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Unit тесты для AppSettings
 */
class AppSettingsTest {

    @Test
    fun `AppSettings default values`() {
        val settings = AppSettings()
        
        assertEquals(UserRole.CLIENT, settings.lastRole)
        assertNull(settings.savedAddress)
        assertEquals(8080, settings.lastPort)
    }

    @Test
    fun `AppSettings with custom values`() {
        val address = NetworkAddress("192.168.1.100", 9090)
        val settings = AppSettings(
            lastRole = UserRole.SERVER,
            savedAddress = address,
            lastPort = 9090
        )
        
        assertEquals(UserRole.SERVER, settings.lastRole)
        assertEquals(address, settings.savedAddress)
        assertEquals(9090, settings.lastPort)
    }

    @Test
    fun `AppSettings copy works correctly`() {
        val original = AppSettings(
            lastRole = UserRole.CLIENT,
            savedAddress = null,
            lastPort = 8080
        )
        
        val updated = original.copy(
            lastRole = UserRole.SERVER,
            savedAddress = NetworkAddress("192.168.1.100", 8080)
        )
        
        assertEquals(UserRole.SERVER, updated.lastRole)
        assertEquals("192.168.1.100", updated.savedAddress?.host)
        assertEquals(8080, updated.lastPort)
        
        // Original unchanged
        assertEquals(UserRole.CLIENT, original.lastRole)
        assertNull(original.savedAddress)
    }

    @Test
    fun `AppSettings equality works correctly`() {
        val address = NetworkAddress("192.168.1.100", 8080)
        
        val settings1 = AppSettings(
            lastRole = UserRole.CLIENT,
            savedAddress = address,
            lastPort = 8080
        )
        
        val settings2 = AppSettings(
            lastRole = UserRole.CLIENT,
            savedAddress = address,
            lastPort = 8080
        )
        
        assertEquals(settings1, settings2)
    }
}
