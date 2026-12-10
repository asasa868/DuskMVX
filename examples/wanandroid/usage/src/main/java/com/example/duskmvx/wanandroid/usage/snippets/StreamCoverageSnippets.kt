/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:03
 * @version 1.7.0
 * @description: SSE 与 WebSocket 配置覆盖示例
 *
 * 覆盖流式配置、策略与默认实现的公开成员。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import com.lzq.dawn.sseClient.SseConfig
import com.lzq.dawn.webSocket.DefaultWebSocketStrategy
import com.lzq.dawn.webSocket.WebSocketClient
import com.lzq.dawn.webSocket.WebSocketConfig
import com.lzq.dawn.webSocket.WebSocketStrategy
import okhttp3.Response
import okhttp3.WebSocket
import okio.ByteString

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:40
 * @version 1.7.0
 * @description: 事件流请求头与双向消息配置、默认策略委托的补充片段
 *
 * 事件流请求头在每次请求中原样应用；双向消息的连接超时、重试与队列容量
 * 都在构造客户端前确定；默认策略为 final 类，扩展行为用接口委托完成。
 */

// region snippet:coverage.stream-config
/** 事件流请求头随每次请求发送，重连时仍保留。 */
fun sseConfigSurface(): SseConfig {
    val config = SseConfig(
        url = "https://127.0.0.1/sse",
        headers = mapOf("X-Demo" to "1"),
        maxRetry = 1,
        retryDelayMillis = 200,
    )
    check(config.headers["X-Demo"] == "1")
    return config
}

/** 双向消息的连接、重试与队列配置；读取后交给 withClient。 */
fun webSocketConfigSurface(): WebSocketConfig {
    val connection = WebSocketConfig.ConnectionConfig(connectTimeout = 5, readTimeout = 4, writeTimeout = 4)
    val config = WebSocketConfig(
        connectionConfig = connection,
        retryConfig = WebSocketConfig.RetryConfig(retryInterval = 200, maxRetries = 1, backoffMultiplier = 1.0),
        messageQueueCapacity = 8,
    )
    check(config.connectionConfig === connection)
    check(config.messageQueueCapacity == 8)
    check(config.connectionConfig.connectTimeout == 5L)
    check(config.connectionConfig.readTimeout == 4L)
    check(config.connectionConfig.writeTimeout == 4L)
    return config
}

/** 默认策略是 final 类；需要追加行为时实现接口并委托，而不是继承。 */
class SnippetDelegatingStrategy(
    private val delegate: WebSocketStrategy = DefaultWebSocketStrategy(),
) : WebSocketStrategy {
    override fun setWebSocketClient(webSocketClient: WebSocketClient) = delegate.setWebSocketClient(webSocketClient)

    override suspend fun handleOpen(webSocket: WebSocket, response: Response) = delegate.handleOpen(webSocket, response)

    override suspend fun handleMessage(webSocket: WebSocket, text: String) = delegate.handleMessage(webSocket, text)

    override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) =
        delegate.handleMessageBytes(webSocket, bytes)

    override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) =
        delegate.handleClosing(webSocket, code, reason)

    override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
        delegate.handleFailure(webSocket, t, response)
}
// endregion snippet:coverage.stream-config
