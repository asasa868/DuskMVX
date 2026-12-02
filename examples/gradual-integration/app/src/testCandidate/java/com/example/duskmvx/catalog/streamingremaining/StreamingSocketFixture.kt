package com.example.duskmvx.catalog.streamingremaining

import com.lzq.dawn.webSocket.WebSocketClient
import com.lzq.dawn.webSocket.WebSocketConfig
import com.lzq.dawn.webSocket.WebSocketStrategy
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString

internal data class OpenEvent(val socket: WebSocket, val response: Response)
internal data class TextEvent(val socket: WebSocket, val text: String)
internal data class BytesEvent(val socket: WebSocket, val bytes: ByteString)
internal data class ClosingEvent(val socket: WebSocket, val code: Int, val reason: String)
internal data class FailureEvent(val socket: WebSocket, val failure: Throwable, val response: Response?)
internal data class CloseFrame(val code: Int, val reason: String?)

/** 不反射或声明库同包类，只记录公开契约的实参。 */
internal class ObservedSocketStrategy : WebSocketStrategy {
    val registrations = LinkedBlockingQueue<WebSocketClient>()
    val opens = LinkedBlockingQueue<OpenEvent>()
    val texts = LinkedBlockingQueue<TextEvent>()
    val bytes = LinkedBlockingQueue<BytesEvent>()
    val closings = LinkedBlockingQueue<ClosingEvent>()
    val failures = LinkedBlockingQueue<FailureEvent>()
    override fun setWebSocketClient(webSocketClient: WebSocketClient) { registrations.add(webSocketClient) }
    override suspend fun handleOpen(webSocket: WebSocket, response: Response) { opens.add(OpenEvent(webSocket, response)) }
    override suspend fun handleMessage(webSocket: WebSocket, text: String) { texts.add(TextEvent(webSocket, text)) }
    override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) { this.bytes.add(BytesEvent(webSocket, bytes)) }
    override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) { closings.add(ClosingEvent(webSocket, code, reason)) }
    override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failures.add(FailureEvent(webSocket, t, response)) }
}

/** 受控套接字不建立传输连接，只观察同步关闭帧应答。 */
internal class FixedConsumerSocket : WebSocket {
    val closeFrames = LinkedBlockingQueue<CloseFrame>()
    val sentText = LinkedBlockingQueue<String>()
    val sentBytes = LinkedBlockingQueue<ByteString>()
    val cancellations = AtomicInteger()
    private val fixedRequest = Request.Builder().url("https://consumer.example/socket").build()
    override fun request(): Request = fixedRequest
    override fun queueSize(): Long = 0L
    override fun send(text: String): Boolean { sentText.add(text); return true }
    override fun send(bytes: ByteString): Boolean { sentBytes.add(bytes); return true }
    override fun close(code: Int, reason: String?): Boolean { closeFrames.add(CloseFrame(code, reason)); return true }
    override fun cancel() { cancellations.incrementAndGet() }
}

internal fun fixedResponse(code: Int = 101): Response = Response.Builder()
    .request(Request.Builder().url("https://consumer.example/socket").build())
    .protocol(Protocol.HTTP_1_1).code(code)
    .message(if (code == 101) "Switching Protocols" else "Unavailable").build()

/** 公开构造器的真实本地升级完成后，才直接调用监听器。 */
internal class OwnedSocketConnection private constructor(
    val server: MockWebServer,
    val client: WebSocketClient,
    val strategy: ObservedSocketStrategy,
) : Closeable {
    override fun close() { try { client.close() } finally { server.shutdown() } }

    companion object {
        fun open(): OwnedSocketConnection {
            val server = MockWebServer()
            var client: WebSocketClient? = null
            try {
                server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
                }))
                server.start()
                val strategy = ObservedSocketStrategy()
                val created = WebSocketClient(server.url("/owned-listener").toString(),
                    WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)), strategy)
                client = created
                check(strategy.registrations.poll(5, TimeUnit.SECONDS) === created) { "Public constructor did not register its owned client" }
                val opened = checkNotNull(strategy.opens.poll(5, TimeUnit.SECONDS)) { "Owned loopback upgrade did not complete" }
                check(opened.response.code == 101) { "Owned loopback did not upgrade" }
                check(server.takeRequest(5, TimeUnit.SECONDS)?.path == "/owned-listener") { "Owned handshake request was not observed" }
                return OwnedSocketConnection(server, created, strategy)
            } catch (failure: Throwable) {
                try { client?.close() } finally { server.shutdown() }
                throw failure
            }
        }
    }
}

/** 有界捕获输出，在断言失败或异常退出时也恢复原输出流。 */
internal object BoundedStdout {
    private val lock = Any()
    fun capture(block: () -> Unit): String = synchronized(lock) {
        val original = System.out
        val bytes = ByteArrayOutputStream()
        val bounded = object : OutputStream() {
            override fun write(value: Int) {
                check(bytes.size() < 4096) { "Unexpected output exceeded 4096 bytes" }
                bytes.write(value)
            }
        }
        val replacement = PrintStream(bounded, true, StandardCharsets.UTF_8.name())
        try {
            System.setOut(replacement)
            block()
            replacement.flush()
            check(!replacement.checkError()) { "Captured output stream failed" }
            String(bytes.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n")
        } finally {
            System.setOut(original)
            replacement.close()
        }
    }
}
