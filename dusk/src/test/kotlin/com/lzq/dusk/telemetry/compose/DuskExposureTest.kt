/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: Compose 曝光修饰符行为测试
 *
 * 验证达到阈值只上报一次、重组不重复上报、同意开关即时门控；
 * 离开组合/不可见会取消计时的语义由 [DuskExposureTracker] 的 reset 用例确定性覆盖，
 * Compose 测试框架的 waitForIdle 会一次性推进到阈值，无法观察阈值前的中间态。
 */
package com.lzq.dusk.telemetry.compose

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.event.DuskTelemetryEvent
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskExposureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val events = CopyOnWriteArrayList<DuskTelemetryEvent>()

    @Before
    fun setUp() {
        TelemetryRuntime.reset()
    }

    @After
    fun tearDown() {
        TelemetryRuntime.reset()
    }

    private fun install(consent: Boolean, minVisibleMillis: Long) {
        TelemetryRuntime.install(
            application = application,
            config = TelemetryConfig().apply {
                this.consent = consent
                jankStatsEnabled = false
                exposureMinVisibleMillis = minVisibleMillis
                sinks.add(DuskAnalyticsSink { events += it })
            },
            currentActivity = { compose.activity },
            isForeground = { true },
        )
    }

    @Test
    fun reportsOnceAfterThresholdAndIgnoresRecomposition() {
        install(consent = true, minVisibleMillis = 100)
        var label by mutableStateOf("a")
        compose.setContent {
            Column {
                Text(label)
                Box(Modifier.size(20.dp).duskExposure("home", mapOf("tab" to "1")))
            }
        }

        compose.waitUntil(10_000) { events.size == 1 }
        assertEquals("dusk.exposure", events.single().name)
        assertEquals("home", events.single().properties["key"])
        assertEquals("1", events.single().properties["tab"])

        compose.runOnIdle { label = "b" }
        repeat(5) { compose.waitForIdle() }
        assertEquals("重复组合不得重复上报", 1, events.size)
    }

    @Test
    fun consentOffReportsNothingUntilGranted() {
        install(consent = false, minVisibleMillis = 100)
        compose.setContent {
            Box(Modifier.size(20.dp).duskExposure("home"))
        }
        compose.waitForIdle()
        repeat(3) { compose.waitForIdle() }
        assertTrue("同意关闭时零上报", events.isEmpty())

        compose.runOnIdle { TelemetryRuntime.facade.setConsent(true) }
        compose.waitUntil(10_000) { events.isNotEmpty() }
        assertEquals("恢复同意后只上报一次", 1, events.size)
    }

    @Test
    fun trackerReportsOnlyAfterThresholdAndResetsOnHide() {
        val tracker = DuskExposureTracker(thresholdNanos = 1_000)

        assertFalse(tracker.onFrame(0L))
        assertFalse(tracker.onFrame(500L))
        assertTrue("达到阈值必须上报", tracker.onFrame(1_000L))
        assertFalse("只上报一次", tracker.onFrame(2_000L))

        val restarted = DuskExposureTracker(thresholdNanos = 1_000)
        assertFalse(restarted.onFrame(10L))
        restarted.reset()
        assertFalse("重新计时后不得沿用旧基准", restarted.onFrame(2_000L))
        assertFalse(restarted.onFrame(2_999L))
        assertTrue(restarted.onFrame(3_000L))
    }
}
