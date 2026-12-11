/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:22
 * @version 2.0.0
 * @description: WebSocket 客户端
 *
 * 复用 [DuskNetwork] 的单一客户端与超时配置，把文本帧、二进制帧、打开与关闭原因
 * 统一建模为 [DuskWebSocketEvent]；收集协程取消时关闭连接，不留后台线程。
 */
package com.lzq.dusk.network.stream

import kotlinx.coroutines.channels.awaitClose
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
class DuskWebSocketClient(private val network: DuskNetwork) {
    /** 建立连接并持续投递帧事件；取消收集即关闭连接。 */
    fun connect(request: Request): Flow<DuskWebSocketEvent> = callbackFlow {
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(DuskWebSocketEvent.Opened(response.header("Sec-WebSocket-Protocol")))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                trySend(DuskWebSocketEvent.Text(text))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                trySend(DuskWebSocketEvent.Binary(bytes.toByteArray()))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                trySend(DuskWebSocketEvent.Closed(code, reason))
                channel.close()
            }

            override fun onFailure(webSocket: WebSocket, throwable: Throwable, response: Response?) {
                trySend(DuskWebSocketEvent.Failure(throwable))
                channel.close()
            }
        }
        val socket = network.client.newWebSocket(request, listener)
        awaitClose { socket.cancel() }
    }
}
