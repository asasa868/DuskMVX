/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:24
 * @version 2.11.3
 * @description: 离线正文内容校验的设备用例
 *
 * 站点以 200 返回验证页或登录墙时：后台抓取判定为不可用，不写入缓存；服务不可用时不得把这些页面
 * 当作离线正文展示；已有的合法缓存不被覆盖，离线读到的仍是当初缓存的合法正文。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class OfflineContentDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private lateinit var backend: MockWanServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication
    private var offlineReading = true

    @Before
    fun setup() {
        offlineReading = app.featureFlags.offlineReading()
        backend = MockWanServer()
        app.storage.updateSettings { WanSettings(darkMode = "light", offlineReading = true) }
        app.storage.saveUser(User(id = 99))
        app.cookies.clear()
        app.featureFlags.setOfflineReading(true)
        scenario = ActivityScenario.launch(
            Intent(app, MainActivity::class.java).putExtra("wan_base_url", backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    @After
    fun cleanup() {
        try { closeScenario(compose, scenario) } finally { backend.close(); app.featureFlags.setOfflineReading(offlineReading) }
    }

    @Test
    fun verificationPageIsNotCachedAndNeverShownAsOfflineBody() {
        // 用第 2 篇：缓存跨用例留在磁盘上，换一篇文章才不受其他用例写下的缓存影响。
        backend.webBody.set(verificationPageHtml())
        openArticle(2)
        // 站点以 200 返回验证页：在线阅读照常显示站点返回的内容，后台抓取判定为验证页，不写入缓存。
        awaitProblem(2, WanArticleProblem.VERIFICATION)
        assertNull("验证页不得进入离线缓存", app.client.articleResource(article(2)).state.value.data)
        assertTrue(compose.onAllNodesWithText("离线缓存", substring = true).fetchSemanticsNodes().isEmpty())
        capture("offline-content-verification-online")

        // 服务不可用时等价于断网刷新失败：没有有效缓存，只能给出失败与重试，不能把验证页当离线正文。
        backend.fail.set(true)
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        openArticle(2)
        val serverError = sourceServerError(503)
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithText(serverError).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("没有合法缓存时不得展示离线缓存", compose.onAllNodesWithText("离线缓存", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithTag(WanTestTags.READER_OFFLINE).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithTag(WanTestTags.READER_RETRY).fetchSemanticsNodes().isNotEmpty())
        capture("offline-content-verification-offline")
    }

    @Test
    fun validCachedBodySurvivesALoginWallRefreshAndServesOffline() {
        openArticle(1)
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
        // 正文缓存由阅读页在后台写入，等它真正落盘。
        compose.waitUntilEvidence(15000) { app.client.articleResource(article(1)).state.value.data?.html?.isNotBlank() == true }
        val original = app.client.articleResource(article(1)).state.value.data?.html
        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        // 站点之后改回登录墙：刷新结果不可用，合法缓存保持原样，页面显示的仍是缓存的合法正文。
        backend.webBody.set(loginWallPageHtml("阅读文章 1"))
        openArticle(1)
        awaitProblem(1, WanArticleProblem.LOGIN)
        assertEquals("合法缓存不被登录墙覆盖", original, app.client.articleResource(article(1)).state.value.data?.html)
        assertLegitimateBody()

        // 服务不可用时读到的仍是当初缓存的合法正文。
        backend.fail.set(true)
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        openArticle(1)
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithText("离线缓存", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.READER_OFFLINE).fetchSemanticsNodes().isNotEmpty() }
        assertLegitimateBody()
        capture("offline-content-valid-cache-offline")
    }

    private fun article(id: Int) = Article(id, "阅读文章 $id", backend.base + "web/ok?id=$id")

    /** 等后台抓取以指定的内容原因失败。 */
    private fun awaitProblem(id: Int, problem: WanArticleProblem) {
        compose.waitUntilEvidence(20000, "等待抓取判定为 $problem") { app.client.articleResource(article(id)).state.value.error?.articleProblem() == problem }
    }

    /** 等缓存正文装载完成并核对内容：装载指令异步生效，刚判定完缓存状态时网页里可能还没有文字。 */
    private fun assertLegitimateBody() {
        compose.waitUntilEvidence(15000, "等待缓存正文装载") { scenario!!.webViewText().contains("受控阅读正文") }
        val shown = scenario!!.webViewText()
        assertTrue("阅读页应显示缓存的合法正文：$shown", shown.contains("阅读成功"))
        assertFalse("登录墙与验证页不得出现在正文里：$shown", shown.contains("请输入密码") || shown.contains("完成验证"))
    }

    private fun openArticle(id: Int) {
        compose.awaitHomeArticle(15000)
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + id))
        compose.awaitTag(WanTestTags.ARTICLE + id)
        compose.onNodeWithTag(WanTestTags.ARTICLE + id).performClick()
        compose.awaitTag(WanTestTags.READER)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(400)
        val dir = File(app.getExternalFilesDir(null), "v2-evidence").apply { mkdirs() }
        val device = UiDevice.getInstance(instrumentation)
        captureScreenshot(device, File(dir, "$name.png"))
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
    }
}
