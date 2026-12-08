package com.example.duskmvx.wanandroid.usage

import com.lzq.dawn.sseClient.*
import com.lzq.dawn.webSocket.*
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import okhttp3.*
import okio.ByteString

/** 自备服务地址留空时说明外部条件，不发往未知公共服务。 */
suspend fun streamSse(endpoint: String): String {
    if (endpoint.isBlank()) return "需要外部条件：请填写自备 HTTPS 事件流地址"
    require(URI(endpoint).scheme == "https") { "事件流地址必须使用 HTTPS" }
    val client = OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build()
    val states = mutableListOf<String>()
    return try {
        withTimeoutOrNull(6_500) {
            SseClient.withClient(SseConfig(endpoint, maxRetry = 0), client).connect().collect { state -> states += state.toString() }
        }
        "事件流已结束：" + states.takeLast(6).joinToString("\n").ifBlank { "未收到状态，请检查服务端" }
    } finally { client.dispatcher.cancelAll(); client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
}

suspend fun streamSocket(endpoint: String): String {
    if (endpoint.isBlank()) return "需要外部条件：请填写自备 WSS 回声服务地址"
    require(URI(endpoint).scheme == "wss") { "双向消息地址必须使用 WSS" }
    val client = OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS).build()
    val result = CompletableDeferred<String>()
    var socket: WebSocketClient? = null
    val strategy = object : WebSocketStrategy {
        private var owner: WebSocketClient? = null
        override fun setWebSocketClient(webSocketClient: WebSocketClient) { owner = webSocketClient }
        override suspend fun handleOpen(webSocket: WebSocket, response: Response) { owner?.sendMessage("暮光阅读") }
        override suspend fun handleMessage(webSocket: WebSocket, text: String) { result.complete("通过：收到回声 $text") }
        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) { result.complete("通过：收到二进制 ${bytes.size} 字节") }
        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) { result.complete("连接关闭：$code $reason") }
        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) { result.complete("失败：" + (t.message ?: "握手失败")) }
    }
    return try {
        socket = WebSocketClient.withClient(endpoint, client, WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)), strategy)
        withTimeoutOrNull(6_500) { result.await() } ?: "失败：服务端未在时限内回声，已关闭连接"
    } finally { socket?.close(); client.dispatcher.cancelAll(); client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
}
