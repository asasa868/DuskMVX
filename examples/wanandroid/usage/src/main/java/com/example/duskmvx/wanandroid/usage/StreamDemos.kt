package com.example.duskmvx.wanandroid.usage

import com.lzq.dawn.sseClient.*
import com.lzq.dawn.webSocket.*
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import okhttp3.*
import okio.ByteString

/**
 * 服务器事件流与双向消息的真实调用示例。
 *
 * 地址留空时启动内置回环服务（仅 127.0.0.1，自签证书只信任本机），
 * 覆盖正向、断线续传与各类失败分支；填写地址时连接调用方自备服务端，
 * 只展示状态与事件，不发往未知公共服务。
 */

private const val LOOPBACK_HOST = "127.0.0.1"
private const val DEMO_TIMEOUT_MILLIS = 6_000L

private fun localUrl(server: LocalStreamServer, path: String, websocket: Boolean = false): String =
    (if (websocket) "wss" else "https") + "://" + LOOPBACK_HOST + ":" + server.port + path

/** 自备地址必须加密；留空地址走内置回环服务。 */
private fun requireExternal(endpoint: String, scheme: String): URI {
    val uri = URI(endpoint)
    require(uri.scheme == scheme) { "地址必须使用 " + scheme.uppercase() }
    return uri
}

private fun OkHttpClient.shutdownDemoClient() {
    dispatcher.cancelAll()
    connectionPool.evictAll()
    dispatcher.executorService.shutdown()
}

private fun sseStateLabel(state: SseState): String = when (state) {
    SseState.Connecting -> "连接中"
    SseState.Connected -> "已连接"
    is SseState.Reconnecting -> "重连 " + state.count
    SseState.Disconnected -> "已断开"
}

private class RecordingSseCallback(private val states: MutableList<String>) : SseCallback {
    override fun onStateChanged(state: SseState) {
        states += sseStateLabel(state)
    }
}

/** 自备服务端只展示状态与事件，不假设对端行为。 */
private suspend fun externalSse(endpoint: String, maxRetry: Int): String {
    requireExternal(endpoint, "https")
    val client = OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build()
    val states = mutableListOf<String>()
    val events = mutableListOf<String>()
    return try {
        withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) {
            SseClient.withClient(
                SseConfig(endpoint, maxRetry = maxRetry, retryDelayMillis = 300),
                client,
                RecordingSseCallback(states),
            ).connect().collect { event -> events += event.id + "/" + event.event + "/" + event.data }
        }
        "自备服务端结果：事件 " + events.size + " 条，状态 " + states.joinToString("→").ifBlank { "无" }
    } finally {
        client.shutdownDemoClient()
    }
}

/** 连接事件流：观察三种状态并读取两条事件。 */
suspend fun sseConnect(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSse(context.endpoint, maxRetry = 0)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    try {
        val states = mutableListOf<String>()
        val events = mutableListOf<SseEvent>()
        val completed = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) {
            SseClient.withClient(SseConfig(localUrl(server, "/sse/ok"), maxRetry = 0), client, RecordingSseCallback(states))
                .connect().collect { event -> events += event }
            true
        }
        check(completed == true) { "事件流未在时限内结束" }
        check(states == listOf("连接中", "已连接", "已断开")) { "状态序列异常：" + states }
        check(events.size == 2) { "事件数量异常：" + events.size }
        check(events[0].id == "1" && events[0].event == "message" && events[0].data == "第一行\n第二行") { "首条事件异常：" + events[0] }
        check(events[1].id == "2" && events[1].data == "第二条") { "次条事件异常：" + events[1] }
        return "收到 " + events.size + " 条事件，状态 " + states.joinToString("→")
    } finally {
        client.shutdownDemoClient()
        server.close()
    }
}

/** 断线续传：服务端首帧后中断，客户端带 Last-Event-ID 重连并收到续传事件。 */
suspend fun sseReconnect(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSse(context.endpoint, maxRetry = 2)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    try {
        val states = mutableListOf<String>()
        val events = mutableListOf<SseEvent>()
        val completed = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) {
            SseClient.withClient(
                SseConfig(localUrl(server, "/sse/reconnect"), maxRetry = 2, retryDelayMillis = 300),
                client,
                RecordingSseCallback(states),
            ).connect().collect { event -> events += event }
            true
        }
        check(completed == true) { "断线续传未在时限内结束" }
        check(states.contains("重连 1")) { "未观察到重连：" + states }
        check(events.size == 2) { "事件数量异常：" + events.map { it.data } }
        check(events[0].id == "10" && events[0].data == "首段") { "首段异常：" + events[0] }
        check(events[1].id == "11" && events[1].data == "续传") { "续传异常：" + events[1] }
        return "重连后收到续传：" + events[1].data + "；状态 " + states.joinToString("→")
    } finally {
        client.shutdownDemoClient()
        server.close()
    }
}

