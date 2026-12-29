/**
 * @projectName com.lzq.dusk.debug.plugin
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:27"
 * @version 2.11.5
 * @description 调试本地存储只读浏览
 *
 * 只读取已经存在的 DataStore 与 Room 实例，不创建新实例、不重开已关闭数据库。
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.debug.data.DuskDataStoreEntry
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** 调试存储浏览辅助，是否允许读取由门面按当前生效状态传入。 */
internal object DebugStorageInspector {
    const val DEFAULT_ROW_LIMIT = 100
    private const val MAX_ROW_LIMIT = 500

    /** 已创建的 DataStore 名称；未启用时为空。 */
    fun dataStoreNames(enabled: Boolean): List<String> = when {
        !enabled -> emptyList()
        else -> DuskStorageRuntime.dataStoreSnapshot().keys.toList()
    }

    /** 读取指定 DataStore 的全部键值；未启用或名称不存在时为空。 */
    suspend fun dataStoreEntries(enabled: Boolean, name: String): List<DuskDataStoreEntry> {
        if (!enabled) return emptyList()
        val store = DuskStorageRuntime.dataStoreSnapshot()[name] ?: return emptyList()
        return withContext(Dispatchers.IO) {
            store.data.first().asMap()
                .map { (key, value) ->
                    DuskDataStoreEntry(
                        key = key.name,
                        value = dataStoreText(value),
                        type = dataStoreType(value),
                    )
                }
                .sortedBy { it.key }
        }
    }

    /** 已登记的 Room 数据库名称；未启用时为空。 */
    fun roomDatabaseNames(enabled: Boolean): List<String> = when {
        !enabled -> emptyList()
        else -> DuskStorageRuntime.databaseSnapshot().keys.toList()
    }

    /** 指定数据库的业务表；未启用或数据库未登记时为空。 */
    fun roomTables(enabled: Boolean, name: String): List<String> {
        if (!enabled) return emptyList()
        return tableNames(name)
    }

    /** 直接读取指定数据库的业务表，供导出在已确认启用后枚举。 */
    fun tableNames(name: String): List<String> =
        runCatching { DuskStorageRuntime.debugTables(name) }.getOrDefault(emptyList())

    /**
     * 读取指定表的前 [limit] 行。
     *
     * BLOB 只显示字节数，NULL 显示为 `null`；表名必须来自 sqlite_master 枚举结果，
     * 避免把外部输入直接拼进 SQL。
     */
    fun roomRows(
        enabled: Boolean,
        name: String,
        table: String,
        limit: Int = DEFAULT_ROW_LIMIT,
    ): List<Map<String, String?>> {
        if (!enabled) return emptyList()
        val bounded = when {
            limit <= 0 -> DEFAULT_ROW_LIMIT
            else -> limit.coerceAtMost(MAX_ROW_LIMIT)
        }
        return runCatching { DuskStorageRuntime.debugRows(name, table, bounded) }.getOrDefault(emptyList())
    }

    private fun dataStoreText(value: Any): String = when (value) {
        is Set<*> -> value.joinToString(",")
        else -> value.toString()
    }

    private fun dataStoreType(value: Any): String = when (value) {
        is Boolean -> "Boolean"
        is Int -> "Int"
        is Long -> "Long"
        is Float -> "Float"
        is Double -> "Double"
        is String -> "String"
        is Set<*> -> "Set"
        else -> value::class.simpleName ?: "Unknown"
    }
}
