/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 目的地结果邮箱
 *
 * 按目的地条目标识排队保存回传结果：先到的结果先被消费，消费即出队；
 * 结果集合可序列化为字符串快照，交给 `rememberSaveable` 后随 SavedState 在进程重建后恢复。
 */
package com.lzq.dusk.navigation.controller

import androidx.compose.runtime.saveable.listSaver
import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * 保存「投递给某个目的地、尚未被消费」的结果队列。
 *
 * 线程安全：内部以单锁保护队列，可在任意线程投递与消费。
 */
internal class DuskNavResultStore(initial: Map<String, List<DuskRouteResult>> = emptyMap()) {
    private val lock = Any()
    private val pending = LinkedHashMap<String, ArrayDeque<DuskRouteResult>>()

    /** 版本号用于唤醒等待者，避免投递与挂起之间的丢失唤醒。 */
    private val version = MutableStateFlow(0L)

    init {
        restore(initial)
    }

    /** 向指定目的地投递一个结果，排在已有结果之后。 */
    fun publish(targetKey: String, result: DuskRouteResult) {
        synchronized(lock) {
            pending.getOrPut(targetKey) { ArrayDeque() }.addLast(result)
        }
        version.value += 1L
    }

    /** 取出指定目的地最早的一个结果，没有时返回空值。 */
    fun take(targetKey: String): DuskRouteResult? = synchronized(lock) {
        val queue = pending[targetKey] ?: return null
        val result = queue.removeFirstOrNull()
        if (queue.isEmpty()) pending.remove(targetKey)
        result
    }

    /** 挂起等待指定目的地的下一个结果；已被消费的结果不会重复返回。 */
    suspend fun await(targetKey: String): DuskRouteResult {
        while (true) {
            take(targetKey)?.let { return it }
            val seen = version.value
            // 在读取版本号与挂起之间可能刚投递，这里再取一次避免丢失唤醒。
            take(targetKey)?.let { return it }
            version.first { it != seen }
        }
    }

    /** 导出可保存的队列快照，供 SavedState 持久化。 */
    fun snapshot(): Map<String, List<DuskRouteResult>> = synchronized(lock) {
        pending.mapValues { entry -> entry.value.toList() }
    }

    /** 从快照恢复队列，已存在的同类结果会追加在其后。 */
    fun restore(values: Map<String, List<DuskRouteResult>>) {
        synchronized(lock) {
            values.forEach { (key, results) ->
                if (results.isNotEmpty()) pending.getOrPut(key) { ArrayDeque() }.addAll(results)
            }
        }
    }

    internal companion object {
        /**
         * SavedState 持久化器。
         *
         * 每条结果编码为「目标长度:目标 + 键长度:键 + 载荷标记+载荷」：长度前缀让任意字符
         * （包括 NUL）都能完整往返，载荷作为剩余部分原样保留；空载荷用 "0" 标记，
         * 非空用 "1" 前缀，避免与空字符串混淆。
         */
        val Saver = listSaver<DuskNavResultStore, String>(
            save = { store ->
                store.snapshot().flatMap { (target, results) ->
                    results.map { result -> encode(target, result) }
                }
            },
            restore = { items ->
                val restored = LinkedHashMap<String, MutableList<DuskRouteResult>>()
                items.forEach { item ->
                    val decoded = decode(item) ?: return@forEach
                    restored.getOrPut(decoded.first) { mutableListOf() }
                        .add(DuskRouteResult(decoded.second, decoded.third))
                }
                DuskNavResultStore(restored)
            },
        )

        /** 编码一条结果：目标与键用长度前缀，载荷带空值标记。 */
        internal fun encode(target: String, result: DuskRouteResult): String {
            val payload = result.payload
            val encoded = if (payload == null) "0" else "1$payload"
            return "${target.length}:$target${result.key.length}:${result.key}$encoded"
        }

        /** 解码一条结果；格式非法时返回空值，单条丢弃而不是中止整次恢复。 */
        internal fun decode(item: String): Triple<String, String, String?>? {
            var index = 0
            fun readField(): String? {
                val colon = item.indexOf(':', index)
                if (colon <= index) return null
                val length = item.substring(index, colon).toIntOrNull() ?: return null
                if (length < 0) return null
                val start = colon + 1
                val end = start + length
                if (end > item.length) return null
                index = end
                return item.substring(start, end)
            }
            val target = readField() ?: return null
            val key = readField() ?: return null
            val encoded = item.substring(index)
            if (encoded.isEmpty()) return null
            val payload = when (encoded[0]) {
                '0' -> null
                '1' -> encoded.substring(1)
                else -> return null
            }
            return Triple(target, key, payload)
        }
    }
}