/** 错误响应分支：非成功状态与错误媒体类型都以异常结束。 */
suspend fun sseError(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSse(context.endpoint, maxRetry = 0)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    try {
        val httpFailure = sseFailureMessage(client, localUrl(server, "/sse/http-503"))
        val typeFailure = sseFailureMessage(client, localUrl(server, "/sse/bad-type"))
        check(httpFailure.contains("503")) { "状态码失败信息异常：" + httpFailure }
        check(typeFailure.contains("Content-Type")) { "媒体类型失败信息异常：" + typeFailure }
        return "错误分支被拒绝：" + httpFailure + "；" + typeFailure
    } finally {
        client.shutdownDemoClient()
        server.close()
    }
}

private suspend fun sseFailureMessage(client: OkHttpClient, url: String): String {
    val outcome = runCatching {
        withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) {
            SseClient.withClient(SseConfig(url, maxRetry = 0), client).connect().collect { }
        }
    }
    val error = outcome.exceptionOrNull() ?: error("预期异常结束，但事件流正常完成")
    return error.message ?: error.javaClass.simpleName
}

/** 连接并收发消息：文本回声与二进制回声各一条。 */
suspend fun webSocketConnect(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSocket(context.endpoint)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    val holder = arrayOfNulls<WebSocketClient>(1)
    val echoes = mutableListOf<String>()
    val collected = CompletableDeferred<List<String>>()
    fun record(value: String) {
        synchronized(echoes) {
            echoes += value
            if (echoes.size >= 2) collected.complete(echoes.toList())
        }
    }
    val strategy = object : WebSocketStrategy {
        override fun setWebSocketClient(webSocketClient: WebSocketClient) {
            holder[0] = webSocketClient
        }

        override suspend fun handleOpen(webSocket: WebSocket, response: Response) {
            holder[0]?.sendMessage("暮光阅读")
        }

        override suspend fun handleMessage(webSocket: WebSocket, text: String) = record("文本：" + text)

        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = record("二进制：" + bytes.size)

        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) = Unit

        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            collected.completeExceptionally(t)
        }
    }
    var socket: WebSocketClient? = null
    return try {
        socket = WebSocketClient.withClient(
            localUrl(server, "/ws/echo", websocket = true),
            client,
            WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)),
            strategy,
        )
        val result = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { collected.await() } ?: error("未在时限内收齐回声")
        check(result.size == 2) { "回声数量异常：" + result }
        check(result.contains("文本：回声：暮光阅读")) { "文本回声异常：" + result }
        check(result.contains("二进制：" + "回声二进制".toByteArray().size)) { "二进制回声异常：" + result }
        "收到文本与二进制回声各一条"
    } finally {
        socket?.close()
        client.shutdownDemoClient()
        server.close()
    }
}

/** 握手失败后重连：首次 503，客户端按重试配置重连成功后完成回声。 */
suspend fun webSocketReconnect(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSocket(context.endpoint)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    val holder = arrayOfNulls<WebSocketClient>(1)
    val failures = mutableListOf<String>()
    val echoed = CompletableDeferred<String>()
    val strategy = object : WebSocketStrategy {
        override fun setWebSocketClient(webSocketClient: WebSocketClient) {
            holder[0] = webSocketClient
        }

        override suspend fun handleOpen(webSocket: WebSocket, response: Response) {
            holder[0]?.sendMessage("重连后回声")
        }

        override suspend fun handleMessage(webSocket: WebSocket, text: String) {
            echoed.complete(text)
        }

        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = Unit

        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) = Unit

        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            synchronized(failures) { failures += (response?.code?.toString() ?: "无响应") + " " + (t.message ?: t.javaClass.simpleName) }
        }
    }
    var socket: WebSocketClient? = null
    return try {
        socket = WebSocketClient.withClient(
            localUrl(server, "/ws/reconnect", websocket = true),
            client,
            WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(retryInterval = 300, maxRetries = 1, backoffMultiplier = 1.0)),
            strategy,
        )
        val text = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { echoed.await() } ?: error("重连后未在时限内收到回声")
        val firstFailure = synchronized(failures) { failures.firstOrNull() } ?: error("未观察到首次握手失败")
        check(text == "回声：重连后回声") { "重连回声异常：" + text }
        "首次失败（" + firstFailure + "）后重连成功：" + text
    } finally {
        socket?.close()
        client.shutdownDemoClient()
        server.close()
    }
}

