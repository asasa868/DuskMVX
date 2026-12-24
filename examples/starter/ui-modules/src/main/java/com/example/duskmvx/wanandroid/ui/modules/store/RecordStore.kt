/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.store
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 本地有序条目存储
 *
 * 存储按用户和功能分区。默认实现使用应用私有偏好文件，调用方可换成数据库。
 */
package com.example.duskmvx.wanandroid.ui.modules.store

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class Record(val id: String, val title: String) {
    init { require(id.isNotBlank() && title.isNotBlank()) }
}

/** 每个分区共用一个实例，变更须按序应用。 */
interface RecordStore {
    val items: StateFlow<List<Record>>
    fun update(transform: (List<Record>) -> List<Record>)
}

class MemoryRecords(initial: List<Record> = emptyList()) : RecordStore {
    private val state = MutableStateFlow(initial.toList())
    override val items = state.asStateFlow()

    @Synchronized
    override fun update(transform: (List<Record>) -> List<Record>) {
        state.value = transform(state.value).toList()
    }
}

/** 小型列表使用偏好文件，首次加载和解析在后台完成。 */
suspend fun preferenceRecords(context: Context, partition: String): RecordStore = withContext(Dispatchers.IO) {
    require(partition.isNotBlank())
    val preferences = context.applicationContext.getSharedPreferences("dusk_ui_records", Context.MODE_PRIVATE)
    val array = JSONArray(preferences.getString(partition, "[]") ?: "[]")
    val data = MemoryRecords(List(array.length()) { index ->
        val row = array.getJSONArray(index)
        Record(row.getString(0), row.getString(1))
    })
    object : RecordStore {
        override val items = data.items

        override fun update(transform: (List<Record>) -> List<Record>) = data.update { previous ->
            val next = transform(previous)
            val encoded = JSONArray()
            next.forEach { encoded.put(JSONArray().put(it.id).put(it.title)) }
            preferences.edit().putString(partition, encoded.toString()).apply()
            next
        }
    }
}
