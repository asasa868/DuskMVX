/**
 * @projectName com.lzq.dusk.runtimefixture
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 11:30
 * @version 2.11.0
 * @description 主库观测入口的确定性设备验证
 *
 * 同一测试按目标构建变体验证可见性，合成值不进入日志或导出。
 */
package com.lzq.dusk.runtimefixture

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RuntimeObserveDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<RuntimeObserveActivity>()

    @Test fun explicitEntryIsReadOnlyAndReleaseIsInert() {
        if (!BuildConfig.DEBUG) {
            val threads = Thread.getAllStackTraces().keys.map { it.name }.toSet()
            val files = compose.activity.cacheDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(compose.activity.cacheDir).path }.toSet()
            compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
            assertFalse(DuskDebug.enabled)
            assertFalse(DuskDebug.captureActive)
            assertTrue(DuskDebug.records().value.isEmpty())
            assertTrue(DuskDebug.dataStoreNames().isEmpty())
            assertTrue(DuskDebug.roomDatabaseNames().isEmpty())
            DuskDebug.registerRoomPreviewOrder("db", "table", "column")
            assertEquals(0, DuskNetworkRuntime.clientInitializations)
            assertEquals(0, DuskStorageRuntime.storeCreations)
            compose.waitForIdle()
            assertEquals(files, compose.activity.cacheDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(compose.activity.cacheDir).path }.toSet())
            assertTrue(Thread.getAllStackTraces().keys.none { it.name !in threads && it.name.contains("dusk", true) })
            capture("release-inert")
            return
        }
        // 两个变体共用测试源码，发布包没有调试资源，按宿主实际语言核对固定文案。
        val english = compose.activity.resources.configuration.locales[0].language == "en"
        val imageCache = if (english) "Image cache (host statistics unavailable)" else "图片缓存（宿主未提供统计）"
        val queue = if (english) "Global coroutine queue Not provided" else "全局协程队列 未提供"
        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(imageCache, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(imageCache, substring = true).assertExists()
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(queue, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(queue, substring = true).assertExists()
        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.onNodeWithTag("runtime-refresh").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("fixture-key-0", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("synthetic-private-value-0", substring = true).assertDoesNotExist()
        capture("light-masked")
        compose.onNodeWithTag("runtime-reveal").performClick()
        compose.onNodeWithText("synthetic-private-value-0", substring = true).assertExists()
        compose.onNodeWithTag("runtime-reveal").performClick()
        compose.onNodeWithText("synthetic-private-value-0", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("runtime-content").performScrollToNode(hasText("fixture-key-99", substring = true))
        compose.onNodeWithText("fixture-key-99", substring = true).assertExists()
        capture("long-list")
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText(if (english) "Resume sampling" else "继续采样").assertExists()
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText(if (english) "Pause sampling" else "暂停采样").assertExists()
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        compose.activity.intent.putExtra("dark", true).putExtra("rtl", true).putExtra("fontScale", 1.8f)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("fixture-key-0", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("synthetic-private-value-0", substring = true).assertDoesNotExist()
        capture("dark-rtl-large-font-masked")
    }

    private fun capture(name: String) {
        val output = File(compose.activity.getExternalFilesDir(null), "runtime-$name.png")
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        output.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
        assertTrue(output.length() > 0)
    }
}
