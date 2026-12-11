/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:35
 * @version 2.0.0
 * @description: 可替换的协程键值存储契约
 *
 * 契约零三方绑定：DataStore、内存实现或宿主自研实现都可以接入。
 * 新增的观察与批量写入都提供默认实现，既有实现无需改动即可编译。
 */
package com.lzq.dusk.storage.keyvalue

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** 定义文本键值持久化边界，具体实现自行决定加密与事务策略。 */
interface KeyValueStore {
    /** 读取键对应的文本，不存在时返回空值。 */
    suspend fun read(key: String): String?

    /** 写入键值，失败时抛出异常。 */
    suspend fun write(key: String, value: String)

    /** 移除键，键不存在时视为已完成。 */
    suspend fun remove(key: String)

    /** 清空此存储实例管理的全部键值。 */
    suspend fun clear()

    /**
     * 观察单个键的变化。
     *
     * 默认实现只在订阅时读取一次快照；具备响应式能力的实现应覆盖此方法，
     * 在数据变化时继续发射新值。
     */
    fun observe(key: String): Flow<String?> = flow { emit(read(key)) }

    /**
     * 批量写入。
     *
     * 默认实现逐条写入，不保证原子性；具备事务能力的实现应覆盖此方法。
     */
    suspend fun writeAll(values: Map<String, String>) {
        values.forEach { (key, value) -> write(key, value) }
    }
}
