package com.example.duskmvx.catalog.contracts

import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.sseClient.SseConfig
import com.lzq.dawn.sseClient.SseEvent
import com.lzq.dawn.sseClient.SseState
import com.lzq.dawn.webSocket.WebSocketConfig
import org.junit.Assert.*
import org.junit.Test

/**
 * Direct consumer calls to the published value contracts, with independent fixed expectations.
 * Every copy supplies all parameters; these tests create no client, socket, device or coroutine.
 */
class PublicValueContractsTest {
    @Test
    fun successKeepsDataAcrossExplicitConstructionComponentsAndCopy() {
        val value = DawnHttpResult.Success(7)
        assertEquals(7, value.data)
        assertEquals(7, value.component1())

        val copied = value.copy(9)
        assertNotSame(value, copied)
        assertEquals(9, copied.data)
        assertEquals(7, value.data)

        assertTrue(value.equals(DawnHttpResult.Success(7)))
        assertFalse(value.equals(DawnHttpResult.Success(8)))
        assertFalse(value.equals(null))
        assertFalse(value.equals(7))
        assertEquals(7, value.hashCode())
        assertEquals("Success(data=7)", value.toString())
    }

    @Test
    fun failureKeepsBothFieldsAcrossExplicitConstructionComponentsAndCopy() {
        val value = DawnHttpResult.Failure<Nothing>(401, "denied")
        assertEquals(401, value.code)
        assertEquals("denied", value.message)
        assertEquals(401, value.component1())
        assertEquals("denied", value.component2())

        val copied = value.copy(503, "unavailable")
        assertNotSame(value, copied)
        assertEquals(503, copied.code)
        assertEquals("unavailable", copied.message)
        assertEquals(401, value.code)
        assertEquals("denied", value.message)

        assertTrue(value.equals(DawnHttpResult.Failure<Nothing>(401, "denied")))
        assertFalse(value.equals(DawnHttpResult.Failure<Nothing>(402, "denied")))
        assertFalse(value.equals(DawnHttpResult.Failure<Nothing>(401, "other")))
        assertFalse(value.equals(null))
        assertFalse(value.equals(401))
        assertEquals(-1335382998, value.hashCode())
        assertEquals("Failure(code=401, message=denied)", value.toString())
    }

    @Test
    fun eventKeepsAllFieldsAndAnExplicitNullableId() {
        val value = SseEvent("notice", "payload", "7")
        assertEquals("notice", value.event)
        assertEquals("payload", value.data)
        assertEquals("7", value.id)
        assertEquals("notice", value.component1())
        assertEquals("payload", value.component2())
        assertEquals("7", value.component3())

        val copied = value.copy("update", "next", null)
        assertNotSame(value, copied)
        assertEquals("update", copied.event)
        assertEquals("next", copied.data)
        assertNull(copied.id)
        assertEquals("7", value.id)
        assertEquals("SseEvent(event=update, data=next, id=null)", copied.toString())

        assertTrue(value.equals(SseEvent("notice", "payload", "7")))
        assertFalse(value.equals(SseEvent("other", "payload", "7")))
        assertFalse(value.equals(SseEvent("notice", "other", "7")))
        assertFalse(value.equals(SseEvent("notice", "payload", null)))
        assertFalse(value.equals(null))
        assertFalse(value.equals("notice"))
        assertEquals(-1327656639, value.hashCode())
        assertEquals("SseEvent(event=notice, data=payload, id=7)", value.toString())
    }

    @Test
    fun reconnectingKeepsItsExplicitCountAndIndependentValueContract() {
        val value = SseState.Reconnecting(2)
        assertEquals(2, value.count)
        assertEquals(2, value.component1())

        val copied = value.copy(3)
        assertNotSame(value, copied)
        assertEquals(3, copied.count)
        assertEquals(2, value.count)

        assertTrue(value.equals(SseState.Reconnecting(2)))
        assertFalse(value.equals(SseState.Reconnecting(3)))
        assertFalse(value.equals(null))
        assertFalse(value.equals(2))
        assertEquals(2, value.hashCode())
        assertEquals("Reconnecting(count=2)", value.toString())
    }

