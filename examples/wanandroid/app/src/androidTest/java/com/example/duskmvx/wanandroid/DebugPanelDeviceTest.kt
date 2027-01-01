/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.11.0
 * @description: 调试面板入口、运行观测切换与抓包展示的设备回归
 *
 * Debug 构建下设置页必须显示调试入口；打开后默认只挂载运行观测面板，
 * 切到旧调试页签后运行观测卸载，启动期已发生的网络请求仍出现在抓包列表中。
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
import com.lzq.dusk.R as DuskR
import com.lzq.dusk.debug.DuskDebug
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DebugPanelDeviceTest {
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
        DuskDebug.clearRecords()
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
        DuskDebug.clearRecords()
        closeScenario(compose, scenario)
        backend.close()
    }

    @Test
    fun settingsEntryOpensRuntimePanelByDefaultAndLegacyPanelRemainsReachable() {
        assertTrue("Debug 构建必须启用调试能力", DuskDebug.enabled)

        compose.onNodeWithTag("settings-list")
            .performScrollToNode(hasTestTag(WanTestTags.SETTINGS + "debug-panel"))
        compose.onNodeWithTag(WanTestTags.SETTINGS + "debug-panel").assertExists()

        compose.onNodeWithTag(WanTestTags.SETTINGS + "debug-panel").performClick()
        compose.waitUntilEvidence(10_000) {
            compose.onAllNodesWithTag("dusk-runtime-panel").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntilEvidence(10_000) {
            compose.onAllNodesWithTag("dusk-debug-panel").fetchSemanticsNodes().isEmpty()
        }

        compose.onNode(hasText("调试面板") and hasClickAction()).performClick()
        compose.waitUntilEvidence(10_000) {
            compose.onAllNodesWithTag("dusk-debug-panel").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntilEvidence(10_000) {
            compose.onAllNodesWithTag("dusk-runtime-panel").fetchSemanticsNodes().isEmpty()
        }
        compose.waitUntilEvidence(10_000) { DuskDebug.records().value.isNotEmpty() }
        val title = verifiedDuskText(
            DuskR.string.dusk_debug_text_network_capture_title, "网络抓包（%1\$d）", "Network capture (%1\$d)",
        )
        compose.waitUntilEvidence(10_000) {
            val count = DuskDebug.records().value.size
            count > 0 && compose.onAllNodesWithText(title.format(count)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openSettings() {
        compose.onNodeWithTag(WanTestTags.NAV + 4).performClick()
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "settings"))
        compose.onNodeWithTag(WanTestTags.MENU + "settings").performClick()
        compose.waitForIdle()
    }
}
