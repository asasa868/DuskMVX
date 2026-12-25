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
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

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

/** 旧版以数组位置区分字段，新版只在显式更新时写入带版本的具名记录。 */
private object RecordCodec {
    private const val VERSION = 1

    fun encode(records: List<Record>): String {
        val items = JSONArray()
        records.forEach { record ->
            items.put(JSONObject().put("id", record.id).put("title", record.title))
        }
        return JSONObject().put("version", VERSION).put("items", items).toString()
    }

    fun decode(source: String): List<Record> {
        val reader = JSONTokener(source)
        val root = reader.nextValue()
        if (reader.nextClean().code != 0) throw JSONException("记录分区包含多余内容")
        val items = when (root) {
            is JSONArray -> root
            is JSONObject -> {
                if (root.opt("version") != VERSION) throw JSONException("不支持的记录分区版本")
                root.optJSONArray("items") ?: throw JSONException("记录分区缺少条目列表")
            }
            else -> throw JSONException("记录分区格式错误")
        }
        return buildList {
            for (index in 0 until items.length()) {
                val record = if (root is JSONArray) {
                    items.optJSONArray(index)?.let { row -> record(row.opt(0), row.opt(1)) }
                } else {
                    items.optJSONObject(index)?.let { row -> record(row.opt("id"), row.opt("title")) }
                }
                if (record != null) add(record) else Log.w("RecordStore", "跳过无效记录，序号为 $index")
            }
        }
    }

    private fun record(id: Any?, title: Any?): Record? {
        if (id !is String || id.isBlank() || title !is String || title.isBlank()) return null
        return Record(id, title)
    }
}

/**
 * 后台读取小型列表，跳过损坏条目，读取本身不改写偏好文件。
 * @throws JSONException 分区整体无法解析或版本未知时拒绝打开，保留原始快照。
 */
suspend fun preferenceRecords(context: Context, partition: String): RecordStore = withContext(Dispatchers.IO) {
    require(partition.isNotBlank())
    val preferences = context.applicationContext.getSharedPreferences("dusk_ui_records", Context.MODE_PRIVATE)
    val data = MemoryRecords(preferences.getString(partition, null)?.let(RecordCodec::decode).orEmpty())
    object : RecordStore {
        override val items = data.items

        override fun update(transform: (List<Record>) -> List<Record>) = data.update { previous ->
            val next = transform(previous)
            preferences.edit().putString(partition, RecordCodec.encode(next)).apply()
            next
        }
    }
}
