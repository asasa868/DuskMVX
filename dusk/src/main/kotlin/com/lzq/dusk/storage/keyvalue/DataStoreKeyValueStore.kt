/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:58
 * @version 2.0.0
 * @description: DataStore 键值存储适配
 *
 * 把 `DataStore<Preferences>` 适配为 [KeyValueStore]：读取为一次性快照，
 * 观察为持续数据流，批量写入在单次 `edit` 事务内完成。
 */
package com.lzq.dusk.storage.keyvalue

import androidx.annotation.AnyThread
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * DataStore 适配实现。
 *
 * 读取与观察会传播存储异常，键不存在才返回空值。
 *
 * @param dataStore 宿主或框架提供的 Preferences DataStore。
 */
@AnyThread
class DataStoreKeyValueStore(private val dataStore: DataStore<Preferences>) : KeyValueStore {
    override suspend fun read(key: String): String? = dataStore.data.first()[preferencesKey(key)]

    override fun observe(key: String): Flow<String?> =
        dataStore.data.map { it[preferencesKey(key)] }.distinctUntilChanged()

    override suspend fun write(key: String, value: String) {
        dataStore.edit { preferences -> preferences[preferencesKey(key)] = value }
    }

    override suspend fun remove(key: String) {
        dataStore.edit { preferences -> preferences.remove(preferencesKey(key)) }
    }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    override suspend fun writeAll(values: Map<String, String>) {
        editKeys(values, emptySet())
    }

    internal suspend fun editKeys(values: Map<String, String>, removals: Set<String>) {
        dataStore.edit { preferences ->
            removals.forEach { preferences.remove(preferencesKey(it)) }
            values.forEach { (key, value) -> preferences[preferencesKey(key)] = value }
        }
    }

    private companion object {
        /** 把字符串键转换为 Preferences 键，空键在入口处直接拒绝。 */
        fun preferencesKey(key: String): Preferences.Key<String> {
            require(key.isNotBlank()) { DuskErrorText.resolveKey("dusk_error_storage_key_required") }
            return stringPreferencesKey(key)
        }
    }
}

/** 内置存储按事务提交；宿主自定义实现沿用原有的批量写入与删除契约。 */
internal suspend fun KeyValueStore.editKeys(values: Map<String, String>, removals: Set<String>) {
    when (this) {
        is DataStoreKeyValueStore -> editKeys(values, removals)
        is EncryptedKeyValueStore -> editKeys(values, removals)
        is MemoryKeyValueStore -> editKeys(values, removals)
        else -> {
            if (values.isNotEmpty()) writeAll(values)
            removals.forEach { remove(it) }
        }
    }
}
