/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 假推送通道注册、消息汇聚与点击深链的设备回归
 *
 * 注册示例适配器后发一条透传消息，再模拟点击 `dusk://article/3`，
 * 断言客户端收到事件且真实导航到文章详情。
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class PushDeviceTest {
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
        PushDemo.reset()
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
        PushDemo.reset()
        closeScenario(compose, scenario)
        backend.close()
    }

    @Test
    fun clickFromFakeAdapterOpensArticleDeepLink() {
        click("push-register")
        compose.waitUntilEvidence(10_000) { PushDemo.adapter.registerCalls >= 1 }

        click("push-send")
        compose.waitUntilEvidence(10_000) { PushDemo.messages.value.isNotEmpty() }

        click("push-click")
        compose.waitUntilEvidence(30_000) {
            compose.onAllNodesWithText("阅读文章 3").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("点击事件必须先进入汇聚流", 1, PushDemo.clicks.value.size)
        compose.onNodeWithTag(WanTestTags.READER).assertExists()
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
