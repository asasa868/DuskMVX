/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:42
 * @version 2.0.0
 * @description: 内存键值存储测试替身
 *
 * 复用生产内存实现，额外暴露只读快照，便于断言写入结果；
 * 不依赖任何测试库。
 */
package com.lzq.dusk.testing.fakes

import androidx.annotation.AnyThread
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** 内存键值存储替身。 */
@AnyThread
class FakeKeyValueStore(initialValues: Map<String, String> = emptyMap()) : KeyValueStore {
    private val delegate = MemoryKeyValueStore(initialValues)

    /** 当前全部键值的只读快照。 */
    val values: StateFlow<Map<String, String>>
        get() = delegate.snapshot

    override suspend fun read(key: String): String? = delegate.read(key)

    override fun observe(key: String): Flow<String?> = delegate.observe(key)

    override suspend fun write(key: String, value: String) = delegate.write(key, value)

    override suspend fun remove(key: String) = delegate.remove(key)

    override suspend fun clear() = delegate.clear()

    override suspend fun writeAll(values: Map<String, String>) = delegate.writeAll(values)
}
