package com.example.duskmvx.catalog.streamingremaining

import com.lzq.dawn.webSocket.DefaultWebSocketStrategy
import com.lzq.dawn.webSocket.WebSocketStrategy
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.Response
import okio.ByteString.Companion.decodeHex
import org.junit.Assert.*
import org.junit.Test

class WebSocketStrategyConsumerTest {
    @Test fun concreteDefaultStrategyAcceptsTheOwnedClientAndPrintsExactCallbackPayloads() {
        OwnedSocketConnection.open().use { owner ->
            val strategy = DefaultWebSocketStrategy()
            val socket = FixedConsumerSocket()
            val response: Response = fixedResponse()
            val failure = IOException("fixed failure")
            val bytes = "000102ff".decodeHex()
            val setterOutput = BoundedStdout.capture { strategy.setWebSocketClient(owner.client) }
            assertEquals("", setterOutput)
            val output = BoundedStdout.capture {
                runBlocking {
                    strategy.handleOpen(socket, response)
                    strategy.handleMessage(socket, "fixed text")
                    strategy.handleMessageBytes(socket, bytes)
                    strategy.handleClosing(socket, 1001, "fixed close")
                    strategy.handleFailure(socket, failure, null)
                }
            }
            assertEquals(
                "WebSocket opened: Response{protocol=http/1.1, code=101, message=Switching Protocols, url=https://consumer.example/socket}\n" +
                    "Received message: fixed text\n" +
                    "WebSocket handleMessageBytes: [hex=000102ff]\n" +
                    "WebSocket handleClosing: code：1001, reason：fixed close\n" +
                    "WebSocket failure: java.io.IOException: fixed failure\n",
                output,
            )
            assertTrue(socket.closeFrames.isEmpty())
            assertTrue(socket.sentText.isEmpty())
            assertTrue(socket.sentBytes.isEmpty())
            assertEquals(0, socket.cancellations.get())
            assertEquals(1, owner.server.requestCount)
        }
    }

    @Test fun staticInterfaceReceiverDirectlyRoutesEveryCallbackAndNullableFailureResponse() = runBlocking {
        OwnedSocketConnection.open().use { owner ->
            val observed = ObservedSocketStrategy()
            val strategy: WebSocketStrategy = observed
            val socket = FixedConsumerSocket()
            val response = fixedResponse()
            val bytes = "000102ff".decodeHex()
            val failure = IOException("interface failure")
            strategy.setWebSocketClient(owner.client)
            assertSame(owner.client, observed.registrations.poll(5, TimeUnit.SECONDS))
            strategy.handleOpen(socket, response)
            val opened = observed.opens.poll(5, TimeUnit.SECONDS)
            assertSame(socket, opened?.socket)
            assertSame(response, opened?.response)
            strategy.handleMessage(socket, "interface text")
            assertEquals(TextEvent(socket, "interface text"), observed.texts.poll(5, TimeUnit.SECONDS))
            strategy.handleMessageBytes(socket, bytes)
            assertEquals(BytesEvent(socket, "000102ff".decodeHex()), observed.bytes.poll(5, TimeUnit.SECONDS))
            strategy.handleClosing(socket, 1001, "interface close")
            assertEquals(ClosingEvent(socket, 1001, "interface close"), observed.closings.poll(5, TimeUnit.SECONDS))
            strategy.handleFailure(socket, failure, null)
            val failed = observed.failures.poll(5, TimeUnit.SECONDS)
            assertSame(socket, failed?.socket)
            assertSame(failure, failed?.failure)
            assertNull(failed?.response)
            assertTrue(observed.opens.isEmpty())
            assertTrue(observed.texts.isEmpty())
            assertTrue(observed.bytes.isEmpty())
            assertTrue(observed.closings.isEmpty())
            assertTrue(observed.failures.isEmpty())
            assertTrue(socket.closeFrames.isEmpty())
        }
    }
}
