/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:35
 * @version 2.1.0
 * @description: 功能开关优先级与刷新测试
 *
 * 覆盖「调试覆盖 > 远端 > 本地缓存 > 默认值」四级优先级、远端失败保持、
 * 持久化写入失败、布尔与文本读取以及调试覆盖清除。
 */
package com.lzq.dusk.core.state

import com.lzq.dusk.core.state.FeatureFlagStore
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.testing.fakes.FakeDuskClock
import java.io.IOException
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 可注入读写失败的测试开关存储。 */
private class FakeFeatureFlagStore(
    var stored: Map<String, String> = emptyMap(),
) : FeatureFlagStore {
    var readFailure: Throwable? = null
    var writeFailure: Throwable? = null
    var writes: Int = 0

    override suspend fun read(): Map<String, String> {
        readFailure?.let { throw it }
        return stored
    }

    override suspend fun write(values: Map<String, String>) {
        writeFailure?.let { throw it }
        writes++
        stored = values
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FeatureFlagsTest {

    @Test
    fun defaultsAreEffectiveBeforeLoad() {
        val flags = FeatureFlags(
            defaults = mapOf("offline" to "true", "mode" to "dark", "broken" to "yes"),
            clock = FakeDuskClock(0L),
        )

        assertTrue("默认值应立即生效", flags.boolean("offline"))
        assertFalse("缺失键返回默认布尔值", flags.boolean("missing"))
        assertTrue("缺失键可使用调用方默认值", flags.boolean("missing", default = true))
        assertFalse("非法布尔文本回落默认值", flags.boolean("broken"))
        assertTrue("非法布尔文本可使用调用方默认值", flags.boolean("broken", default = true))
        assertEquals("文本开关应返回默认值", "dark", flags.string("mode"))
        assertNull("缺失文本开关返回空", flags.string("missing"))
        assertEquals("缺失文本开关可使用调用方默认值", "兜底", flags.string("missing", "兜底"))
    }

    @Test
    fun priorityOrderIsOverrideThenRemoteThenCacheThenDefaults() = runTest {
        val store = FakeFeatureFlagStore(mapOf("switch" to "cache", "onlyCache" to "缓存"))
        val clock = FakeDuskClock(1_234L)
        val gate = CompletableDeferred<Map<String, String>>()
        val flags = FeatureFlags(
            defaults = mapOf("switch" to "default", "onlyDefault" to "默认"),
            store = store,
            source = FeatureFlagSource { gate.await() },
            clock = clock,
        )

        val loadJob = launch { flags.load() }
        runCurrent()
        assertEquals("加载时应先应用本地缓存", "cache", flags.string("switch"))
        assertEquals("缓存独有键应生效", "缓存", flags.string("onlyCache"))
        assertEquals("仅默认值存在的键保持默认", "默认", flags.string("onlyDefault"))

        gate.complete(mapOf("switch" to "remote"))
        advanceUntilIdle()
        assertTrue("加载任务应完成", loadJob.isCompleted)
        assertEquals("远端应覆盖缓存", "remote", flags.string("switch"))
        assertEquals("远端未覆盖的缓存键应保留", "缓存", flags.string("onlyCache"))
        assertEquals("持久化应写入远端快照", mapOf("switch" to "remote"), store.stored)
        assertEquals("应记录刷新时间", 1_234L, flags.lastRefreshAtMillis())

        flags.override("switch", "override")
        assertEquals("调试覆盖优先级最高", "override", flags.string("switch"))
        flags.override("switch", null)
        assertEquals("清除覆盖后应回落到远端", "remote", flags.string("switch"))
    }

    @Test
    fun remoteFailureKeepsEffectiveValuesAndCache() = runTest {
        var failing = false
        val store = FakeFeatureFlagStore()
        val flags = FeatureFlags(
            defaults = mapOf("k" to "default"),
            store = store,
            source = FeatureFlagSource {
                if (failing) throw IOException("断网") else mapOf("k" to "remote")
            },
            clock = FakeDuskClock(10L),
        )

        assertTrue("首次刷新应成功", flags.refresh().isSuccess)
        assertEquals("远端值应生效", "remote", flags.string("k"))
        assertEquals("远端值应写入缓存", mapOf("k" to "remote"), store.stored)

        failing = true
        val result = flags.refresh()

        assertTrue("远端失败应返回失败结果", result.isFailure)
        assertTrue("失败原因应保留", result.exceptionOrNull() is IOException)
        assertEquals("失败不得回退已生效值", "remote", flags.string("k"))
        assertEquals("失败不得清空缓存", mapOf("k" to "remote"), store.stored)
    }

    @Test
    fun loadKeepsCacheWhenRemoteFails() = runTest {
        val store = FakeFeatureFlagStore(mapOf("k" to "cache"))
        val flags = FeatureFlags(
            store = store,
            source = FeatureFlagSource { throw IOException("断网") },
            clock = FakeDuskClock(0L),
        )

        flags.load()

        assertEquals("远端失败时仍应使用缓存", "cache", flags.string("k"))
        assertNull("未成功刷新时刷新时间为空", flags.lastRefreshAtMillis())
    }

    @Test
    fun refreshWithoutSourceSucceedsAsNoOp() = runTest {
        val flags = FeatureFlags(defaults = mapOf("k" to "v"), clock = FakeDuskClock(0L))

        val result = flags.refresh()

        assertTrue("未配置远端来源应视为成功", result.isSuccess)
        assertEquals("值保持不变", "v", flags.string("k"))
        assertNull("未实际刷新不应记录时间", flags.lastRefreshAtMillis())
    }

    @Test
    fun storeWriteFailureKeepsFetchedValuesAndReportsFailure() = runTest {
        val store = FakeFeatureFlagStore().apply { writeFailure = IOException("写缓存失败") }
        val flags = FeatureFlags(
            store = store,
            source = FeatureFlagSource { mapOf("k" to "remote") },
            clock = FakeDuskClock(5L),
        )

        val result = flags.refresh()

        assertTrue("缓存写入失败应返回失败结果", result.isFailure)
        assertTrue("失败原因应为缓存写入异常", result.exceptionOrNull() is IOException)
        assertEquals("远端值仍应立即生效", "remote", flags.string("k"))
        assertEquals("即使写入失败也应记录刷新时间", 5L, flags.lastRefreshAtMillis())
    }

    @Test
    fun staleCacheSnapshotDoesNotLeakBetweenInstances() = runTest {
        val store = FakeFeatureFlagStore(mapOf("k" to "旧缓存"))
        val first = FeatureFlags(store = store, clock = FakeDuskClock(0L))
        first.load()
        assertEquals("旧缓存应生效", "旧缓存", first.string("k"))

        val second = FeatureFlags(store = store, clock = FakeDuskClock(0L))
        assertNull("新实例在加载前不应读到缓存", second.string("k"))
        second.load()
        assertEquals("加载后应读到缓存", "旧缓存", second.string("k"))
    }

    @Test
    fun valuesFlowReflectsOverrides() {
        val flags = FeatureFlags(defaults = mapOf("a" to "1"), clock = FakeDuskClock(0L))
        assertEquals("初始快照应等于默认值", mapOf("a" to "1"), flags.values.value)

        flags.override("b", "2")
        assertEquals("覆盖应进入生效快照", mapOf("a" to "1", "b" to "2"), flags.values.value)

        flags.override("a", "3")
        assertEquals("覆盖应替换同键默认值", "3", flags.values.value["a"])
    }

    @Test
    fun blankOverrideKeyIsRejected() {
        val flags = FeatureFlags(clock = FakeDuskClock(0L))
        assertThrows(IllegalArgumentException::class.java) { flags.override("  ", "v") }
    }

    @Test
    fun failedRefreshKeepsPreviousLastRefreshAtMillis() = runTest {
        val clock = FakeDuskClock(10L)
        var failing = false
        val flags = FeatureFlags(
            source = FeatureFlagSource {
                if (failing) throw IOException("断网") else mapOf("k" to "v")
            },
            clock = clock,
        )

        assertTrue(flags.refresh().isSuccess)
        assertEquals(10L, flags.lastRefreshAtMillis())

        clock.advanceBy(50L)
        failing = true
        assertTrue(flags.refresh().isFailure)
        assertEquals("失败的刷新不得推进最近成功刷新时间", 10L, flags.lastRefreshAtMillis())
    }

    @Test
    fun concurrentOverrideAndRefreshKeepLatestValues() {
        val flags = FeatureFlags(
            defaults = mapOf("base" to "default"),
            source = FeatureFlagSource { mapOf("remote" to "value") },
        )
        val executor = Executors.newFixedThreadPool(2)
        try {
            repeat(300) { round ->
                val barrier = CyclicBarrier(2)
                val overrideTask = executor.submit(Runnable {
                    barrier.await(5, TimeUnit.SECONDS)
                    flags.override("hot", "v$round")
                })
                val refreshTask = executor.submit(Runnable {
                    barrier.await(5, TimeUnit.SECONDS)
                    runBlocking { flags.refresh() }
                })
                overrideTask.get(10, TimeUnit.SECONDS)
                refreshTask.get(10, TimeUnit.SECONDS)

                assertEquals(
                    "并发覆盖与刷新后不得丢失任一侧更新",
                    mapOf("base" to "default", "remote" to "value", "hot" to "v$round"),
                    flags.values.value,
                )
            }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun storeReadFailureIsPropagatedFromLoad() = runTest {
        val error = IOException("读缓存失败")
        val store = FakeFeatureFlagStore().apply { readFailure = error }
        val flags = FeatureFlags(store = store, clock = FakeDuskClock(0L))

        val thrown = try {
            flags.load()
            null
        } catch (failure: Throwable) {
            failure
        }

        assertSame("缓存读取异常应原样抛出", error, thrown)
    }
}
