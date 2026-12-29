/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 09:40
 * @version 2.1.0
 * @description: 基于键值存储的功能开关缓存适配器
 *
 * 开关快照整体编码为单键 JSON 字符串，损坏或非对象内容按空快照处理，
 * 保证开关读取不会因历史脏数据阻断启动；`core` 仍不反向依赖 `storage`。
 */
package com.lzq.dusk.storage.keyvalue

import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.state.FeatureFlagStore
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 用 [KeyValueStore] 承载功能开关快照。
 *
 * @param store 底层键值存储。
 * @param key 快照占用的键名，不得为空白。
 */
class KeyValueStoreFeatureFlagStore(
    private val store: KeyValueStore,
    private val key: String = DEFAULT_KEY,
) : FeatureFlagStore {
    init {
        require(key.isNotBlank()) {
            DuskErrorText.resolveKey("dusk_error_storage_feature_flag_cache_key_required")
        }
    }

    private val json = Json

    /**
     * 读取缓存快照。
     *
     * 键不存在、内容损坏或不是「字符串到字符串」的对象时返回空快照。
     */
    override suspend fun read(): Map<String, String> {
        val raw = store.read(key) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, String>>(raw)
        } catch (error: SerializationException) {
            emptyMap()
        }
    }

    /** 把快照整体写入单键，失败时抛出异常。 */
    override suspend fun write(values: Map<String, String>) {
        store.write(key, json.encodeToString(values))
    }

    companion object {
        /** 默认快照键名。 */
        const val DEFAULT_KEY: String = "dusk.feature_flags"
    }
}
