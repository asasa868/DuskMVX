package com.example.duskmvx.catalog.streamingremaining

import java.io.IOException
import java.util.concurrent.TimeUnit
import okio.ByteString.Companion.decodeHex
import org.junit.Assert.*
import org.junit.Test

class WebSocketListenerConsumerTest {
    @Test fun externalInnerListenerConstructorAndOpenForwardTheExactOwnedArguments() {
        OwnedSocketConnection.open().use { owner ->
            val listener = owner.client.ClientWebSocketListener()
            val socket = FixedConsumerSocket()
            val response = fixedResponse()
            assertEquals("com.lzq.dawn.webSocket.WebSocketClient\$ClientWebSocketListener", listener.javaClass.name)
            listener.onOpen(socket, response)
            val actual = owner.strategy.opens.poll(5, TimeUnit.SECONDS)
            assertNotNull(actual)
            assertSame(socket, actual?.socket)
            assertSame(response, actual?.response)
            assertEquals(101, actual?.response?.code)
            assertEquals(1, owner.server.requestCount)
        }
    }

    @Test fun directTextAndBinaryCallbacksPreserveTheIndependentFakeSocketAndPayloads() {
        OwnedSocketConnection.open().use { owner ->
            val listener = owner.client.ClientWebSocketListener()
            val socket = FixedConsumerSocket()
            listener.onMessage(socket, "listener text")
            listener.onMessage(socket, "000102ff".decodeHex())
            assertEquals(TextEvent(socket, "listener text"), owner.strategy.texts.poll(5, TimeUnit.SECONDS))
            assertEquals(BytesEvent(socket, "000102ff".decodeHex()), owner.strategy.bytes.poll(5, TimeUnit.SECONDS))
            assertTrue(owner.strategy.texts.isEmpty())
            assertTrue(owner.strategy.bytes.isEmpty())
            assertTrue(owner.strategy.failures.isEmpty())
        }
    }

    @Test fun directClosingSynchronouslyAcknowledgesTheExactCloseFrameWithoutClosedNotification() {
        OwnedSocketConnection.open().use { owner ->
            val listener = owner.client.ClientWebSocketListener()
            val socket = FixedConsumerSocket()
            listener.onClosing(socket, 1001, "peer close")
            assertEquals(CloseFrame(1001, "peer close"), socket.closeFrames.poll())
            assertTrue(socket.closeFrames.isEmpty())
            assertTrue(owner.strategy.closings.isEmpty())
            assertEquals(0, socket.cancellations.get())
        }
    }

    @Test fun directClosedReachesTheStrategyWithExactCodeReasonAndSocketWithinTheDeadline() {
        OwnedSocketConnection.open().use { owner ->
            val listener = owner.client.ClientWebSocketListener()
            val socket = FixedConsumerSocket()
            listener.onClosed(socket, 1000, "listener done")
            assertEquals(ClosingEvent(socket, 1000, "listener done"), owner.strategy.closings.poll(5, TimeUnit.SECONDS))
            assertTrue(owner.strategy.closings.isEmpty())
            assertTrue(owner.strategy.failures.isEmpty())
        }
    }

    @Test fun directFailurePreservesThrowableAndResponseAndDoesNotRetryWhenDisabled() {
        OwnedSocketConnection.open().use { owner ->
            val listener = owner.client.ClientWebSocketListener()
            val socket = FixedConsumerSocket()
            val failure = IOException("listener failure")
            val response = fixedResponse(503)
            listener.onFailure(socket, failure, response)
            val actual = owner.strategy.failures.poll(5, TimeUnit.SECONDS)
            assertNotNull(actual)
            assertSame(socket, actual?.socket)
            assertSame(failure, actual?.failure)
            assertSame(response, actual?.response)
            assertNull(owner.server.takeRequest(250, TimeUnit.MILLISECONDS))
            assertEquals(1, owner.server.requestCount)
            assertTrue(owner.strategy.failures.isEmpty())
        }
    }
}
