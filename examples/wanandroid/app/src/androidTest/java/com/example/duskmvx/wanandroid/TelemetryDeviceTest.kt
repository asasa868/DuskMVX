/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点同意门控、曝光与图片压缩的设备回归
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.User
import com.example.duskmvx.wanandroid.core.WanSettings
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TelemetryDeviceTest {
    @get:Rule(order = 0)
    val guard = DeviceGuardRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private lateinit var backend: MockWanServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication

    @Before
    fun setup() {
        backend = MockWanServer()
        Dusk.telemetry().setConsent(false)
        TelemetryDemo.reset()
        app.storage.saveUser(User())
        app.storage.updateSettings { WanSettings(darkMode = "light") }
        scenario = ActivityScenario.launch(
            Intent(app, MainActivity::class.java)
                .putExtra("wan_base_url", backend.base)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        compose.waitUntilEvidence(15_000) { backend.paths.any { it.startsWith("/article/list/") } }
        openSettings()
    }

    @After
    fun cleanup() {
        Dusk.telemetry().setConsent(false)
        TelemetryDemo.reset()
        closeScenario(compose, scenario)
        backend.close()
    }

    @Test
    fun consentGatesEventsExposureAndImageCompression() {
        click("telemetry-send")
        assertEquals("同意关闭时不得产生事件", 0, TelemetryDemo.events.value.size)

        click("telemetry-consent")
        compose.waitUntilEvidence(5_000) { Dusk.telemetry().consent.value }
        // 同意开关所在行仍可见，先验证曝光；滚动到下方按钮会让该行离开组合并取消计时。
        compose.waitUntilEvidence(20_000) { TelemetryDemo.events.value.any { it.name == "dusk.exposure" } }

        click("telemetry-send")
        compose.waitUntilEvidence(10_000) { TelemetryDemo.events.value.any { it.name == "demo.settings.tap" } }

        click("telemetry-consent")
        compose.waitUntilEvidence(5_000) { !Dusk.telemetry().consent.value }
        val count = TelemetryDemo.events.value.size
        click("telemetry-send")
        compose.waitForIdle()
        assertEquals("撤销同意后不得再产生事件", count, TelemetryDemo.events.value.size)

        click("image-compress")
        compose.waitUntilEvidence(20_000) {
            compose.onAllNodesWithText("压缩完成", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "图片压缩必须给出结果",
            compose.onAllNodesWithText("压缩完成", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun openSettings() {
        compose.onNodeWithTag(WanTestTags.NAV + 4).performClick()
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "settings"))
        compose.onNodeWithTag(WanTestTags.MENU + "settings").performClick()
        compose.waitForIdle()
    }

    private fun click(tag: String) {
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(WanTestTags.SETTINGS + tag))
        compose.onNodeWithTag(WanTestTags.SETTINGS + tag).performClick()
        compose.waitForIdle()
    }
}
