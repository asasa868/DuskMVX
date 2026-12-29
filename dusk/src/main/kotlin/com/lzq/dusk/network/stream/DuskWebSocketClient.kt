/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:22
 * @version 2.0.0
 * @description: WebSocket 客户端
 *
 * 复用 [DuskNetwork] 的单一客户端与超时配置，把文本帧、二进制帧、打开与关闭原因
 * 统一建模为 [DuskWebSocketEvent]；收集协程取消时关闭连接，不留后台线程。
 * 握手经网络统一入口应用容灾与调试 Base URL 覆盖；事件通过有界阻塞投递形成背压，
 * 缓冲满时不会静默丢弃帧、关闭原因或失败事件。
 */
package com.lzq.dusk.network.stream

import androidx.annotation.AnyThread
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import com.lzq.dusk.network.http.DuskNetwork

/** WebSocket 事件。 */
sealed interface DuskWebSocketEvent {
    /** 连接已建立。 */
    data class Opened(val protocol: String?) : DuskWebSocketEvent

    /** 收到文本帧。 */
    data class Text(val text: String) : DuskWebSocketEvent

    /** 收到二进制帧。 */
    class Binary(
        /** 原始字节。 */
        val bytes: ByteArray,
    ) : DuskWebSocketEvent

    /** 连接被正常关闭。 */
    data class Closed(val code: Int, val reason: String) : DuskWebSocketEvent

    /** 连接失败。 */
    data class Failure(val cause: Throwable) : DuskWebSocketEvent
}

/** WebSocket 客户端。 */
@AnyThread
class DuskWebSocketClient(private val network: DuskNetwork) {
    /** 建立连接并持续投递帧事件；取消收集即关闭连接。 */
    fun connect(request: Request): Flow<DuskWebSocketEvent> = callbackFlow {
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                deliver(DuskWebSocketEvent.Opened(response.header("Sec-WebSocket-Protocol")))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                deliver(DuskWebSocketEvent.Text(text))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                deliver(DuskWebSocketEvent.Binary(bytes.toByteArray()))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                deliver(DuskWebSocketEvent.Closed(code, reason))
                channel.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                deliver(DuskWebSocketEvent.Failure(t))
                channel.close()
            }

            /** 有界阻塞投递：缓冲满时反压 OkHttp 读线程而非丢帧，通道已关闭时直接放弃。 */
            private fun deliver(event: DuskWebSocketEvent) {
                this@callbackFlow.deliverEvent(event)
            }
        }
        // OkHttp 5 的 newWebSocket 内部直接创建调用、没有 Call.Factory 注入点，网络层改用拦截器补齐。
        val socket = network.webSocketClient.newWebSocket(request, listener)
        awaitClose { socket.cancel() }
    }
}

/** 有界阻塞投递一个 WebSocket 事件；线程被中断时恢复中断标记并放弃本次投递。 */
private fun ProducerScope<DuskWebSocketEvent>.deliverEvent(event: DuskWebSocketEvent) {
    try {
        trySendBlocking(event)
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
    }
}
