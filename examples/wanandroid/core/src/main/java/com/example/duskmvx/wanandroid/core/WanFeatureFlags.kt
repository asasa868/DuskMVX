/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 示例环境开关
 *
 * 用框架的 `FeatureFlags` 承载「离线阅读」开关：默认值、本地缓存、远端配置与
 * 调试覆盖按「覆盖 > 远端 > 缓存 > 默认」合并，设置页的开关以调试覆盖方式生效。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.FeatureFlagSource
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStoreFeatureFlagStore
import kotlinx.coroutines.flow.StateFlow

/**
 * 示例功能开关。
 *
 * @param flags 框架开关中心。
 */
class WanFeatureFlags(private val flags: FeatureFlags) {
    /** 框架开关中心，宿登记到 DI 后由调试面板写入覆盖。 */
    val delegate: FeatureFlags get() = flags

    /** 当前生效的开关快照。 */
    val values: StateFlow<Map<String, String>> get() = flags.values

    /**
     * 是否启用离线阅读。
     *
     * @param snapshot 指定快照，界面传入已订阅的值以便随开关变化重组。
     */
    fun offlineReading(snapshot: Map<String, String> = flags.values.value): Boolean =
        snapshot[KEY_OFFLINE_READING]?.toBooleanStrictOrNull() ?: true

    /** 设置页开关：写入调试覆盖，优先级最高。 */
    fun setOfflineReading(enabled: Boolean) {
        flags.override(KEY_OFFLINE_READING, enabled.toString())
    }

    /** 启动时先读本地缓存再拉远端；远端失败不影响已生效值。 */
    suspend fun load() {
        flags.load()
    }

    /** 最近一次成功拉取远端配置的时间。 */
    fun lastRefreshAtMillis(): Long? = flags.lastRefreshAtMillis()

    companion object {
        /** 离线阅读开关键名。 */
        const val KEY_OFFLINE_READING: String = "offline_reading"

        /** 内置默认值：离线阅读默认开启。 */
        val DEFAULTS: Map<String, String> = mapOf(KEY_OFFLINE_READING to "true")

        /**
         * 演示用的静态远端配置。
         *
         * 真实项目替换为配置中心请求；这里只演示远端来源与本地覆盖的优先级。
         */
        val REMOTE: Map<String, String> = mapOf(
            KEY_OFFLINE_READING to "true",
            "reader_offline_ttl_hours" to "24",
        )

        /** 开关缓存键名。 */
        internal const val STORE_KEY: String = "wan-feature-flags"

        /**
         * 按宿主的键值存储装配开关。
         *
         * @param store 宿主键值存储，用于本地缓存。
         * @param clock 时间来源，测试可注入假时钟。
         */
        /** 不含持久化与远端的开关，仅用于单测与默认装配。 */
        fun inMemory(clock: DuskClock = DuskClock { System.currentTimeMillis() }): WanFeatureFlags =
            WanFeatureFlags(FeatureFlags(defaults = DEFAULTS, clock = clock))

        fun create(store: KeyValueStore, clock: DuskClock = DuskClock { System.currentTimeMillis() }): WanFeatureFlags =
            WanFeatureFlags(
                FeatureFlags(
                    defaults = DEFAULTS,
                    store = KeyValueStoreFeatureFlagStore(store, STORE_KEY),
                    source = FeatureFlagSource { REMOTE },
                    clock = clock,
                ),
            )
    }
}
