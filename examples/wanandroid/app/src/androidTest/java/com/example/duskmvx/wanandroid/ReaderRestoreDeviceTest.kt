/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 15:28
 * @version 2.11.3
 * @description: 阅读页进程恢复的设备用例
 *
 * 覆盖会话的登记与清除、按持久化记录重新打开阅读页并回到阅读位置、横竖屏切换后会话与位置不丢。
 * 进程停在阅读页被杀的情形用「把刚保存的记录写回后新建页面」模拟：用户主动关闭页面会清除会话，被杀不会。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.KeyEvent
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.User
import com.example.duskmvx.wanandroid.core.WanSettings
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ReaderRestoreDeviceTest {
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
        app.featureFlags.setOfflineReading(false)
        backend = MockWanServer().apply { webBody.set(longArticleHtml()) }
        app.storage.updateSettings { WanSettings(darkMode = "light") }
        app.storage.saveUser(User())
        app.cookies.clear()
        app.storage.clearReadingSession()
    }

    @After
    fun cleanup() {
        try { closeScenario(compose, scenario) } finally { backend.close(); app.featureFlags.setOfflineReading(offlineReading) }
    }

    @Test
    fun openingTheReaderRecordsTheSessionAndBackClearsIt() {
        openArticle()
        awaitReaderLoaded()

        val session = requireNotNull(app.storage.readingSession.value) { "阅读页打开后应登记会话" }
        assertEquals(1, session.current.article.id)
        assertEquals("会话条目与当前文章是同一篇：按来源页与地址对应，摘要字段完整程度可以不同", session.entry.article.link, session.current.article.link)
        assertEquals(session.entry.source, session.current.source)
        capture("reader-restore-opened")

        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        compose.waitUntilEvidence(10000, "返回后会话应清除") { app.storage.readingSession.value == null }
        compose.awaitTag(WanTestTags.NAV + 0)
    }

    @Test
    fun savedSessionReopensTheReaderAtTheSamePosition() {
        openArticle()
        awaitReaderLoaded()
        val touched = readForAWhile()
        compose.onNodeWithContentDescription("更多阅读选项").performClick()
        compose.onNodeWithText("向下翻一屏").performClick()
        val assisted = awaitNewSavedPosition(touched, "辅助翻页")
        compose.waitForIdle()
        onWebPages { pages ->
            val page = checkNotNull(displayedWebPage(pages))
            assertTrue("退出触摸模式后正文获得键盘焦点", page.requestFocusFromTouch() && page.hasFocus() && page.hasWindowFocus())
            assertTrue("正文应还能向下翻页", page.canScrollVertically(1))
        }
        assertTrue("系统应注入翻页键", UiDevice.getInstance(instrumentation).pressKeyCode(KeyEvent.KEYCODE_PAGE_DOWN))
        val position = awaitNewSavedPosition(assisted, "键盘")
        val saved = requireNotNull(app.storage.readingSession.value) { "滚动后应保留会话" }
        assertEquals("停手后的位置就是要恢复的位置", position, saved.progress.y)
        capture("reader-restore-before-kill")

        // 用户主动关闭页面会清除会话，被杀不会：把刚保存的记录原样写回，等于进程停在阅读页时被杀。
        closeScenario(compose, scenario)
        scenario = null
        assertNull("关闭页面后不保留会话", app.storage.readingSession.value)
        app.storage.saveReadingSession(saved)

        launch()
        compose.awaitTag(WanTestTags.READER, 15000)
        awaitReaderLoaded()
        assertTrue("冷启动首帧直接落在阅读页，不经过首页", compose.onAllNodesWithTag(WanTestTags.NAV + 0).fetchSemanticsNodes().isEmpty())
        awaitScrollRestored(position)
        assertEquals("回到原位置不算新的阅读进度", saved, app.storage.readingSession.value)
        capture("reader-restore-after-kill")

        compose.onNodeWithTag(WanTestTags.BACK).performClick()

        compose.waitUntilEvidence(10000, "返回后清除会话") { app.storage.readingSession.value == null }
        compose.awaitTag(WanTestTags.NAV + 0)
    }

    @Test
    fun rotationKeepsTheReaderAndTheSavedPosition() {
        openArticle()
        awaitReaderLoaded()
        val position = readForAWhile()
        val device = UiDevice.getInstance(instrumentation)
        try {
            device.setOrientationLeft()
            // 旋转是否生效因系统而异；页面没有重建时同样要保证阅读页与会话都在。
            compose.waitUntilEvidence(10000) { onPage { it.window.decorView.width > it.window.decorView.height } }
            compose.awaitTag(WanTestTags.READER, 20000)
            awaitReaderLoaded()
            awaitScrollRestored(position)
            assertEquals("横屏或分栏不算离开阅读页", position, app.storage.readingSession.value?.progress?.y)
            capture("reader-restore-landscape")

            // 恢复自动旋转后设备停在哪个方向取决于摆放，所以显式转回竖屏，再核对一次位置与会话。
            device.setOrientationNatural()
            compose.waitUntilEvidence(20000) { onPage { it.window.decorView.width < it.window.decorView.height } }
            compose.awaitTag(WanTestTags.READER, 20000)
            awaitReaderLoaded()
            awaitScrollRestored(position)
            assertEquals(position, app.storage.readingSession.value?.progress?.y)

            compose.onNodeWithTag(WanTestTags.BACK).performClick()

            compose.waitUntilEvidence(10000, "返回后清除会话") { app.storage.readingSession.value == null }
        } finally {
            device.unfreezeRotation()
        }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(
            Intent(app, MainActivity::class.java).putExtra("wan_base_url", backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** 新建页面后从首页进入第一篇文章。 */
    private fun openArticle() {
        launch()
        awaitAppInFront()
        compose.awaitHomeArticle(15000)
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + 1))
        compose.awaitTag(WanTestTags.ARTICLE + 1)
        compose.onNodeWithTag(WanTestTags.ARTICLE + 1).performClick()
        compose.awaitTag(WanTestTags.READER)
    }

    private fun awaitReaderLoaded() {
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun <T : Any> onPage(block: (MainActivity) -> T): T {
        val holder = AtomicReference<T?>()
        scenario!!.withActivity { holder.set(block(it)) }
        return checkNotNull(holder.get())
    }

    private fun <T : Any> onWebPages(block: (List<WebView>) -> T): T = onPage { block(webViews(it.window.decorView)) }

    private fun scrollY() = onWebPages { pages -> displayedWebPage(pages)?.scrollY ?: -1 }

    /** 等应用回到最前面：全新安装后首次启动时系统会先弹通知权限提示，这期间手势到不了应用。 */
    private fun awaitAppInFront() {
        val device = UiDevice.getInstance(instrumentation)
        compose.waitUntilEvidence(15000, "等待应用回到最前面") { device.currentPackageName == app.packageName }
    }

    /**
     * 读者向下翻几屏后停手，返回滚动停稳时的位置，并等它落盘。
     * 用真实触摸手势：网页只把按着它时的滚动（以及抬手后的滑行）算作读者的意图，程序滚动不算。
     * 拖了正文却没动（手势被别的窗口吃掉）时隔一会儿重拖，不把没翻动页的位置当成阅读位置。
     */
    private fun readForAWhile(): Int {
        var drags = 0
        var nextDragAt = 0L
        var last = -1
        var stillSince = SystemClock.uptimeMillis()
        compose.waitUntilEvidence(20000, "等待正文滚动后停稳") {
            val now = SystemClock.uptimeMillis()
            val current = scrollY()
            if (current != last) {
                last = current
                stillSince = now
            }
            if (now >= nextDragAt && (drags < READ_DRAGS || current < MIN_READ_POSITION)) {
                dragUp()
                drags++
                nextDragAt = now + DRAG_GAP_MILLIS
            }
            current >= MIN_READ_POSITION && now - stillSince >= SCROLL_STILL_MILLIS
        }
        compose.waitUntilEvidence(15000, "等待阅读位置落盘") { app.storage.readingSession.value?.progress?.y == last }
        return last
    }

    /** 两种翻页操作都必须实际下移并落盘，避免用重排或遗留进度冒充输入。 */
    private fun awaitNewSavedPosition(previous: Int, input: String): Int {
        try {
            compose.waitUntilEvidence(15000, "等待${input}翻页与进度落盘") {
                val current = scrollY()
                current > previous && current == app.storage.readingSession.value?.progress?.y
            }
        } catch (error: ComposeTimeoutException) {
            val saved = app.storage.readingSession.value?.progress?.y
            throw AssertionError("$input 翻页前=$previous，网页位置=${scrollY()}，保存位置=$saved", error)
        }
        return requireNotNull(app.storage.readingSession.value).progress.y
    }

    /** 读者向上拖动正文：手指从网页下方四分之三处移到上方四分之一处。 */
    private fun dragUp() {
        val bounds = Rect()
        onPage {
            val page = checkNotNull(displayedWebPage(webViews(it.window.decorView))) { "阅读页里没有网页" }
            assertTrue("阅读页的网页不可见", page.getGlobalVisibleRect(bounds))
        }
        val x = bounds.centerX()
        UiDevice.getInstance(instrumentation).swipe(
            x, bounds.top + bounds.height() * 3 / 4, x, bounds.top + bounds.height() / 4, DRAG_STEPS,
        )
    }

    /** 恢复位置允许 4 像素误差：网页排版取整可能差一两像素。 */
    private fun awaitScrollRestored(position: Int) {
        try {
            compose.waitUntilEvidence(20000, "等待阅读位置恢复") { Math.abs(scrollY() - position) <= 4 }
        } catch (error: Throwable) {
            // 没恢复时把现场带出来：每个网页的位置、尺寸、加载进度，以及此刻的会话。
            val scene = onWebPages { pages -> pages.mapIndexed { index, page -> "#$index attached=${page.isAttachedToWindow} size=${page.width}x${page.height} scrollY=${page.scrollY} contentHeight=${page.contentHeight} progress=${page.progress} url=${page.url}" } }
            throw AssertionError("阅读位置未恢复到 $position：$scene；会话=${app.storage.readingSession.value}", error)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        SystemClock.sleep(400)
        val dir = File(app.getExternalFilesDir(null), "v2-evidence").apply { mkdirs() }
        val device = UiDevice.getInstance(instrumentation)
        captureScreenshot(device, File(dir, "$name.png"))
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
    }

    private companion object {
        /** 向上拖动的次数：两下足够离开顶部，又远不到文章底部。 */
        const val READ_DRAGS = 2

        /** 每次拖动的步数：步数多、走得慢，抬手后的滑行距离有限，不会一路滑到页尾。 */
        const val DRAG_STEPS = 60

        /** 两次拖动之间的间隔：给滑行留出时间，被别的窗口吃掉时也不会连着重拖。 */
        const val DRAG_GAP_MILLIS = 300L

        /** 位置连续这么久不变才算滚动停稳：滑行末尾挪动很慢，两次读数相同不足以判断。 */
        const val SCROLL_STILL_MILLIS = 400L

        /** 翻页后至少应到的位置（像素）：没到说明手势没有作用在正文上。 */
        const val MIN_READ_POSITION = 400
    }
}
