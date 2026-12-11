/**
 * @projectName com.example.dusk.consumer21
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 23:18
 * @version 2.1.0
 * @description: 功能开关示例
 *
 * 生效值按「调试覆盖 > 远端 > 本地缓存 > 默认值」合并；
 * 本地缓存由 `storage` 包的 `KeyValueStoreFeatureFlagStore` 承载，`core` 不反向依赖存储实现。
 */
package com.example.dusk.consumer21

import com.lzq.dusk.core.state.FeatureFlagSource
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStoreFeatureFlagStore

// region snippet:flags.build
/** 无参形态：只有默认值与本地缓存；没有远端来源时 `refresh` 直接视为成功。 */
fun localFeatureFlags(store: KeyValueStore, clock: DuskClock): FeatureFlags = FeatureFlags(
    defaults = mapOf("offline_reading" to "true", "image_mode" to "auto"),
    store = KeyValueStoreFeatureFlagStore(store),
    clock = clock,
)

/** 有参形态：接入远端配置，四层来源按优先级合并。 */
fun remoteFeatureFlags(
    store: KeyValueStore,
    clock: DuskClock,
    defaults: Map<String, String>,
    fetch: suspend () -> Map<String, String>,
): FeatureFlags = FeatureFlags(
    defaults = defaults,
    store = KeyValueStoreFeatureFlagStore(store, key = "consumer21.flags"),
    source = FeatureFlagSource { fetch() },
    clock = clock,
)
// endregion

// region snippet:flags.read
/**
 * 启动加载与读取。
 *
 * `load()` 先读本地缓存再拉远端；远端失败只返回失败结果，不会回退已生效值。
 */
suspend fun readFlags(flags: FeatureFlags): Boolean {
    flags.load()
    // 调试面板：覆盖优先级最高，传 null 清除覆盖并回落到远端或缓存。
    flags.override("offline_reading", "false")
    val overridden = flags.boolean("offline_reading", default = true)
    flags.override("offline_reading", null)
    return overridden
}
// endregion
