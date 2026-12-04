package com.lzq.dusk.statetask

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 在真实安卓运行时验证控件、生命周期及旧入口的可复现缺口。 */
@RunWith(AndroidJUnit4::class)
class StateTaskEmulatorTest {
    @Test fun managedSearchKeepsBWhenSlowAWouldHaveCompleted() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            click(page, "managed-search-interleave")
            awaitText(page, "managed-search-output", "搜索结果：结果：B")
            awaitText(page, "managed-tasks", "活动任务：0")
            val until = SystemClock.elapsedRealtime() + 1_700
            while (SystemClock.elapsedRealtime() < until) {
                assertTrue(text(page, "managed-search-output").contains("搜索结果：结果：B"))
                SystemClock.sleep(20)
            }
            screenshot(page, "managed-search-b")
        }
    }

    @Test fun managedRepeatedRefreshStartsOneRequestAndCanRefreshAgain() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            click(page, "managed-refresh", times = 2)
            awaitText(page, "managed-refresh-output", "第 1 次刷新完成")
            awaitText(page, "managed-tasks", "活动任务：0")
            awaitText(page, "managed-effect", "刷新完成")
            click(page, "managed-refresh")
            awaitText(page, "managed-refresh-output", "第 2 次刷新完成")
            screenshot(page, "managed-refresh")
        }
    }

    @Test fun managedFastRegionKeepsLoadingUntilSlowRegionCompletes() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            click(page, "managed-parallel")
            awaitText(page, "managed-parallel-output", "右区：右区数据")
            awaitText(page, "managed-tasks", "活动任务：1")
            assertEquals("活动任务：1", text(page, "managed-tasks"))
            assertTrue(text(page, "managed-parallel-output").contains("左区：无"))
            awaitText(page, "managed-parallel-output", "左区：左区数据")
            awaitText(page, "managed-tasks", "活动任务：0")
            screenshot(page, "managed-parallel")
        }
    }

    @Test fun managedCancellingLeftDoesNotCancelRightOrReportBusinessFailure() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            // 同一主线程回合先发起再取消，避免设备速度影响取消时机。
            page.onActivity { activity ->
                button(activity, "managed-parallel").performClick()
                button(activity, "managed-cancel-left").performClick()
            }
            awaitText(page, "managed-parallel-output", "右区：右区数据")
            awaitText(page, "managed-tasks", "活动任务：0")
            assertEquals("左区：无；右区：右区数据", text(page, "managed-parallel-output"))
            screenshot(page, "managed-left-cancelled")
        }
    }

    @Test fun managedRightErrorSurvivesLeftSuccess() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            click(page, "managed-parallel-error")
            awaitText(page, "managed-parallel-output", "右区：右区离线")
            awaitText(page, "managed-tasks", "活动任务：1")
            assertEquals("活动任务：1", text(page, "managed-tasks"))
            awaitText(page, "managed-parallel-output", "左区：左区数据")
            awaitText(page, "managed-tasks", "活动任务：0")
            assertTrue(text(page, "managed-parallel-output").contains("右区：右区离线"))
            screenshot(page, "managed-region-error")
        }
    }

    @Test fun recreationKeepsStateAndDoesNotReplayEffect() {
        ActivityScenario.launch(ManagedScenariosActivity::class.java).use { page ->
            click(page, "managed-search-interleave")
            click(page, "managed-refresh")
            awaitText(page, "managed-refresh-output", "第 1 次刷新完成")
            awaitText(page, "managed-tasks", "活动任务：0")
            awaitText(page, "managed-effect", "刷新完成")
            page.recreate()
            awaitText(page, "managed-search-output", "搜索结果：结果：B")
            assertTrue(text(page, "managed-refresh-output").contains("第 1 次刷新完成"))
            assertEquals("活动任务：0", text(page, "managed-tasks"))
            assertEquals("最近一次输出：无", text(page, "managed-effect"))
            screenshot(page, "managed-recreated")
        }
    }

    @Test fun legacySearchReallyOverwritesBWithSlowAOnDevice() {
        ActivityScenario.launch(StateTaskScenariosActivity::class.java).use { page ->
            click(page, "search-interleave")
            awaitText(page, "search-output", "显示：结果：B")
            awaitText(page, "search-output", "显示：结果：A")
            assertTrue(text(page, "search-output").contains("当前输入：B"))
            screenshot(page, "legacy-search-overwritten")
        }
    }

    @Test fun legacyRepeatedRefreshReallyStartsTwoRequestsOnDevice() {
        ActivityScenario.launch(StateTaskScenariosActivity::class.java).use { page ->
            click(page, "refresh-submit", times = 2)
            awaitText(page, "refresh-output", "第 2 次刷新完成")
            screenshot(page, "legacy-duplicate-refresh")
        }
    }

    @Test fun legacyFastRegionReallyEndsGlobalLoadingTooEarlyOnDevice() {
        ActivityScenario.launch(StateTaskScenariosActivity::class.java).use { page ->
            click(page, "parallel-submit")
            awaitText(page, "parallel-output", "右区：右区数据")
            awaitText(page, "parallel-status", "总状态：成功")
            assertEquals("总状态：成功", text(page, "parallel-status"))
            assertTrue(text(page, "parallel-output").contains("左区：无"))
            screenshot(page, "legacy-loading-ended-early")
        }
    }

    private fun <A : Activity> click(page: ActivityScenario<A>, tag: String, times: Int = 1) {
        page.onActivity { activity -> repeat(times) { assertTrue(button(activity, tag).performClick()) } }
    }

    private fun button(activity: Activity, tag: String): Button =
        activity.window.decorView.findViewWithTag(tag) ?: error("找不到按钮：$tag")

    private fun <A : Activity> text(page: ActivityScenario<A>, tag: String): String {
        var result = ""
        page.onActivity { activity ->
            val view = activity.window.decorView.findViewWithTag<TextView>(tag) ?: error("找不到文本：$tag")
            result = view.text.toString()
        }
        return result
    }

    private fun <A : Activity> awaitText(page: ActivityScenario<A>, tag: String, expected: String) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        var last: String
        do {
            last = text(page, tag)
            if (last.contains(expected)) return
            SystemClock.sleep(20)
        } while (SystemClock.elapsedRealtime() < deadline)
        assertTrue("等待页面超时：$tag，期望 $expected，实际 $last", last.contains(expected))
    }

    private fun <A : Activity> screenshot(page: ActivityScenario<A>, name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val copied = CountDownLatch(1)
        var result = PixelCopy.ERROR_UNKNOWN
        lateinit var image: Bitmap
        page.onActivity { activity ->
            val decor = activity.window.decorView
            image = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            // 等待文本更新经过绘制帧，再复制窗口，避免截到断言前的旧画面。
            decor.postOnAnimation {
                decor.postOnAnimation {
                    PixelCopy.request(activity.window, image, { status ->
                        result = status
                        copied.countDown()
                    }, Handler(Looper.getMainLooper()))
                }
            }
        }
        try {
            check(copied.await(5, TimeUnit.SECONDS)) { "等待窗口截图超时" }
            check(result == PixelCopy.SUCCESS) { "窗口截图失败：$result" }
            val directory = checkNotNull(instrumentation.targetContext.getExternalFilesDir("state-task-evidence"))
            check(directory.mkdirs() || directory.isDirectory) { "无法创建截图目录" }
            File(directory, "$name.png").outputStream().use { output ->
                check(image.compress(Bitmap.CompressFormat.PNG, 100, output)) { "无法保存设备截图" }
            }
        } finally {
            image.recycle()
        }
    }
}