/** 服务端主动关闭：回声后收到关闭码与原因。 */
suspend fun webSocketServerClose(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSocket(context.endpoint)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    val holder = arrayOfNulls<WebSocketClient>(1)
    val echo = CompletableDeferred<String>()
    val closed = CompletableDeferred<String>()
    val strategy = object : WebSocketStrategy {
        override fun setWebSocketClient(webSocketClient: WebSocketClient) {
            holder[0] = webSocketClient
        }

        override suspend fun handleOpen(webSocket: WebSocket, response: Response) {
            holder[0]?.sendMessage("关闭演示")
        }

        override suspend fun handleMessage(webSocket: WebSocket, text: String) {
            if (!echo.isCompleted) echo.complete(text)
        }

        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = Unit

        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) {
            closed.complete(code.toString() + " " + reason)
        }

        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            closed.completeExceptionally(t)
        }
    }
    var socket: WebSocketClient? = null
    return try {
        socket = WebSocketClient.withClient(
            localUrl(server, "/ws/server-close", websocket = true),
            client,
            WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)),
            strategy,
        )
        val text = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { echo.await() } ?: error("未在时限内收到回声")
        val closing = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { closed.await() } ?: error("未在时限内收到关闭帧")
        check(text == "回声：关闭演示") { "回声异常：" + text }
        check(closing == "1000 done") { "关闭帧异常：" + closing }
        "回声后收到关闭帧：" + closing
    } finally {
        socket?.close()
        client.shutdownDemoClient()
        server.close()
    }
}

/** 协议错误分支：服务端发送掩码帧，客户端进入失败回调且不重连。 */
suspend fun webSocketError(context: UsageContext): String {
    if (context.endpoint.isNotBlank()) return externalSocket(context.endpoint)
    val server = LocalStreamServer.start(context.activity.assets)
    val client = LocalStreamServer.trustedClient(context.activity.assets)
    val failure = CompletableDeferred<String>()
    val strategy = object : WebSocketStrategy {
        override fun setWebSocketClient(webSocketClient: WebSocketClient) = Unit

        override suspend fun handleOpen(webSocket: WebSocket, response: Response) = Unit

        override suspend fun handleMessage(webSocket: WebSocket, text: String) = Unit

        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = Unit

        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) {
            failure.complete("关闭 " + code + " " + reason)
        }

        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            failure.complete(t.message ?: t.javaClass.simpleName)
        }
    }
    var socket: WebSocketClient? = null
    return try {
        socket = WebSocketClient.withClient(
            localUrl(server, "/ws/bad-frame", websocket = true),
            client,
            WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)),
            strategy,
        )
        val message = withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { failure.await() } ?: error("协议错误未在时限内上报")
        check(message.contains("masked", ignoreCase = true)) { "失败信息不是协议错误：" + message }
        "协议错误被拒绝：" + message
    } finally {
        socket?.close()
        client.shutdownDemoClient()
        server.close()
    }
}

/** 自备回声服务端：发送一次文本，展示收到的回声或失败原因。 */
private suspend fun externalSocket(endpoint: String): String {
    requireExternal(endpoint, "wss")
    val client = OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS).build()
    val result = CompletableDeferred<String>()
    var socket: WebSocketClient? = null
    val strategy = object : WebSocketStrategy {
        private var owner: WebSocketClient? = null

        override fun setWebSocketClient(webSocketClient: WebSocketClient) {
            owner = webSocketClient
        }

        override suspend fun handleOpen(webSocket: WebSocket, response: Response) {
            owner?.sendMessage("暮光阅读")
        }

        override suspend fun handleMessage(webSocket: WebSocket, text: String) {
            result.complete("收到回声 " + text)
        }

        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) {
            result.complete("收到二进制 " + bytes.size + " 字节")
        }

        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) {
            result.complete("连接关闭：" + code + " " + reason)
        }

        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            result.complete("失败：" + (t.message ?: "握手失败"))
        }
    }
    return try {
        socket = WebSocketClient.withClient(endpoint, client, WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)), strategy)
        withTimeoutOrNull(DEMO_TIMEOUT_MILLIS) { result.await() } ?: "自备服务端未在时限内回声，已关闭连接"
    } finally {
        socket?.close()
        client.shutdownDemoClient()
    }
}
