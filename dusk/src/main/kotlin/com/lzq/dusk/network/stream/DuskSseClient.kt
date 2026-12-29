/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:14
 * @version 2.0.0
 * @description: 服务端事件流客户端
 *
 * 复用 [DuskNetwork] 的单一客户端与超时配置，以冷流逐事件投递；
 * 连接请求经网络统一入口发出，域名容灾与调试 Base URL 覆盖同样生效；
 * 单行、事件累积数据和字段字节数均有上限，超限立即终止流并取消底层调用；
 * 收集协程取消时立即取消底层 `Call` 并关闭响应，绝不留悬挂连接。
 */
package com.lzq.dusk.network.stream

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.network.DuskCallCancellation
import com.lzq.dusk.network.http.DuskHttpStatusException
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkTimeoutException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import okio.BufferedSource

/** SSE 单行字节上限：1 MiB。 */
internal const val SSE_MAX_LINE_BYTES: Int = 1024 * 1024

/** SSE 单事件累积 data 字节上限：4 MiB。 */
internal const val SSE_MAX_EVENT_DATA_BYTES: Int = 4 * 1024 * 1024

/** SSE 字段名及 id/event 字段值字节上限：64 KiB。 */
internal const val SSE_MAX_FIELD_BYTES: Int = 64 * 1024

private const val SSE_LINE_FEED: Byte = '\n'.code.toByte()
private const val SSE_CARRIAGE_RETURN: Byte = '\r'.code.toByte()
private const val SSE_LINE_LIMIT_KEY = "dusk_error_sse_line_limit_exceeded"
private const val SSE_EVENT_DATA_LIMIT_KEY = "dusk_error_sse_event_data_limit_exceeded"
private const val SSE_FIELD_NAME_LIMIT_KEY = "dusk_error_sse_field_name_limit_exceeded"
private const val SSE_FIELD_VALUE_LIMIT_KEY = "dusk_error_sse_field_value_limit_exceeded"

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
@AnyThread
class DuskSseClient(
    private val network: DuskNetwork,
    private val ioDispatcher: CoroutineDispatcher = network.configuration.ioDispatcher,
) {
    /** 连接到事件流并逐事件投递；取消收集即取消连接。 */
    fun events(request: Request): Flow<DuskSseEvent> = channelFlow {
        // 经网络统一调用工厂发起请求，与普通接口一样享受容灾切换与调试 Base URL 覆盖。
        val call = network.effectiveCallFactory.newCall(request)
        val registration = DuskCallCancellation().register(call)
        try {
            withContext(ioDispatcher) {
                call.execute().use { current ->
                    if (!current.isSuccessful) {
                        throw DuskHttpStatusException.fromKey(
                            current.code,
                            DuskErrorKey("dusk_error_sse_connection_failed_http"),
                            current.code,
                        )
                    }
                    current.body.source().use { source -> readEvents(source, this@channelFlow) }
                }
            }
        } catch (timeout: SocketTimeoutException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException.fromKey(
                DuskErrorKey("dusk_error_sse_read_timed_out"),
                cause = timeout,
            )
        } catch (timeout: InterruptedIOException) {
            if (!currentCoroutineContext().isActive) return@channelFlow
            throw DuskNetworkTimeoutException.fromKey(
                DuskErrorKey("dusk_error_sse_call_timed_out"),
                cause = timeout,
            )
        } catch (closed: IOException) {
            // 收集方取消后主动关闭 socket 会抛出读写异常，这不是业务失败。
            if (currentCoroutineContext().isActive) throw closed
        } finally {
            registration.detach()
            call.cancel()
        }
    }

    private suspend fun readEvents(source: BufferedSource, channel: ProducerScope<DuskSseEvent>) {
        // SSE 规范：last event ID 跨事件保留，直到服务端发送新的 id 或空 id 才改变。
        var lastEventId: String? = null
        var event: String? = null
        val data = StringBuilder()
        var hasData = false
        var dataBytes = 0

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
            dataBytes = 0
            event = null
        }

        while (true) {
            val line = source.readBoundedSseLine() ?: break
            when {
                line.isEmpty() -> dispatch()
                line.startsWith(":") -> Unit
                else -> {
                    val separator = line.indexOf(':')
                    val field = if (separator >= 0) line.substring(0, separator) else line
                    val value = if (separator >= 0) line.substring(separator + 1).removePrefix(" ") else ""
                    val fieldBytes = field.utf8ByteCount()
                    if (fieldBytes > SSE_MAX_FIELD_BYTES) {
                        throw sseLimitExceeded(SSE_FIELD_NAME_LIMIT_KEY, fieldBytes.toLong(), SSE_MAX_FIELD_BYTES)
                    }
                    when (field) {
                        "data" -> {
                            val valueBytes = value.utf8ByteCount()
                            val separatorBytes = if (hasData) 1 else 0
                            val nextBytes = dataBytes.toLong() + separatorBytes.toLong() + valueBytes.toLong()
                            if (nextBytes > SSE_MAX_EVENT_DATA_BYTES) {
                                throw sseLimitExceeded(SSE_EVENT_DATA_LIMIT_KEY, nextBytes, SSE_MAX_EVENT_DATA_BYTES)
                            }
                            if (hasData) data.append('\n')
                            data.append(value)
                            hasData = true
                            dataBytes = nextBytes.toInt()
                        }

                        "event" -> {
                            requireFieldLength("event", value)
                            event = value
                        }

                        "id" -> {
                            requireFieldLength("id", value)
                            if ('\u0000' !in value) lastEventId = value.ifEmpty { null }
                        }
                    }
                }
            }
        }
        dispatch()
    }

    private fun requireFieldLength(field: String, value: String) {
        val bytes = value.utf8ByteCount()
        if (bytes > SSE_MAX_FIELD_BYTES) {
            throw sseLimitExceeded(SSE_FIELD_VALUE_LIMIT_KEY, bytes.toLong(), SSE_MAX_FIELD_BYTES, field)
        }
    }
}

