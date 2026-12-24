package com.example.duskmvx.wanandroid

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 组件画廊与三页重写的真机走查：组件齐全、模板可打开、RTL 与字号极值下不裁切。 */
class GalleryDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private lateinit var backend: MockWanServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication
    private val device = UiDevice.getInstance(instrumentation)

    @Before fun setup() {
        backend = MockWanServer()
        app.storage.saveUser(User())
        app.storage.updateSettings { WanSettings(darkMode = "light") }
        scenario = ActivityScenario.launch(Intent(app, MainActivity::class.java).putExtra("wan_base_url", backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        compose.waitUntilEvidence(15000) { backend.paths.any { it.startsWith("/article/list/") } }
    }

    @After fun cleanup() {
        closeScenario(compose, scenario)
        backend.close()
    }

    private fun settle() { repeat(3) { compose.mainClock.advanceTimeByFrame() }; android.os.SystemClock.sleep(700) }

    private fun capture(name: String) {
        settle()
        val dir = File(app.getExternalFilesDir(null), "v2-evidence").apply { mkdirs() }
        captureScreenshot(device, File(dir, "$name.png"))
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
    }

    private fun openProfile() {
        compose.onNodeWithTag(WanTestTags.NAV + 4).performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag("profile-list").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openGallery() {
        openProfile()
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "gallery"))
        compose.onNodeWithTag(WanTestTags.MENU + "gallery").performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.GALLERY).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openSettings() {
        openProfile()
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "settings"))
        compose.onNodeWithTag(WanTestTags.MENU + "settings").performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun galleryScrollTo(matcher: SemanticsMatcher) {
        compose.onNodeWithTag(WanTestTags.GALLERY).performScrollToNode(matcher)
    }

    /** 关掉模板演示：登录页没有顶栏返回，用游客浏览退出。 */
    private fun closeTemplate(key: String) {
        if (key == "login") {
            compose.onNodeWithText("游客浏览").performClick()
        } else {
            compose.onAllNodesWithContentDescription("返回").onFirst().performClick()
        }
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.GALLERY_DEMO + key).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun galleryShowsComponentsStatesAndEveryTemplate() {
        openGallery()
        capture("m4-gallery-top")

        // 触控目标与无障碍：图标按钮至少 48dp，描述可读。
        compose.onNodeWithTag("gallery-icon-button").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithTag("gallery-icon-button").assertContentDescriptionEquals("搜索")

        for (section in listOf("按钮", "输入", "展示", "反馈", "脚手架", "页面模板")) {
            galleryScrollTo(hasText(section))
            compose.onNodeWithText(section).assertIsDisplayed()
        }

        // 四态示例：切到空态与错误态，文案由宿注入。
        galleryScrollTo(hasText("脚手架"))
        compose.onNodeWithText("空").performClick()
        compose.onNodeWithText("空态示例").assertIsDisplayed()
        compose.onNodeWithText("错误").performClick()
        compose.onNodeWithText("示例错误").assertIsDisplayed()

        // 弹窗与确认框能打开并关闭。
        galleryScrollTo(hasText("弹窗"))
        compose.onNodeWithText("弹窗").performClick()
        compose.waitUntilEvidence(5000) { compose.onAllNodesWithText("这是提示弹窗").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("知道了").performClick()

        // 阅读计划和七个模板逐个打开、截图并返回。
        for (key in listOf("plan", "list", "detail", "form", "settings", "search", "login", "about")) {
            galleryScrollTo(hasTestTag(WanTestTags.GALLERY_TEMPLATE + key))
            compose.onNodeWithTag(WanTestTags.GALLERY_TEMPLATE + key).performClick()
            compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.GALLERY_DEMO + key).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(WanTestTags.GALLERY_DEMO + key).assertIsDisplayed()
            capture("m4-gallery-template-$key")
            if (key == "form") {
                compose.onNodeWithText("提交").performClick()
                compose.onAllNodes(hasSetTextAction())[0].assertIsFocused().performTextInput("读书笔记")
                compose.onAllNodes(hasSetTextAction())[1].performTextInput("阅读正文")
                compose.onNodeWithText("提交").performClick()
                compose.onNodeWithText("已提交《读书笔记》").assertExists()
                capture("form-submitted")
            }
            closeTemplate(key)
        }
    }

    @Test fun rewrittenListReaderAndSettingsPagesRender() {
        compose.onNodeWithTag(WanTestTags.NAV + 0).performClick()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isNotEmpty() }
        capture("m4-page-list")

        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + 1))
        compose.onNodeWithTag(WanTestTags.ARTICLE + 1).performClick()
        // 首页首篇的链接是站外地址，只等阅读页与状态条出现，不等正文加载完成。
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.READER_STATUS).fetchSemanticsNodes().isNotEmpty() }
        capture("m4-page-reader")
        // 阅读选项与字号弹层来自 dusk-ui。
        compose.onAllNodesWithContentDescription("更多阅读选项").onFirst().performClick()
        compose.waitUntilEvidence(5000) { compose.onAllNodesWithTag(WanTestTags.READER_ZOOM).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.READER_ZOOM).performClick()
        compose.waitUntilEvidence(5000) { compose.onAllNodesWithTag("reader-zoom-slider").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader-zoom-slider").assertIsDisplayed()
        compose.onNodeWithText("完成").performClick()
        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        openSettings()
        capture("m4-page-settings")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(WanTestTags.SETTINGS + "dynamic"))
        compose.onNodeWithTag(WanTestTags.SETTINGS + "dynamic").assertIsDisplayed()
            .assertWidthIsEqualTo(56.dp).assertContentDescriptionEquals("动态取色")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(WanTestTags.SETTINGS + "zoom"))
        compose.onNodeWithTag(WanTestTags.SETTINGS + "zoom").assertIsDisplayed()
        capture("m4-page-settings-scrolled")
    }

    /** 重建后可能恢复在二级页，按系统返回逐步退回主界面（底栏/侧栏出现）。 */
    private fun backToRoot() {
        repeat(3) {
            if (compose.onAllNodesWithTag(WanTestTags.NAV + 4).fetchSemanticsNodes().isNotEmpty()) return
            device.pressBack()
            android.os.SystemClock.sleep(600)
            compose.waitForIdle()
        }
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.NAV + 4).fetchSemanticsNodes().isNotEmpty() }
    }

    /** 改配置会重建页面；只在限时主线程读取里确认新页面已重建并完成首帧布局。 */
    private fun awaitRecreated(before: Activity, description: String, timeoutMs: Long = 20000) {
        compose.waitUntilEvidence(timeoutMs, description) {
            runCatching {
                scenario!!.withActivity(2000, description) { activity ->
                    activity !== before && !activity.isDestroyed && !activity.isFinishing && activity.window.decorView.let { it.isAttachedToWindow && it.width > 0 && it.height > 0 }
                }
            }.getOrDefault(false)
        }
    }

    @Test fun gallerySurvivesFontExtremesAndRtl() {
        val font = device.executeShellCommand("settings get system font_scale").trim()
        try {
            device.executeShellCommand("settings put system font_scale 0.85")
            var page = scenario!!.withActivity(5000, "读取当前页面") { it }
            awaitRecreated(page, "字号 0.85 后页面重建")
            openGallery()
            capture("m4-gallery-font085")
            galleryScrollTo(hasText("页面模板"))
            compose.onNodeWithText("页面模板").assertIsDisplayed()
            capture("m4-gallery-font085-templates")
            compose.onAllNodesWithContentDescription("返回").onFirst().performClick()

            device.executeShellCommand("settings put system font_scale 2.0")
            page = scenario!!.withActivity(5000, "读取当前页面") { it }
            awaitRecreated(page, "字号 2.0 后页面重建")
            openGallery()
            capture("m4-gallery-font200")
            galleryScrollTo(hasTestTag(WanTestTags.GALLERY_TEMPLATE + "settings"))
            compose.onNodeWithTag(WanTestTags.GALLERY_TEMPLATE + "settings").performClick()
            compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.GALLERY_DEMO + "settings").fetchSemanticsNodes().isNotEmpty() }
            capture("m4-gallery-font200-template")
            closeTemplate("settings")

            // 用示例自带的逐应用语言切到阿拉伯语，验证 RTL 镜像。
            compose.onAllNodesWithContentDescription("返回").onFirst().performClick()
            openSettings()
            compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("locale-ar"))
            compose.onNodeWithTag("locale-ar").performClick()
            // API 33+ 写 LocaleManager 会重建页面，API 26 只切进程语言；两种都只等语言生效再回主界面。
            compose.waitUntilEvidence(15000) { com.lzq.dusk.Dusk.appLocales.value == listOf("ar") }
            backToRoot()
            openGallery()
            assertEquals(androidx.compose.ui.unit.LayoutDirection.Rtl, compose.onNodeWithTag(WanTestTags.GALLERY).fetchSemanticsNode().layoutInfo.layoutDirection)
            capture("m4-gallery-rtl")
            // 图标镜像由 dusk-ui 的结构化单测保证，这里只留 RTL 截图基线。
            galleryScrollTo(hasTestTag(WanTestTags.GALLERY_TEMPLATE + "list"))
            capture("m4-gallery-rtl-templates")
        } finally {
            device.executeShellCommand("settings put system font_scale $font")
            // 恢复默认语言并等页面重建落定，避免把重建中的窗口留给后续用例类。
            val _ = runCatching { com.lzq.dusk.Dusk.setAppLocales(listOf("zh-CN")) }
            val _ = runCatching { compose.waitUntilEvidence(20000) { com.lzq.dusk.Dusk.appLocales.value == listOf("zh-CN") } }
            val _ = runCatching { backToRoot() }
        }
    }
}
