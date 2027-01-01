/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/30
 * @version 2.12.0
 * @description: 发布变体并发安装调试配置的隔离测试
 */
package com.lzq.dusk.debug

import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.telemetry.jank.DEBUG_TOOLS
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DebugRuntimeReleaseTest {
    @Before
    @After
    fun reset() = DebugRuntime.reset()

    @Test
    fun concurrentInstallsCannotEnableCaptureOrChangeLimits() {
        assertFalse("发布变体必须关闭调试工具", DEBUG_TOOLS)
        val container = DuskContainer().apply { isDebug = true }
        val initial = DebugRuntime.bufferStatus()
        val session = DebugRuntime.sessionVersion.value
        val workers = 4
        val start = CyclicBarrier(workers)
        val executor = Executors.newFixedThreadPool(workers)

        fun assertDisabled() {
            assertFalse(DebugRuntime.enabled)
            assertFalse(DebugRuntime.enabledState.value)
            assertFalse(DebugRuntime.captureActive)
            assertTrue(DebugRuntime.records().value.isEmpty())
            assertNull(DuskNetworkDebugHooks.observer)
            assertEquals(DuskNetworkDebugHooks.DEFAULT_PREVIEW_BYTES, DuskNetworkDebugHooks.bodyPreviewBytes)
            assertEquals(initial, DebugRuntime.bufferStatus())
            assertEquals(session, DebugRuntime.sessionVersion.value)
        }

        try {
            val attempts = List(workers) { index ->
                executor.submit {
                    val config = DebugConfig().apply {
                        enabled = true
                        captureLimit = 17 + index
                        captureBodyPreviewBytes = 256 + index
                    }
                    start.await(10, TimeUnit.SECONDS)
                    DebugRuntime.install(container, config)
                    assertDisabled()
                    config.enabled = false
                    config.captureLimit = 9_999
                    config.captureBodyPreviewBytes = 65_536
                    assertDisabled()
                }
            }
            attempts.forEach { it.get(15, TimeUnit.SECONDS) }
            assertDisabled()
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }
}
