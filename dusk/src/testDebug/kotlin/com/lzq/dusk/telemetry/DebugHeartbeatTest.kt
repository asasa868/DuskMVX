/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 12:35
 * @version 2.11.0
 * @description 调试专用心跳断言的源码归属
 *
 * 保留已有断言，发布单测无需编译调试实现专有的 tick 方法。
 */
package com.lzq.dusk.telemetry

import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebugHeartbeatTest {
    @Test
    fun heartbeatReportsOncePerBlockAndRejectsInvalidThreshold() {
        val monitor = com.lzq.dusk.telemetry.jank.DebugAlerts(100, 0) { _, _ -> error("意外事件") }
        assertEquals(null, monitor.tick(0))
        assertEquals(null, monitor.tick(99))
        assertEquals(100L, monitor.tick(100))
        assertEquals(null, monitor.tick(500))
        monitor.stop()
        assertTrue(runCatching { TelemetryConfig().mainStallMillis = -1 }.isFailure)
        assertTrue(runCatching { TelemetryConfig().slowFrameMillis = -1 }.isFailure)
    }
}