    @Test
    fun sseConfigurationKeepsAllExplicitParametersAndCopyArguments() {
        val headers = linkedMapOf("X-Example" to "controlled")
        val value = SseConfig("https://example.invalid/events", headers, 2, 125L)
        assertEquals("https://example.invalid/events", value.url)
        assertEquals(mapOf("X-Example" to "controlled"), value.headers)
        assertEquals(2, value.maxRetry)
        assertEquals(125L, value.retryDelayMillis)
        assertEquals("https://example.invalid/events", value.component1())
        assertSame(headers, value.component2())
        assertEquals(mapOf("X-Example" to "controlled"), value.component2())
        assertEquals(2, value.component3())
        assertEquals(125L, value.component4())

        val copied = value.copy("https://example.invalid/next", mapOf("X-Next" to "copy"), 4, 250L)
        assertNotSame(value, copied)
        assertEquals("https://example.invalid/next", copied.url)
        assertEquals(mapOf("X-Next" to "copy"), copied.headers)
        assertEquals(4, copied.maxRetry)
        assertEquals(250L, copied.retryDelayMillis)
        assertEquals("https://example.invalid/events", value.url)
        assertEquals(mapOf("X-Example" to "controlled"), value.headers)
        assertEquals(2, value.maxRetry)
        assertEquals(125L, value.retryDelayMillis)

        assertTrue(value.equals(SseConfig("https://example.invalid/events", mapOf("X-Example" to "controlled"), 2, 125L)))
        assertFalse(value.equals(SseConfig("https://example.invalid/other", headers, 2, 125L)))
        assertFalse(value.equals(SseConfig("https://example.invalid/events", emptyMap(), 2, 125L)))
        assertFalse(value.equals(SseConfig("https://example.invalid/events", headers, 3, 125L)))
        assertFalse(value.equals(SseConfig("https://example.invalid/events", headers, 2, 126L)))
        assertFalse(value.equals(null))
        assertFalse(value.equals("https://example.invalid/events"))
        assertEquals(1716121618, value.hashCode())
        assertEquals("SseConfig(url=https://example.invalid/events, headers={X-Example=controlled}, maxRetry=2, retryDelayMillis=125)", value.toString())
    }

    @Test
    fun connectionConfigurationKeepsSecondsAcrossEveryExplicitParameter() {
        val value = WebSocketConfig.ConnectionConfig(5L, 6L, 7L)
        assertEquals(5L, value.connectTimeout)
        assertEquals(6L, value.readTimeout)
        assertEquals(7L, value.writeTimeout)
        assertEquals(5L, value.component1())
        assertEquals(6L, value.component2())
        assertEquals(7L, value.component3())

        val copied = value.copy(8L, 9L, 10L)
        assertNotSame(value, copied)
        assertEquals(8L, copied.connectTimeout)
        assertEquals(9L, copied.readTimeout)
        assertEquals(10L, copied.writeTimeout)
        assertEquals(5L, value.connectTimeout)
        assertEquals(6L, value.readTimeout)
        assertEquals(7L, value.writeTimeout)

        assertTrue(value.equals(WebSocketConfig.ConnectionConfig(5L, 6L, 7L)))
        assertFalse(value.equals(WebSocketConfig.ConnectionConfig(8L, 6L, 7L)))
        assertFalse(value.equals(WebSocketConfig.ConnectionConfig(5L, 8L, 7L)))
        assertFalse(value.equals(WebSocketConfig.ConnectionConfig(5L, 6L, 8L)))
        assertFalse(value.equals(null))
        assertFalse(value.equals(5L))
        assertEquals(4998, value.hashCode())
        assertEquals("ConnectionConfig(connectTimeout=5, readTimeout=6, writeTimeout=7)", value.toString())
    }

