/**
 * @projectName com.example.duskmvx.wanandroid.usage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:45
 * @version 1.7.0
 * @description: 仅绑定回环地址的本地流服务，为 SSE 与 WebSocket 用法提供离线可控服务端
 *
 * 使用 assets 内置、仅含 127.0.0.1 与 localhost 的自签证书启动 TLS 服务，按路径返回
 * 正向或失败响应，覆盖断线续传、错误媒体类型、HTTP 失败、服务端关闭与非法帧等边界。
 * 证书与信任注入只用于本地演示，绝不修改系统默认信任链，也不接受外部地址连接。
 */
package com.example.duskmvx.wanandroid.usage

import android.content.res.AssetManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/**
 * 本地回环流服务。
 *
 * 只在 127.0.0.1 的随机端口监听；每次 [start] 创建独立实例，[close] 后不可复用。
 * 服务线程为守护线程，不阻塞宿主生命周期；所有路径行为与用例断言一一对应。
 */
class LocalStreamServer private constructor(private val serverSocket: SSLServerSocket) : Closeable {

    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "dusk-local-stream").apply { isDaemon = true }
    }
    private val attempts = ConcurrentHashMap<String, AtomicInteger>()

    /** 当前监听端口，供拼装本机地址。 */
    val port: Int get() = serverSocket.localPort

    /**
     * 启动监听线程并返回实例。
     *
     * @param assets 提供内置回环证书的资产来源。
     * @return 已开始监听的服务实例；使用后必须关闭。
     */
    fun startAccepting(): LocalStreamServer {
        executor.execute {
            while (!serverSocket.isClosed) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: IOException) {
                    break
                }
                executor.execute { socket.use { handle(it) } }
            }
        }
        return this
    }

    override fun close() {
        try {
            serverSocket.close()
        } catch (_: IOException) {
        }
        executor.shutdownNow()
    }

    private fun handle(socket: Socket) {
        try {
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val path = parts[1].substringBefore('?')
            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) break
                val index = line.indexOf(':')
                if (index > 0) headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
            }
            when {
                path == "/sse/reconnect" -> handleSseReconnect(socket, output, headers)
                path == "/sse/ok" -> handleSseOk(socket, output)
                path == "/sse/bad-type" -> writeSimple(output, 200, "text/plain", "不是事件流")
                path == "/sse/http-503" -> writeSimple(output, 503, "text/plain", "服务不可用")
                path == "/ws/reconnect" -> handleWsReconnect(socket, input, output, headers)
                path == "/ws/echo" -> handleWsEcho(socket, input, output, headers)
                path == "/ws/server-close" -> handleWsServerClose(socket, input, output, headers)
                path == "/ws/bad-frame" -> handleWsBadFrame(socket, input, output, headers)
                else -> writeSimple(output, 404, "text/plain", "未找到路径")
            }
        } catch (_: IOException) {
            // 客户端提前断开属预期路径，直接释放连接。
        } catch (_: InterruptedException) {
            // 服务关闭会中断演示用的等待；恢复中断位，避免线程未捕获异常导致宿主进程崩溃。
            Thread.currentThread().interrupt()
        } catch (_: RuntimeException) {
            // 帧解析失败等异常只影响当前连接。
        }
    }

    private fun handleSseOk(socket: Socket, output: OutputStream) {
        writeSseHeaders(output)
        output.write("id: 1\nevent: message\ndata: 第一行\ndata: 第二行\n\n".toByteArray())
        output.write("id: 2\ndata: 第二条\n\n".toByteArray())
        output.flush()
        socket.close()
    }

    private fun handleSseReconnect(socket: Socket, output: OutputStream, headers: Map<String, String>) {
        val attempt = attempts.computeIfAbsent("sse.reconnect") { AtomicInteger() }.incrementAndGet()
        if (attempt == 1) {
            // 库约定正常 EOF 不重连、只有传输失败才按配置重试，所以首段用分块传输并故意不写结束分块：
            // 客户端读到截断的分块会抛 IOException，随后携带 Last-Event-ID 重连。
            writeSseHeaders(output, chunked = true)
            val payload = "id: 10\ndata: 首段\n\n".toByteArray()
            output.write((Integer.toHexString(payload.size) + "\r\n").toByteArray())
            output.write(payload)
            output.write("\r\n".toByteArray())
            output.flush()
            Thread.sleep(120)
            socket.close()
            return
        }
        val lastEventId = headers["last-event-id"]
        writeSseHeaders(output)
        val payload = if (lastEventId == "10") "id: 11\ndata: 续传\n\n" else "id: 11\ndata: 缺少续传标识\n\n"
        output.write(payload.toByteArray())
        output.flush()
        socket.close()
    }

    private fun handleWsReconnect(socket: Socket, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        val attempt = attempts.computeIfAbsent("ws.reconnect") { AtomicInteger() }.incrementAndGet()
        if (attempt == 1) {
            writeSimple(output, 503, "text/plain", "首次握手失败")
            socket.close()
            return
        }
        if (!handshake(output, headers)) {
            writeSimple(output, 400, "text/plain", "缺少握手键")
            return
        }
        echoLoop(socket, input, output, closeAfterEcho = false)
    }

    private fun handleWsEcho(socket: Socket, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        if (!handshake(output, headers)) {
            writeSimple(output, 400, "text/plain", "缺少握手键")
            return
        }
        writeFrame(output, OPCODE_BINARY, "回声二进制".toByteArray())
        echoLoop(socket, input, output, closeAfterEcho = false)
    }

    private fun handleWsServerClose(socket: Socket, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        if (!handshake(output, headers)) {
            writeSimple(output, 400, "text/plain", "缺少握手键")
            return
        }
        echoLoop(socket, input, output, closeAfterEcho = true)
    }

    private fun handleWsBadFrame(socket: Socket, input: InputStream, output: OutputStream, headers: Map<String, String>) {
        if (!handshake(output, headers)) {
            writeSimple(output, 400, "text/plain", "缺少握手键")
            return
        }
        // 服务端帧禁止掩码，发送掩码帧触发确定性的协议错误。
        writeMaskedFrame(output, OPCODE_TEXT, "非法帧".toByteArray())
        Thread.sleep(120)
        socket.setSoLinger(true, 0)
        socket.close()
    }

    private fun echoLoop(socket: Socket, input: InputStream, output: OutputStream, closeAfterEcho: Boolean) {
        while (true) {
            val frame = readFrame(input) ?: return
            when (frame.opcode) {
                OPCODE_TEXT -> {
                    writeFrame(output, OPCODE_TEXT, ("回声：" + frame.payload.toString(Charsets.UTF_8)).toByteArray())
                    if (closeAfterEcho) {
                        writeFrame(output, OPCODE_CLOSE, closePayload(1000, "done"))
                        socket.close()
                        return
                    }
                }
                OPCODE_BINARY -> writeFrame(output, OPCODE_BINARY, frame.payload)
                OPCODE_CLOSE -> {
                    writeFrame(output, OPCODE_CLOSE, frame.payload)
                    socket.close()
                    return
                }
                OPCODE_PING -> writeFrame(output, OPCODE_PONG, frame.payload)
            }
        }
    }

    private fun closePayload(code: Int, reason: String): ByteArray {
        val reasonBytes = reason.toByteArray()
        return ByteArray(2 + reasonBytes.size).apply {
            this[0] = ((code shr 8) and 0xFF).toByte()
            this[1] = (code and 0xFF).toByte()
            reasonBytes.copyInto(this, 2)
        }
    }

    private fun handshake(output: OutputStream, headers: Map<String, String>): Boolean {
        val key = headers["sec-websocket-key"] ?: return false
        val accept = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).toByteArray()),
        )
        val response = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(accept).append("\r\n\r\n")
        }
        output.write(response.toByteArray())
        output.flush()
        return true
    }

    private fun writeSseHeaders(output: OutputStream, chunked: Boolean = false) {
        val response = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream\r\n")
            append("Cache-Control: no-cache\r\n")
            if (chunked) append("Transfer-Encoding: chunked\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(response.toByteArray())
        output.flush()
    }

    private fun writeSimple(output: OutputStream, code: Int, contentType: String, body: String) {
        val reason = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            503 -> "Service Unavailable"
            else -> "Error"
        }
        val bytes = body.toByteArray()
        val response = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(response.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun readLine(input: InputStream): String? {
        val buffer = java.io.ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) return if (buffer.size() == 0) null else buffer.toString("UTF-8")
            if (value == '\n'.code) return buffer.toString("UTF-8").removeSuffix("\r")
            buffer.write(value)
            if (buffer.size() > MAX_HEADER_BYTES) throw IOException("请求头过长")
        }
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val count = input.read(target, offset, target.size - offset)
            if (count < 0) throw IOException("连接提前结束")
            offset += count
        }
    }

    private class Frame(val opcode: Int, val payload: ByteArray)

    private fun readFrame(input: InputStream): Frame? {
        val first = input.read()
        if (first < 0) return null
        val second = input.read()
        if (second < 0) return null
        val opcode = first and 0x0F
        var length = (second and 0x7F).toLong()
        if (length == 126L) {
            length = (((input.read() and 0xFF) shl 8) or (input.read() and 0xFF)).toLong()
        } else if (length == 127L) {
            var value = 0L
            repeat(8) { value = (value shl 8) or (input.read() and 0xFF).toLong() }
            length = value
        }
        val masked = (second and 0x80) != 0
        val mask = if (masked) ByteArray(4).also { readFully(input, it) } else null
        if (length > MAX_FRAME_BYTES) throw IOException("帧过大")
        val payload = ByteArray(length.toInt()).also { readFully(input, it) }
        if (mask != null) {
            for (index in payload.indices) payload[index] = (payload[index].toInt() xor mask[index % 4].toInt()).toByte()
        }
        return Frame(opcode, payload)
    }

    private fun writeFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        output.write(0x80 or opcode)
        writeLength(output, payload.size)
        output.write(payload)
        output.flush()
    }

    private fun writeMaskedFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        val mask = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        output.write(0x80 or opcode)
        writeLength(output, 0x80 or payload.size)
        output.write(mask)
        val masked = ByteArray(payload.size) { index -> (payload[index].toInt() xor mask[index % 4].toInt()).toByte() }
        output.write(masked)
        output.flush()
    }

    private fun writeLength(output: OutputStream, marker: Int) {
        when {
            marker and 0x7F < 126 -> output.write(marker)
            marker and 0x7F <= 0xFFFF -> {
                output.write(marker)
                output.write((marker and 0x7F shr 8) and 0xFF)
                output.write(marker and 0xFF)
            }
            else -> {
                output.write(marker)
                var length = (marker and 0x7F).toLong()
                for (shift in 56 downTo 0 step 8) output.write(((length shr shift) and 0xFF).toInt())
            }
        }
    }

    companion object {
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val OPCODE_TEXT = 0x1
        private const val OPCODE_BINARY = 0x2
        private const val OPCODE_CLOSE = 0x8
        private const val OPCODE_PING = 0x9
        private const val OPCODE_PONG = 0xA
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_FRAME_BYTES = 1024 * 1024
        private val CERT_PASSWORD = "duskdev".toCharArray()

        /**
         * 启动仅监听 127.0.0.1 的本地流服务。
         *
         * @param assets 提供 `local_stream.dat` 的资产来源。
         * @return 已开始监听的服务实例，使用后必须关闭。
         */
        fun start(assets: AssetManager): LocalStreamServer {
            val keyStore = loadKeyStore(assets)
            val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
                init(keyStore, CERT_PASSWORD)
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(keyManagers.keyManagers, null, null)
            }
            val socket = sslContext.serverSocketFactory.createServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            return LocalStreamServer(socket as SSLServerSocket).startAccepting()
        }

        /**
         * 构造只信任内置回环证书的客户端，主机名限定 127.0.0.1 与 localhost。
         *
         * @param assets 提供 `local_stream.dat` 的资产来源。
         * @return 仅用于本地演示的客户端；不得复用于外部地址。
         */
        fun trustedClient(assets: AssetManager): OkHttpClient {
            val keyStore = loadKeyStore(assets)
            val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                init(keyStore)
            }.trustManagers
            val trustManager = trustManagers.filterIsInstance<X509TrustManager>().first()
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf(trustManager), null)
            }
            val factory = sslContext.socketFactory as SSLSocketFactory
            return OkHttpClient.Builder()
                .sslSocketFactory(factory, trustManager)
                .hostnameVerifier { host, _ -> host == "127.0.0.1" || host == "localhost" }
                .build()
        }

        private fun loadKeyStore(assets: AssetManager): KeyStore {
            return KeyStore.getInstance("PKCS12").apply {
                assets.open("local_stream.dat").use { stream -> load(stream, CERT_PASSWORD) }
            }
        }
    }
}
