/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 示例功能开关优先级回归
 *
 * 验证「调试覆盖 > 远端 > 本地缓存 > 默认值」四级合并，以及设置页关闭离线阅读后的生效值。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.storage.keyvalue.KeyValueStoreFeatureFlagStore
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 离线阅读开关的默认值、缓存、远端与覆盖优先级。 */
class WanFeatureFlagsTest {
    private val store = FakeKeyValueStore()
    private val clock = FakeDuskClock()

    @Test
    fun offlineReadingDefaultsToEnabled() {
        assertTrue(WanFeatureFlags.inMemory(clock).offlineReading())
    }

    @Test
    fun localOverrideBeatsRemoteConfiguration() = runTest {
        val flags = WanFeatureFlags.create(store, clock)
        flags.load()
        assertTrue("远端配置为开启", flags.offlineReading())

        flags.setOfflineReading(false)
        assertFalse("调试覆盖优先于远端", flags.offlineReading())
        flags.setOfflineReading(true)
        assertTrue(flags.offlineReading())
    }

    @Test
    fun cacheBeatsDefaultAndRemoteBeatsCache() = runTest {
        store.write(WanFeatureFlags.STORE_KEY, """{"offline_reading":"false"}""")
        val cachedOnly = WanFeatureFlags(
            FeatureFlags(
                defaults = WanFeatureFlags.DEFAULTS,
                store = KeyValueStoreFeatureFlagStore(store, WanFeatureFlags.STORE_KEY),
                clock = clock,
            ),
        )
        cachedOnly.load()
        assertFalse("本地缓存优先于默认值", cachedOnly.offlineReading())

        store.write(WanFeatureFlags.STORE_KEY, """{"offline_reading":"false"}""")
        val withRemote = WanFeatureFlags.create(store, clock)
        withRemote.load()
        assertTrue("远端配置优先于本地缓存", withRemote.offlineReading())
    }
}