    @Test
    fun retryConfigurationKeepsMillisecondsCountAndMultiplier() {
        val value = WebSocketConfig.RetryConfig(100L, 2, 1.5)
        assertEquals(100L, value.retryInterval)
        assertEquals(2, value.maxRetries)
        assertEquals(1.5, value.backoffMultiplier, 0.0)
        assertEquals(100L, value.component1())
        assertEquals(2, value.component2())
        assertEquals(1.5, value.component3(), 0.0)

        val copied = value.copy(200L, 4, 2.5)
        assertNotSame(value, copied)
        assertEquals(200L, copied.retryInterval)
        assertEquals(4, copied.maxRetries)
        assertEquals(2.5, copied.backoffMultiplier, 0.0)
        assertEquals(100L, value.retryInterval)
        assertEquals(2, value.maxRetries)
        assertEquals(1.5, value.backoffMultiplier, 0.0)

        assertTrue(value.equals(WebSocketConfig.RetryConfig(100L, 2, 1.5)))
        assertFalse(value.equals(WebSocketConfig.RetryConfig(101L, 2, 1.5)))
        assertFalse(value.equals(WebSocketConfig.RetryConfig(100L, 3, 1.5)))
        assertFalse(value.equals(WebSocketConfig.RetryConfig(100L, 2, 2.5)))
        assertFalse(value.equals(null))
        assertFalse(value.equals(100L))
        assertEquals(1073313698, value.hashCode())
        assertEquals("RetryConfig(retryInterval=100, maxRetries=2, backoffMultiplier=1.5)", value.toString())
    }

    @Test
    fun webSocketConfigurationKeepsItsNestedValuesWithoutCreatingAClient() {
        val connection = WebSocketConfig.ConnectionConfig(5L, 6L, 7L)
        val retry = WebSocketConfig.RetryConfig(100L, 2, 1.5)
        val value = WebSocketConfig(connection, retry, 16)
        assertSame(connection, value.connectionConfig)
        assertSame(retry, value.retryConfig)
        assertEquals(16, value.messageQueueCapacity)
        assertSame(connection, value.component1())
        assertSame(retry, value.component2())
        assertEquals(16, value.component3())

        val nextConnection = WebSocketConfig.ConnectionConfig(8L, 9L, 10L)
        val nextRetry = WebSocketConfig.RetryConfig(200L, 4, 2.5)
        val copied = value.copy(nextConnection, nextRetry, 32)
        assertNotSame(value, copied)
        assertSame(nextConnection, copied.connectionConfig)
        assertSame(nextRetry, copied.retryConfig)
        assertEquals(32, copied.messageQueueCapacity)
        assertEquals(8L, copied.connectionConfig.connectTimeout)
        assertEquals(9L, copied.connectionConfig.readTimeout)
        assertEquals(10L, copied.connectionConfig.writeTimeout)
        assertEquals(200L, copied.retryConfig.retryInterval)
        assertEquals(4, copied.retryConfig.maxRetries)
        assertEquals(2.5, copied.retryConfig.backoffMultiplier, 0.0)
        assertSame(connection, value.connectionConfig)
        assertSame(retry, value.retryConfig)
        assertEquals(16, value.messageQueueCapacity)

        assertTrue(value.equals(WebSocketConfig(WebSocketConfig.ConnectionConfig(5L, 6L, 7L), WebSocketConfig.RetryConfig(100L, 2, 1.5), 16)))
        assertFalse(value.equals(WebSocketConfig(nextConnection, retry, 16)))
        assertFalse(value.equals(WebSocketConfig(connection, nextRetry, 16)))
        assertFalse(value.equals(WebSocketConfig(connection, retry, 17)))
        assertFalse(value.equals(null))
        assertFalse(value.equals(16))
        assertEquals(-1082210636, value.hashCode())
        assertEquals("WebSocketConfig(connectionConfig=ConnectionConfig(connectTimeout=5, readTimeout=6, writeTimeout=7), retryConfig=RetryConfig(retryInterval=100, maxRetries=2, backoffMultiplier=1.5), messageQueueCapacity=16)", value.toString())
    }
}
