/**
 * @projectName com.lzq.dusk.debug.plugin
 * @author Lzq
 * @date Created by Lzq on 2026/12/27 10:00
 * @version 2.11.3
 * @description 维护抓包记录的双重容量边界与字符串载荷估算
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.debug.network.DuskNetworkRecord
import java.util.ArrayDeque
import java.util.Collections

/** 调用方持有原锁，保证容量计算和代次接纳与门面状态修改原子化。 */
internal class CaptureBuffer {
    private val payloadSizes = ArrayDeque<Long>()
    var estimatedPayloadBytes: Long = 0
        private set

    fun clear() {
        payloadSizes.clear()
        estimatedPayloadBytes = 0
    }

    fun append(
        current: List<DuskNetworkRecord>,
        record: DuskNetworkRecord,
        limit: Int,
        payloadBudgetBytes: Long,
    ): List<DuskNetworkRecord> {
        val payloadBytes = payloadBytes(record)
        var evicted = 0
        while (current.size - evicted > 0 &&
            (current.size - evicted >= limit || estimatedPayloadBytes + payloadBytes > payloadBudgetBytes)
        ) {
            estimatedPayloadBytes -= payloadSizes.removeFirst()
            evicted++
        }
        val retained = if (evicted == 0) current else current.drop(evicted)
        if (payloadBytes > payloadBudgetBytes) {
            return Collections.unmodifiableList(retained)
        }
        payloadSizes.addLast(payloadBytes)
        estimatedPayloadBytes += payloadBytes
        return Collections.unmodifiableList(retained + record)
    }

    // 只计算保留的字符串载荷，不包含对象头、集合与运行时堆开销。
    private fun payloadBytes(record: DuskNetworkRecord): Long {
        fun String.utf8Bytes(): Long = toByteArray(Charsets.UTF_8).size.toLong()
        var bytes = record.method.utf8Bytes() + record.url.utf8Bytes() +
            (record.bodyPreview?.utf8Bytes() ?: 0L)
        record.requestHeaders.forEach { (key, value) -> bytes += key.utf8Bytes() + value.utf8Bytes() }
        record.responseHeaders.forEach { (key, value) -> bytes += key.utf8Bytes() + value.utf8Bytes() }
        return bytes
    }
}