/**
 * 按字节读取一行 SSE 文本，不先调用无界 `readUtf8Line()`。
 *
 * 允许换行前保留一个 CR 字节，因此等待 LF 时缓冲区最多读取到上限加一字节；
 * 超限时直接失败，不截断内容、不投递半条事件。
 */
private fun BufferedSource.readBoundedSseLine(): String? {
    val buffer = this.buffer
    while (true) {
        val newlineIndex = buffer.indexOf(SSE_LINE_FEED)
        if (newlineIndex != -1L) {
            val hasCarriageReturn = newlineIndex > 0L && buffer[newlineIndex - 1L] == SSE_CARRIAGE_RETURN
            val contentBytes = if (hasCarriageReturn) newlineIndex - 1L else newlineIndex
            if (contentBytes > SSE_MAX_LINE_BYTES) {
                throw sseLimitExceeded(SSE_LINE_LIMIT_KEY, contentBytes, SSE_MAX_LINE_BYTES)
            }
            val line = buffer.readUtf8(contentBytes)
            if (hasCarriageReturn) buffer.readByte()
            buffer.readByte()
            return line
        }
        if (buffer.size > SSE_MAX_LINE_BYTES + 1L) {
            throw sseLimitExceeded(SSE_LINE_LIMIT_KEY, buffer.size, SSE_MAX_LINE_BYTES)
        }
        val bufferedBytes = buffer.size
        if (!request(bufferedBytes + 1L)) {
            if (bufferedBytes == 0L) return null
            if (bufferedBytes > SSE_MAX_LINE_BYTES) {
                throw sseLimitExceeded(SSE_LINE_LIMIT_KEY, bufferedBytes, SSE_MAX_LINE_BYTES)
            }
            return buffer.readUtf8(bufferedBytes)
        }
    }
}

private fun String.utf8ByteCount(): Int = toByteArray(Charsets.UTF_8).size

private fun sseLimitExceeded(
    errorKey: String,
    actualBytes: Long,
    limitBytes: Int,
    field: String? = null,
): IOException = IOException(
    if (field == null) {
        DuskErrorText.resolveKey(errorKey, actualBytes, limitBytes)
    } else {
        DuskErrorText.resolveKey(errorKey, field, actualBytes, limitBytes)
    },
)
