/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.2.0
 * @description: Nav 3 分栏、深链与 H5 互跳的设备用例
 *
 * 单栏/双栏都在真实窗口尺寸下验证：手机默认宽度走单栏，改用大尺寸窗口后同屏双栏；
 * H5 侧由固定在白名单端口上的受控服务提供页面，JSBridge 的两个方向都走到原生页面。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.R as DuskR
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 覆盖 M5 的导航主链路。 */
class Navigation3DeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private lateinit var backend: MockWanServer
    private var help: HelpHtmlServer? = null
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication
    private val device get() = UiDevice.getInstance(instrumentation)
    private var offlineReading = true

    @Before fun setup() { offlineReading = app.featureFlags.offlineReading(); app.featureFlags.setOfflineReading(false); backend = MockWanServer() }

    @After fun cleanup() {
        // 先释放固定端口，收尾失败也不会影响后续用例绑定同一端口。
        help?.close()
        help = null
        closeScenario(compose, scenario)
        scenario = null
        backend.close()
        app.featureFlags.setOfflineReading(offlineReading)
        resetWindow()
    }

    @Test fun deepLinkColdStartOpensArticleDetail() {
        launch { intent ->
            intent.action = Intent.ACTION_VIEW
            intent.data = Uri.parse("dusk://article/3")
        }
        compose.waitUntilEvidence(30000) { compose.onAllNodesWithText("阅读文章 3").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.READER).assertExists()
        // 手机宽度下详情独占整屏，列表不再组合，证明深链直达详情而不是停在首页。
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isEmpty() }
        compose.waitUntilEvidence(10000) { app.storage.readingSession.value?.current?.article?.id == 3 }
        capture("M5-deeplink-article")

        scenario!!.recreate()
        compose.awaitTag(WanTestTags.READER, 20000)
        compose.waitUntilEvidence(10000) { app.storage.readingSession.value?.current?.article?.id == 3 }
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.awaitTag(WanTestTags.NAV + 0, 20000)
        compose.waitUntilEvidence(10000) { app.storage.readingSession.value == null }

        scenario!!.recreate()
        compose.awaitTag(WanTestTags.NAV + 0, 20000)
        compose.waitForIdle()
        compose.onNodeWithTag(WanTestTags.READER).assertDoesNotExist()
        assertNull(app.storage.readingSession.value)
    }

    @Test fun phoneKeepsSinglePaneAndBackReturnsToList() {
        launch()
        awaitFeedLoaded()
        compose.onNodeWithTag(WanTestTags.LIST).assertIsDisplayed()
        openFirstArticle()
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isEmpty() }
        capture("M5-phone-single-pane")
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun wideScreenShowsListAndDetailTogether() {
        // 首页始终独占阅读页，订阅列表在扩展宽度下才会同时展示列表与详情。
        launch()
        awaitFeedLoaded()
        widenWindow()
        compose.awaitTag(WanTestTags.NAV + 2, 20000)
        compose.onNodeWithTag(WanTestTags.NAV + 2).performClick()
        compose.awaitTag(WanTestTags.WIDE, 20000)
        compose.awaitTag(WanTestTags.ARTICLE + 21, 20000)
        compose.onNodeWithTag(WanTestTags.ARTICLE + 21).performClick()
        compose.waitUntilEvidence(25000) { compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(25000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
        capture("M5-wide-two-pane")
        // 双栏：列表与详情同时可见，且列表仍是可交互的订阅页。
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.LIST).assertIsDisplayed()
        compose.onNodeWithTag(WanTestTags.READER).assertIsDisplayed()
        compose.waitUntilEvidence(10000) { app.storage.readingSession.value?.current?.article?.id == 21 }
        val wideSession = requireNotNull(app.storage.readingSession.value)

        resetWindow().getOrThrow()
        compose.awaitTag(WanTestTags.READER, 20000)
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isEmpty() }
        assertEquals(wideSession, app.storage.readingSession.value)
        capture("M5-wide-reader-after-shrink")
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.awaitTag(WanTestTags.ARTICLE + 21, 20000)
        compose.waitUntilEvidence(10000) { app.storage.readingSession.value == null }
    }

    @Test fun h5BridgeNavigatesToNativeArticle() {
        val server = HelpHtmlServer().also { help = it }
        launch { it.putExtra("wan_h5_url", server.url("navigate")) }
        awaitFeedLoaded()
        openSettings()
        scrollTo("open-help")
        compose.onNodeWithTag("open-help").performClick()
        compose.waitUntilEvidence(30000) { compose.onAllNodesWithText("阅读文章 3").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.READER).assertExists()
        capture("M5-h5-navigate")
    }

    @Test fun h5BridgeFinishReturnsToSettings() {
        val server = HelpHtmlServer().also { help = it }
        launch { it.putExtra("wan_h5_url", server.url("finish")) }
        awaitFeedLoaded()
        openSettings()
        scrollTo("open-help")
        compose.onNodeWithTag("open-help").performClick()
        // 先确认容器页顶掉设置页，再等 finish 把它弹出并回到设置。
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isEmpty() }
        compose.waitUntilEvidence(30000) { compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty() }
        capture("M5-h5-finish")
    }

    @Test fun h5ExternalOriginIsRejected() {
        launch()
        awaitFeedLoaded()
        openSettings()
        scrollTo("open-external")
        compose.onNodeWithTag("open-external").performClick()
        val rejection = verifiedDuskText(
            DuskR.string.dusk_error_h5_page_not_allowed_h5_allowlist,
            "该页面不在允许的 H5 白名单内",
            "This page is not in the allowed H5 allowlist.",
        )
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithText(rejection).fetchSemanticsNodes().isNotEmpty() }
        capture("M5-h5-rejected")
    }

    private fun launch(configure: (Intent) -> Unit = {}) {
        val intent = Intent(app, MainActivity::class.java)
            .putExtra("wan_base_url", backend.base)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        configure(intent)
        scenario = ActivityScenario.launch(intent)
    }

    private fun awaitFeedLoaded() {
        compose.waitUntilEvidence(20000) { backend.paths.any { it.startsWith("/article/list/") } }
    }

    /** 列表首项可能在小高度窗口里位于折叠线下方，先滚动到它再点击。 */
    private fun openFirstArticle() {
        compose.awaitHomeArticle(15000)
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + 1))
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.ARTICLE + 1).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.ARTICLE + 1).performClick()
    }

    private fun openSettings() {
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.NAV + 4).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.NAV + 4).performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag("profile-list").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "settings"))
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.MENU + "settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.MENU + "settings").performClick()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty() }
    }

    /** LazyColumn 只组合可见项，必须先滚动到目标再查询节点。 */
    private fun scrollTo(tag: String) {
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
    }

    /** 横屏手机仍可能低于双栏断点，按实际逻辑宽度确认。 */
    private fun widenWindow() {
        device.executeShellCommand("wm size 1400x1000")
        device.executeShellCommand("wm density 160")
        check(awaitWidthAtLeast(840, 10_000)) { "窗口宽度仍未达到分栏断点" }
    }

    private fun awaitWidthAtLeast(dp: Int, timeoutMs: Long): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (instrumentation.targetContext.resources.configuration.screenWidthDp >= dp) return true
            SystemClock.sleep(200)
        }
        return false
    }

    /** 收尾恢复尺寸与密度，并等系统配置真正退回窄窗口。 */
    private fun resetWindow() = runCatching {
        device.executeShellCommand("wm size reset")
        device.executeShellCommand("wm density reset")
        val deadline = SystemClock.elapsedRealtime() + 5_000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (instrumentation.targetContext.resources.configuration.screenWidthDp < 600) return@runCatching
            SystemClock.sleep(200)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        SystemClock.sleep(400)
        val dir = File(app.getExternalFilesDir(null), "v2-evidence").apply { mkdirs() }
        captureScreenshot(device, File(dir, "$name.png"))
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
    }
}
