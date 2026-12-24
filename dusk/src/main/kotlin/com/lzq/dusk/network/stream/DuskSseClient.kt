/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:14
 * @version 2.0.0
 * @description: 服务端事件流客户端
 *
 * 复用 [DuskNetwork] 的单一客户端与超时配置，以冷流逐事件投递；
 * 连接请求经网络统一入口发出，域名容灾与调试 Base URL 覆盖同样生效；
 * 收集协程取消时立即取消底层 `Call` 并关闭响应，绝不留悬挂连接。
 */
package com.lzq.dusk.network.stream

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import com.lzq.dusk.network.http.DuskHttpStatusException
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkTimeoutException

/** 一条服务端事件。 */
data class DuskSseEvent(
    /** 事件标识（SSE last event ID），服务端从未提供或已用空 id 清空时为空。 */
    val id: String? = null,
    /** 事件类型，默认为 `message` 时为空。 */
    val event: String? = null,
    /** 事件数据，多行数据以换行拼接。 */
    val data: String,
)

/**
 * SSE 客户端。
 *
 * @param network 已配置的客户端包装。
 * @param ioDispatcher 阻塞读取使用的调度器。
 */
class DuskSseClient(
    private val network: DuskNetwork,
    private val ioDispatcher: CoroutineDispatcher = network.configuration.ioDispatcher,
) {
    /** 连接到事件流并逐事件投递；取消收集即取消连接。 */
    fun events(request: Request): Flow<DuskSseEvent> = channelFlow {
        // 经网络统一调用工厂发起请求，与普通接口一样享受容灾切换与调试 Base URL 覆盖。
        val call = network.effectiveCallFactory.newCall(request)
        val watchdog = launch {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            withContext(ioDispatcher) {
                call.execute().use { current ->
                    if (!current.isSuccessful) {
                        throw DuskHttpStatusException(current.code, "SSE 连接失败：HTTP ${current.code}")
                    }
                    current.body.source().use { source -> readEvents(source, this@channelFlow) }
                }
            }
        } catch (timeout: SocketTimeoutException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException("SSE 读取超时", timeout)
        } catch (timeout: InterruptedIOException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException("SSE 调用超时", timeout)
        } catch (closed: IOException) {
            // 收集方取消后主动关闭 socket 会抛出读写异常，这不是业务失败。
            if (currentCoroutineContext().isActive) throw closed
        } finally {
            watchdog.cancel()
            call.cancel()
        }
    }

    private suspend fun readEvents(source: okio.BufferedSource, channel: ProducerScope<DuskSseEvent>) {
        // SSE 规范：last event ID 跨事件保留，直到服务端发送新的 id 或空 id 才改变。
        var lastEventId: String? = null
        var event: String? = null
        val data = StringBuilder()
        var hasData = false

        /** 处理空行：有 data（含空 data 行）时派发事件；无 data 时只清理 event 类型，last event ID 保留。 */
        suspend fun dispatch() {
            if (!hasData) {
                event = null
                return
            }
            val payload = data.toString()
            channel.send(DuskSseEvent(lastEventId, event, payload))
            data.setLength(0)
            hasData = false
            event = null
        }

        while (true) {
            val line = source.readUtf8Line() ?: break
            when {
                line.isEmpty() -> dispatch()
                line.startsWith(":") -> Unit
                else -> {
                    val separator = line.indexOf(':')
                    val field = if (separator >= 0) line.substring(0, separator) else line
                    val value = if (separator >= 0) line.substring(separator + 1).removePrefix(" ") else ""
                    when (field) {
                        "data" -> {
                            if (hasData) data.append('\n')
                            data.append(value)
                            hasData = true
                        }

                        "event" -> event = value
                        "id" -> if ('\u0000' !in value) lastEventId = value.ifEmpty { null }
                    }
                }
            }
        }
        dispatch()
    }
}
