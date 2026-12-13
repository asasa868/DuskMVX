/**
 * @projectName com.example.duskmvx.wanandroid.benchmark
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: MMKV 键值存储适配
 *
 * 把 MMKV 的同步 mmap 读写适配成框架的 [KeyValueStore] 契约，仅用于基准对照，
 * 不进入 `:dusk`，也不作为示例 app 的默认存储实现。
 */
package com.example.duskmvx.wanandroid.benchmark

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.tencent.mmkv.MMKV

/**
 * MMKV 适配实现。
 *
 * MMKV 的写入立即落到 mmap，不存在 DataStore 那样的异步事务；
 * `observe` 沿用契约默认实现（订阅时读一次快照），因为基准只比较读写成本。
 *
 * @param mmkv 已初始化的 MMKV 实例，生命周期由调用方持有。
 */
// region snippet:recipes.mmkv-store
class MmkvKeyValueStore(private val mmkv: MMKV) : KeyValueStore {
    override suspend fun read(key: String): String? = mmkv.decodeString(key)

    override suspend fun write(key: String, value: String) {
        require(key.isNotBlank()) { "键名不得为空" }
        check(mmkv.encode(key, value)) { "MMKV 写入失败：$key" }
    }

    override suspend fun remove(key: String) {
        mmkv.removeValueForKey(key)
    }

    override suspend fun clear() {
        mmkv.clearAll()
    }
}
// endregion snippet:recipes.mmkv-store
