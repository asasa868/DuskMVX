/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 性能面板回归
 *
 * 用真实遥测门面触发完整绘制、帧事件和同意撤销。
 */
package com.lzq.dusk.debug

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.DuskPerformancePanel
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.telemetry.jank.DebugPerformance
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class PerformancePanelTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() {
        TelemetryRuntime.reset()
        DebugRuntime.reset()
        DuskContainer.reset()
    }

    @Test fun panelTracksOnlyConsentedFramesAndCanBeReplaced() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
        TelemetryRuntime.install(compose.activity.application, TelemetryConfig().apply { jankStatsEnabled = false },
            { compose.activity }, { true })
        val telemetry = TelemetryRuntime.current()
        fun frame(value: String) = telemetry.track("dusk.jank", mapOf("frameDurationMs" to value, "isJank" to "true"))
        frame("88")
        assertEquals(0L, DebugPerformance.state.value.frames)
        telemetry.setConsent(true)
        compose.runOnIdle { telemetry.reportFullyDrawn() }
        assertNotNull(DebugPerformance.state.value.fullyDrawnMillis)
        frame("NaN")
        frame("22.5")
        compose.setContent {
            // region snippet:ops.panel
            DuskPerformancePanel { Text("卡顿 "+it.jank+" 帧，共 "+it.frames+" 帧") }
            // endregion
        }
        compose.onNodeWithText("卡顿 1 帧，共 1 帧").assertExists()
        telemetry.setConsent(false)
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("卡顿 0 帧，共 0 帧").assertExists()
    }
}
