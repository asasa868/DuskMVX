/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:50
 * @version 2.0.0
 * @description: 内存键值存储
 *
 * 以不可变 Map 快照承载数据，读、写、观察全部线程安全；
 * 生产环境用于缓存或降级，测试中可直接替代持久化实现。
 */
package com.lzq.dusk.storage.keyvalue

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** 内存实现，数据在进程存活期间有效。 */
@AnyThread
class MemoryKeyValueStore(initialValues: Map<String, String> = emptyMap()) : KeyValueStore {
    private val state = MutableStateFlow(initialValues.toMap())

    /** 当前全部键值的只读快照。 */
    val snapshot: StateFlow<Map<String, String>> = state.asStateFlow()

    override suspend fun read(key: String): String? = state.value[key]

    override fun observe(key: String): Flow<String?> =
        state.map { it[key] }.distinctUntilChanged()

    override suspend fun write(key: String, value: String) {
        require(key.isNotBlank()) { DuskErrorText.resolveKey("dusk_error_storage_key_required") }
        state.update { it + (key to value) }
    }

    override suspend fun remove(key: String) {
        state.update { it - key }
    }

    override suspend fun clear() {
        state.value = emptyMap()
    }

    override suspend fun writeAll(values: Map<String, String>) {
        state.update { it + values }
    }

    internal suspend fun editKeys(values: Map<String, String>, removals: Set<String>) {
        state.update { (it - removals) + values }
    }
}
