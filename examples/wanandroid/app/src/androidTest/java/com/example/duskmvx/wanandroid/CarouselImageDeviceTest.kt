/**
 * @projectName DuskMVX
 * @author Lzq
 * @date 2027/1/1
 * @version 2.12.0
 * @description 轮播位图策略的内容、缓存、边界与失败恢复回归。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeUnit

/** 用不同宽高、透明边缘和颜色的真实图片验证轮播，不用加载标签代替三图内容。 */
class CarouselImageDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication
    private val device = UiDevice.getInstance(instrumentation)

    private fun capture(name: String) {
        compose.waitForIdle()
        val directory = File(app.getExternalFilesDir(null), "carousel-evidence").apply { mkdirs() }
        captureScreenshot(device, File(directory, "$name.png"))
        device.dumpWindowHierarchy(File(directory, "$name.xml"))
    }

    private fun image(id: Int): ByteArray {
        val dimensions = listOf(640 to 240, 240 to 640, 480 to 320)[id - 1]
        val bitmap = Bitmap.createBitmap(dimensions.first, dimensions.second, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = listOf(Color.RED, Color.GREEN, Color.BLUE)[id - 1] }
        canvas.drawColor(Color.TRANSPARENT)
        canvas.drawRect(12f, 12f, bitmap.width - 12f, bitmap.height - 12f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(bitmap.width / 2f, bitmap.height / 2f, minOf(bitmap.width, bitmap.height) / 6f, paint)
        return ByteArrayOutputStream().use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            bitmap.recycle()
            output.toByteArray()
        }
    }

    private fun configure(backend: MockWanServer, count: Int = 3, blank: Boolean = false, corrupt: AtomicBoolean = AtomicBoolean(false), delay: AtomicLong = AtomicLong(0)) {
        val original = backend.server.dispatcher
        val images = (1..3).associateWith(::image)
        backend.server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                if (path == "/banner/json") {
                    backend.paths += request.path.orEmpty()
                    val rows = (1..count).map { id -> mapOf(
                        "id" to id, "title" to "轮播图片 $id",
                        "imagePath" to if (blank) "" else backend.server.url("/carousel/$id.png").toString(),
                        "url" to backend.server.url("/web/ok?id=$id").toString(),
                    ) }
                    return MockResponse().setHeader("Content-Type", "application/json")
                        .setBody(evidenceJson(mapOf("data" to rows, "errorCode" to 0, "errorMsg" to "")))
                }
                if (path.startsWith("/carousel/")) {
                    backend.paths += request.path.orEmpty()
                    val id = path.substringAfterLast('/').substringBefore('.').toInt()
                    return MockResponse().setHeader("Content-Type", "image/png")
                        .setBodyDelay(delay.get(), TimeUnit.MILLISECONDS)
                        .setHeader("Cache-Control", if (corrupt.get()) "no-store" else "public, max-age=3600")
                        .setBody(Buffer().write(if (corrupt.get()) byteArrayOf(1, 2, 3) else images.getValue(id)))
                }
                return original.dispatch(request)
            }
        }
    }

    private fun launch(backend: MockWanServer) = ActivityScenario.launch<MainActivity>(
        Intent(app, MainActivity::class.java).putExtra("wan_base_url", backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun reset() {
        app.storage.saveUser(User())
        app.cookies.clear()
        app.storage.updateSettings { WanSettings(darkMode = "light") }
    }

    private fun shown(id: Int, count: Int = 3) {
        try { compose.waitUntilEvidence(15000, "等待第 $id 张完整图片") {
            compose.onAllNodesWithText("$id / $count").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag("banner-image-loaded-$id", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        } } catch (error: Throwable) { capture("failed-$count-$id"); throw error }
        compose.onNodeWithText("轮播图片 $id").assertIsDisplayed()
        compose.onNodeWithTag("banner-image-loaded-$id", useUnmergedTree = true).assertIsDisplayed()
        capture("image-$count-$id")
    }

    @Test fun threeNetworkImagesSwipeAndReturnReuseCache() {
        MockWanServer().use { backend ->
            configure(backend)
            reset()
            launch(backend).useScenario(compose) {
                shown(1)
                for (id in 2..3) {
                    compose.onNodeWithTag("banner").performScrollToIndex(id - 1)
                    shown(id)
                }
                assertEquals(setOf("/carousel/1.png", "/carousel/2.png", "/carousel/3.png"), backend.paths.filter { it.startsWith("/carousel/") }.toSet())
                val before = backend.paths.count { it.startsWith("/carousel/") }
                compose.onNodeWithText("轮播图片 3").performClick()
                compose.awaitTag(WanTestTags.BACK)
                compose.onNodeWithTag(WanTestTags.BACK).performClick()
                compose.awaitTag("banner")
                compose.onNodeWithTag("banner").performScrollToIndex(1)
                shown(2)
                compose.onNodeWithTag("banner").performScrollToIndex(0)
                shown(1)
                assertEquals("返回和往返滑动不应重复下载", before, backend.paths.count { it.startsWith("/carousel/") })
            }
        }
    }

    @Test fun emptyBannersDoNotRequestImages() {
        MockWanServer().use { backend ->
            configure(backend, count = 0)
            reset()
            launch(backend).useScenario(compose) { scenario ->
                compose.waitUntilEvidence(15000) { backend.paths.contains("/banner/json") }
                compose.awaitHomeArticle(15000)
                scenario.withActivity { assertTrue(it.model.state.value.banners.isEmpty()) }
                compose.onNodeWithTag("banner").assertDoesNotExist()
                assertTrue(backend.paths.none { it.startsWith("/carousel/") })
            }
        }
    }

    @Test fun singleImageRetainsContentAfterSwipe() {
        MockWanServer().use { backend ->
            configure(backend, count = 1)
            reset()
            launch(backend).useScenario(compose) {
                shown(1, 1)
                compose.onNodeWithTag("banner").performTouchInput { swipeLeft() }
                // 单图不能内部翻页，横向手势可交给外层内容页；返回推荐页后核对唯一图片。
                compose.onNodeWithTag(WanTestTags.TAB + "0-0").performClick()
                shown(1, 1)
                assertEquals(1, backend.paths.count { it == "/carousel/1.png" })
            }
        }
    }

    @Test fun blankImageRetainsTitleWithoutImageRequest() {
        MockWanServer().use { backend ->
            configure(backend, count = 1, blank = true)
            reset()
            launch(backend).useScenario(compose) {
                compose.awaitTag("banner")
                compose.onNodeWithText("轮播图片 1").assertIsDisplayed()
                compose.onNodeWithTag("banner-image-loading-1", useUnmergedTree = true).assertDoesNotExist()
                compose.onNodeWithTag("banner-image-loaded-1", useUnmergedTree = true).assertDoesNotExist()
                assertTrue(backend.paths.none { it.startsWith("/carousel/") })
                capture("blank-image")
            }
        }
    }

    @Test fun corruptImageRetryRecoversAndNoImagesStopsRequests() {
        MockWanServer().use { backend ->
            val corrupt = AtomicBoolean(true)
            configure(backend, count = 1, corrupt = corrupt)
            reset()
            launch(backend).useScenario(compose) {
                compose.waitUntilEvidence(15000) { compose.onAllNodesWithText("图片未加载，点此重试").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("banner-image-loaded-1", useUnmergedTree = true).assertDoesNotExist()
                capture("corrupt-image")
                corrupt.set(false)
                compose.onNodeWithText("图片未加载，点此重试").performClick()
                shown(1, 1)
                assertTrue(backend.paths.count { it == "/carousel/1.png" } >= 2)
                app.storage.updateSettings { it.copy(noImages = true) }
                compose.waitForIdle()
                compose.onNodeWithTag("banner-image-loaded-1", useUnmergedTree = true).assertDoesNotExist()
                val before = backend.paths.count { it.startsWith("/carousel/") }
                compose.mainClock.advanceTimeBy(5000)
                compose.waitForIdle()
                assertEquals(before, backend.paths.count { it.startsWith("/carousel/") })
            }
        }
    }

    private fun awaitRetry() {
        compose.waitUntilEvidence(15000, "等待图片失败后的显式重试入口") {
            compose.onAllNodesWithText("图片未加载，点此重试").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun repeatedCorruptResponsesRemainRetryable() {
        MockWanServer().use { backend ->
            configure(backend, count = 1, corrupt = AtomicBoolean(true))
            reset()
            launch(backend).useScenario(compose) {
                awaitRetry()
                compose.onNodeWithText("图片未加载，点此重试").performClick()
                compose.waitUntilEvidence(15000) { backend.paths.count { it == "/carousel/1.png" } == 2 }
                awaitRetry()
                compose.onNodeWithTag("banner-image-loaded-1", useUnmergedTree = true).assertDoesNotExist()
                capture("corrupt-twice")
            }
        }
    }

    @Test fun successfulRetryRestoresNormalDiskReads() {
        MockWanServer().use { backend ->
            val corrupt = AtomicBoolean(true)
            configure(backend, count = 1, corrupt = corrupt)
            reset()
            launch(backend).useScenario(compose) {
                awaitRetry()
                corrupt.set(false)
                compose.onNodeWithText("图片未加载，点此重试").performClick()
                shown(1, 1)
                assertEquals(2, backend.paths.count { it == "/carousel/1.png" })
                app.storage.updateSettings { it.copy(noImages = true) }
                compose.waitForIdle()
                coil3.SingletonImageLoader.get(app).memoryCache?.clear()
                app.storage.updateSettings { it.copy(noImages = false) }
                shown(1, 1)
            }
            coil3.SingletonImageLoader.get(app).memoryCache?.clear()
            // 服务端此后仅返回损坏内容；成功显示必须来自修复后的同键磁盘缓存。
            corrupt.set(true)
            launch(backend).useScenario(compose) {
                shown(1, 1)
                assertEquals("后续普通请求不能持续绕过磁盘缓存", 2, backend.paths.count { it == "/carousel/1.png" })
            }
        }
    }

    @Test fun rapidRetryClicksDoNotDuplicateInFlightRequest() {
        MockWanServer().use { backend ->
            val corrupt = AtomicBoolean(true)
            val delay = AtomicLong(0)
            configure(backend, count = 1, corrupt = corrupt, delay = delay)
            reset()
            launch(backend).useScenario(compose) {
                awaitRetry()
                corrupt.set(false)
                delay.set(1000)
                // 同帧重复派发按钮回调，避免按钮消失后第二次触摸转为卡片导航。
                compose.onNodeWithText("图片未加载，点此重试").performSemanticsAction(SemanticsActions.OnClick) { click ->
                    assertTrue(click())
                    assertTrue(click())
                }
                shown(1, 1)
                assertEquals("重试入口隐藏后重复点击不能重复发起请求", 2, backend.paths.count { it == "/carousel/1.png" })
            }
        }
    }

    @Test fun closingDuringRetryAllowsCleanReentry() {
        MockWanServer().use { backend ->
            val corrupt = AtomicBoolean(true)
            val delay = AtomicLong(0)
            configure(backend, count = 1, corrupt = corrupt, delay = delay)
            reset()
            val scenario = launch(backend)
            scenario.useScenario(compose) {
                awaitRetry()
                corrupt.set(false)
                delay.set(2000)
                compose.onNodeWithText("图片未加载，点此重试").performClick()
                compose.waitUntilEvidence(15000) { backend.paths.count { it == "/carousel/1.png" } == 2 }
            }
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state)
            delay.set(0)
            launch(backend).useScenario(compose) {
                compose.waitUntilEvidence(15000) {
                    compose.onAllNodesWithText("图片未加载，点此重试").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodesWithTag("banner-image-loaded-1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                }
                // 取消时响应可能尚未写完；旧损坏缓存仍存在时继续由用户显式重试。
                if (compose.onAllNodesWithText("图片未加载，点此重试").fetchSemanticsNodes().isNotEmpty()) {
                    compose.onNodeWithText("图片未加载，点此重试").performClick()
                }
                shown(1, 1)
            }
        }
    }

    @Test fun normalMotionCyclesAllImagesAndSupportsManualReturn() {
        val scale = android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertEquals("本用例必须保留正常动画", 1f, scale)
        MockWanServer().use { backend ->
            configure(backend)
            reset()
            launch(backend).useScenario(compose) {
                shown(1)
                shown(2)
                shown(3)
                // 短距离带释放速度的真实手势只触发相邻吸附，避免长拖跨多项并传给外层页。
                compose.onNodeWithTag("banner").performTouchInput { swipeWithVelocity(Offset(width * 0.35f, centerY), Offset(width * 0.65f, centerY), 1200f, 300) }
                shown(2)
                compose.onNodeWithTag("banner").performTouchInput { swipeWithVelocity(Offset(width * 0.65f, centerY), Offset(width * 0.35f, centerY), 1200f, 300) }
                shown(3)
                assertEquals(setOf("/carousel/1.png", "/carousel/2.png", "/carousel/3.png"), backend.paths.filter { it.startsWith("/carousel/") }.toSet())
                assertEquals("自动和手动轮播复用已加载图片", 3, backend.paths.count { it.startsWith("/carousel/") })
                val directory = File(app.getExternalFilesDir(null), "carousel-evidence").apply { mkdirs() }
                File(directory, "normal-frames.txt").writeText(device.executeShellCommand("dumpsys gfxinfo ${app.packageName} framestats"))
            }
        }
    }

    @Test fun carouselRetainsAllImagesAtLargeFontAndNarrowWidth() {
        val font = device.executeShellCommand("settings get system font_scale").trim()
        val size = device.executeShellCommand("wm size").lineSequence().firstOrNull { it.startsWith("Override size:") }?.substringAfter(':')?.trim()
        val density = device.executeShellCommand("wm density").lineSequence().firstOrNull { it.startsWith("Override density:") }?.substringAfter(':')?.trim()
        try {
            device.executeShellCommand("settings put system font_scale 1.3")
            device.executeShellCommand("wm size 1080x1920")
            device.executeShellCommand("wm density 480")
            MockWanServer().use { backend ->
                configure(backend)
                reset()
                launch(backend).useScenario(compose) {
                    shown(1)
                    for (id in 2..3) {
                        compose.onNodeWithTag("banner").performScrollToIndex(id - 1)
                        shown(id)
                    }
                    capture("font130-width360")
                }
            }
        } finally {
            device.executeShellCommand("settings put system font_scale $font")
            device.executeShellCommand("wm size ${size ?: "reset"}")
            device.executeShellCommand("wm density ${density ?: "reset"}")
        }
    }
}
