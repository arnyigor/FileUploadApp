package com.arny.filetransfer

import com.arny.filetransfer.core.model.UserRole
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Unit тесты для UserRole
 */
class UserRoleTest {

    @Test
    fun `UserRole has CLIENT and SERVER values`() {
        val roles = UserRole.values()
        
        assertEquals(2, roles.size)
        assertEquals(UserRole.SERVER, roles[0])
        assertEquals(UserRole.CLIENT, roles[1])
    }

    @Test
    fun `UserRole valueOf works correctly`() {
        assertEquals(UserRole.CLIENT, UserRole.valueOf("CLIENT"))
        assertEquals(UserRole.SERVER, UserRole.valueOf("SERVER"))
    }

    @Test
    fun `UserRole name property works correctly`() {
        assertEquals("CLIENT", UserRole.CLIENT.name)
        assertEquals("SERVER", UserRole.SERVER.name)
    }

    @Test
    fun `UserRole can be used in when expression`() {
        val clientResult = when (UserRole.CLIENT) {
            UserRole.CLIENT -> "client"
            UserRole.SERVER -> "server"
        }
        
        val serverResult = when (UserRole.SERVER) {
            UserRole.CLIENT -> "client"
            UserRole.SERVER -> "server"
        }
        
        assertEquals("client", clientResult)
        assertEquals("server", serverResult)
    }

    @Test
    fun `UserRole equality works correctly`() {
        assertEquals(UserRole.CLIENT, UserRole.CLIENT)
        assertEquals(UserRole.SERVER, UserRole.SERVER)
    }
}
