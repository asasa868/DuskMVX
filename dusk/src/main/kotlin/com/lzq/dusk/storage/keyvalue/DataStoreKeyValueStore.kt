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

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * DataStore 适配实现。
 *
 * @param dataStore 宿主或框架提供的 Preferences DataStore。
 */
class DataStoreKeyValueStore(private val dataStore: DataStore<Preferences>) : KeyValueStore {
    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override suspend fun read(key: String): String? = safeData.first()[preferencesKey(key)]

    override fun observe(key: String): Flow<String?> =
        safeData.map { it[preferencesKey(key)] }.distinctUntilChanged()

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
        dataStore.edit { preferences ->
            values.forEach { (key, value) -> preferences[preferencesKey(key)] = value }
        }
    }

    private companion object {
        /** 把字符串键转换为 Preferences 键，空键在入口处直接拒绝。 */
        fun preferencesKey(key: String): Preferences.Key<String> {
            require(key.isNotBlank()) { "键名不得为空" }
            return stringPreferencesKey(key)
        }
    }
}
