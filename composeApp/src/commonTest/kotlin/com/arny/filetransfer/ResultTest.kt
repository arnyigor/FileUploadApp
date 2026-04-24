package com.arny.filetransfer

import com.arny.filetransfer.core.model.Result
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit тесты для Result sealed class
 */
class ResultTest {

    @Test
    fun `Result Success contains value`() {
        val result = Result.Success("test-value")
        
        assertTrue(result is Result.Success)
        assertEquals("test-value", result.data)
    }

    @Test
    fun `Result Error contains message`() {
        val result = Result.Error("error-message")
        
        assertTrue(result is Result.Error)
        assertEquals("error-message", result.message)
        assertNull(result.cause)
    }

    @Test
    fun `Result Error contains exception`() {
        val exception = RuntimeException("test exception")
        val result = Result.Error("error-message", exception)
        
        assertTrue(result is Result.Error)
        assertEquals("error-message", result.message)
        assertEquals(exception, result.cause)
    }

    @Test
    fun `Result Loading has no data`() {
        val result = Result.Loading
        
        assertTrue(result is Result.Loading)
    }

    @Test
    fun `getOrNull returns data for Success`() {
        val result = Result.Success(42)
        
        assertEquals(42, result.getOrNull())
    }

    @Test
    fun `getOrNull returns null for Error`() {
        val result = Result.Error("error")
        
        assertNull(result.getOrNull())
    }

    @Test
    fun `getOrNull returns null for Loading`() {
        val result = Result.Loading
        
        assertNull(result.getOrNull())
    }

    @Test
    fun `isSuccess returns true only for Success`() {
        assertTrue(Result.Success(1).isSuccess)
        assertFalse(Result.Error("error").isSuccess)
        assertFalse(Result.Loading.isSuccess)
    }

    @Test
    fun `isError returns true only for Error`() {
        assertTrue(Result.Error("error").isError)
        assertFalse(Result.Success(1).isError)
        assertFalse(Result.Loading.isError)
    }

    @Test
    fun `isLoading returns true only for Loading`() {
        assertTrue(Result.Loading.isLoading)
        assertFalse(Result.Success(1).isLoading)
        assertFalse(Result.Error("error").isLoading)
    }

    @Test
    fun `onSuccess executes only for Success`() {
        var executed = false
        var value: Int? = null
        
        Result.Success(42).onSuccess { 
            executed = true
            value = it
        }
        
        assertTrue(executed)
        assertEquals(42, value)
    }

    @Test
    fun `onSuccess does not execute for Error`() {
        var executed = false
        
        Result.Error("error").onSuccess { 
            executed = true
        }
        
        assertFalse(executed)
    }

    @Test
    fun `onSuccess does not execute for Loading`() {
        var executed = false
        
        Result.Loading.onSuccess { 
            executed = true
        }
        
        assertFalse(executed)
    }

    @Test
    fun `onError executes only for Error`() {
        var executed = false
        var message: String? = null
        var exception: Throwable? = null
        
        val testException = RuntimeException("test")
        Result.Error("error-msg", testException).onError { msg, ex ->
            executed = true
            message = msg
            exception = ex
        }
        
        assertTrue(executed)
        assertEquals("error-msg", message)
        assertEquals(testException, exception)
    }

    @Test
    fun `onError does not execute for Success`() {
        var executed = false
        
        Result.Success(42).onError { _, _ ->
            executed = true
        }
        
        assertFalse(executed)
    }

    @Test
    fun `onError does not execute for Loading`() {
        var executed = false
        
        Result.Loading.onError { _, _ ->
            executed = true
        }
        
        assertFalse(executed)
    }

    @Test
    fun `Result can be chained with onSuccess and onError`() {
        var successExecuted = false
        var errorExecuted = false
        
        Result.Success(42)
            .onSuccess { successExecuted = true }
            .onError { _, _ -> errorExecuted = true }
        
        assertTrue(successExecuted)
        assertFalse(errorExecuted)
    }

    @Test
    fun `Result Error can be chained`() {
        var successExecuted = false
        var errorExecuted = false
        
        Result.Error("error")
            .onSuccess { successExecuted = true }
            .onError { _, _ -> errorExecuted = true }
        
        assertFalse(successExecuted)
        assertTrue(errorExecuted)
    }

    @Test
    fun `Result works with different types`() {
        val stringResult = Result.Success("text")
        val intResult = Result.Success(123)
        val boolResult = Result.Success(true)
        val listResult = Result.Success(listOf(1, 2, 3))
        
        assertEquals("text", stringResult.getOrNull())
        assertEquals(123, intResult.getOrNull())
        assertEquals(true, boolResult.getOrNull())
        assertEquals(listOf(1, 2, 3), listResult.getOrNull())
    }

    @Test
    fun `Result Error with null exception`() {
        val result = Result.Error("error", null)
        
        assertEquals("error", result.message)
        assertNull(result.cause)
    }

    @Test
    fun `Result Success with null value`() {
        val result = Result.Success<String?>(null)
        
        assertNull(result.data)
        assertTrue(result.isSuccess)
    }
}
