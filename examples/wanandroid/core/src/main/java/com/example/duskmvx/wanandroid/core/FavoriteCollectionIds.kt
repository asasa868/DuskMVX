/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 站外收藏记录编号的持久映射
 *
 * 收藏记录编号跨进程保留；会话切换时递增代次并丢弃旧账号的在途写回，避免编号串用。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.read
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 站外收藏返回的记录编号。
 *
 * 取消收藏必须使用收藏记录编号而不是文章编号；编号跨进程保留，
 * 没有持久化实现时退化为进程内映射，行为与 2.0 保持一致。
 */
class FavoriteCollectionIds(
    private val store: KeyValueStore? = null,
    private val scope: CoroutineScope? = null,
) {
    private val lock = Any()
    private val values = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val writer = scope?.let(::WanSerialWriter)

    /** 会话代次：清理时自增，用于丢弃清理前发起的在途保存与恢复，防止旧账号编号复活。 */
    @Volatile
    private var generation: Long = 0L

    /** 当前会话代次，供在途收藏请求结束写回编号时核对。 */
    fun session(): Long = generation

    /** 从持久化存储恢复；读取期间若已切换会话则丢弃结果。 */
    suspend fun hydrate() = hydrate(strict = false)

    /** 启动关键路径：读取或解码失败直接上抛，不把损坏数据当作空映射。 */
    suspend fun hydrateOrThrow() = hydrate(strict = true)

    private suspend fun hydrate(strict: Boolean) {
        val target = store ?: return
        val session = generation
        // 先等已排队的清理写入落盘，避免读到切换账号前的旧文件。
        flush()
        if (session != generation) return
        val raw = if (strict) {
            target.read(KEY)
        } else {
            runCatching { target.read(KEY) }.getOrNull()
        } ?: return
        val restored = if (strict) {
            WanJson.decodeFromString(MAP_SERIALIZER, raw)
        } else {
            runCatching { WanJson.decodeFromString(MAP_SERIALIZER, raw) }.getOrDefault(emptyMap())
        }
        synchronized(lock) {
            if (session != generation) return
            // 同会话内已保存的编号优先于落盘快照，避免覆盖读取期间的新结果。
            values.value = restored + values.value
        }
    }

    /** 读取某篇文章的收藏记录编号。 */
    fun id(identity: String): Int? = values.value[identity]

    /**
     * 记录服务端返回的收藏记录编号。
     *
     * @param identity 文章身份。
     * @param id 服务端返回的收藏记录编号，非正数忽略。
     * @param session 请求发起时的会话代次，与当前不一致时丢弃旧账号结果。
     * @return 是否实际写入。
     */
    fun save(identity: String, id: Int, session: Long = generation): Boolean {
        if (id <= 0) return false
        synchronized(lock) {
            if (session != generation) return false
            values.value = values.value + (identity to id)
            persistLocked()
        }
        return true
    }

    /** 会话切换时清空，避免新账号复用旧记录编号。 */
    fun clear() {
        synchronized(lock) {
            generation++
            values.value = emptyMap()
            persistLocked()
        }
    }

    /** 等待挂起的写入完成。 */
    suspend fun flush() {
        writer?.flush()
    }

    /** 在临界区内生成快照并按调用顺序串行落盘。 */
    private fun persistLocked() {
        val target = store ?: return
        val activeWriter = writer ?: return
        val text = WanJson.encodeToString(MAP_SERIALIZER, values.value)
        activeWriter.submit { target.write(KEY, text) }
    }

    private companion object {
        /** 持久化键名。 */
        const val KEY = "favorite-collection-ids"

        /** 编号映射序列化器。 */
        val MAP_SERIALIZER = MapSerializer(String.serializer(), Int.serializer())
    }
}
