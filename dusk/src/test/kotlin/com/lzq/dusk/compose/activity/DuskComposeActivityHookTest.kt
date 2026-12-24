/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面内容前置钩子回归
 *
 * 宿主需要在 `setContent` 之前准备依赖与启动参数；钩子必须在内容组合前执行且只执行一次。
 */
package com.lzq.dusk.compose.activity

import android.os.Bundle
import android.view.View
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.CrashRecovery
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** 验证 `beforeSetContent` 的调用时机。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskComposeActivityHookTest {
    @Test
    fun beforeSetContentRunsOnceBeforeContent() {
        val controller = Robolectric.buildActivity(HookActivity::class.java)
        controller.setup()
        val activity = controller.get()
        assertEquals("钩子必须先于内容执行", "before", activity.events.first())
        assertEquals(1, activity.events.count { it == "before" })
        assertTrue(activity.events.contains("content"))
    }

    @Test
    fun crashRecoveryPendingStillWaitsForHostReadyGate() {
        val directory = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "crash-recovery-gate").apply { mkdirs() }
        val recovery = CrashRecovery(directory)
        recovery.pending.value = "1700000000000:java.lang.IllegalStateException"
        val container = Dusk.container()
        container.crashRecovery = recovery
        try {
            val controller = Robolectric.buildActivity(GatedActivity::class.java)
            controller.setup()
            val activity = controller.get()
            val content = activity.findViewById<View>(android.R.id.content)

            content.viewTreeObserver.dispatchOnPreDraw()

            assertFalse("宿主未就绪时即使存在崩溃恢复也不得放行首帧", activity.events.contains("dismissed"))
            assertTrue("宿主门闩必须被询问", activity.readyChecks > 0)

            ShadowSystemClock.advanceBy(Duration.ofMillis(CRASH_RECOVERY_HOLD_LIMIT_MILLIS / 2))
            content.viewTreeObserver.dispatchOnPreDraw()

            assertFalse("等待上限之内不得放行首帧", activity.events.contains("dismissed"))

            activity.ready = true
            content.viewTreeObserver.dispatchOnPreDraw()
            content.viewTreeObserver.dispatchOnPreDraw()

            assertEquals("宿主就绪后必须放行首帧且退场只回调一次", 1, activity.events.count { it == "dismissed" })
        } finally {
            container.crashRecovery = null
            DuskContainer.reset()
        }
    }

    @Test
    fun crashRecoveryPendingReleasesFirstFrameAfterHoldLimit() {
        val directory = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "crash-recovery-limit").apply { mkdirs() }
        val recovery = CrashRecovery(directory)
        recovery.pending.value = "1700000000000:java.lang.IllegalStateException"
        val container = Dusk.container()
        container.crashRecovery = recovery
        try {
            val controller = Robolectric.buildActivity(GatedActivity::class.java)
            controller.setup()
            val activity = controller.get()
            val content = activity.findViewById<View>(android.R.id.content)

            content.viewTreeObserver.dispatchOnPreDraw()

            assertFalse("宿主一直未就绪时上限之内仍需等待", activity.events.contains("dismissed"))

            ShadowSystemClock.advanceBy(Duration.ofMillis(CRASH_RECOVERY_HOLD_LIMIT_MILLIS))
            content.viewTreeObserver.dispatchOnPreDraw()
            content.viewTreeObserver.dispatchOnPreDraw()

            assertEquals("超时后必须放行首帧，保证崩溃恢复入口可达且退场只回调一次", 1, activity.events.count { it == "dismissed" })
        } finally {
            container.crashRecovery = null
            DuskContainer.reset()
        }
    }

    @Test
    fun hostReadyGateHasNoTimeLimitWithoutCrashRecovery() {
        DuskContainer.reset()
        val container = Dusk.container()
        container.crashRecovery = null
        try {
            val controller = Robolectric.buildActivity(GatedActivity::class.java)
            controller.setup()
            val activity = controller.get()
            val content = activity.findViewById<View>(android.R.id.content)

            ShadowSystemClock.advanceBy(Duration.ofMillis(CRASH_RECOVERY_HOLD_LIMIT_MILLIS * 10))
            content.viewTreeObserver.dispatchOnPreDraw()

            assertFalse("普通启动没有超时放行，首帧停留完全由宿主决定", activity.events.contains("dismissed"))

            activity.ready = true
            content.viewTreeObserver.dispatchOnPreDraw()
            content.viewTreeObserver.dispatchOnPreDraw()

            assertEquals("宿主就绪后必须放行首帧且退场只回调一次", 1, activity.events.count { it == "dismissed" })
        } finally {
            DuskContainer.reset()
        }
    }

    /** 记录钩子与内容执行顺序的测试页面。 */
    class HookActivity : DuskComposeActivity() {
        /** 执行顺序记录。 */
        val events = mutableListOf<String>()

        override fun beforeSetContent(savedInstanceState: Bundle?) {
            events += "before"
        }

        @Composable
        override fun content() {
            events += "content"
        }
    }
}

/** 带宿主就绪门闩的测试页面。 */
class GatedActivity : DuskComposeActivity() {
    /** 执行顺序记录。 */
    val events = mutableListOf<String>()

    /** 是否允许首帧绘制。 */
    var ready = false

    /** isReadyForContent 被询问的次数。 */
    var readyChecks = 0

    override fun isReadyForContent(): Boolean {
        readyChecks += 1
        return ready
    }

    override fun onSplashScreenDismissed() {
        events += "dismissed"
    }

    override fun beforeSetContent(savedInstanceState: Bundle?) {
        events += "before"
    }

    @Composable
    override fun content() {
        events += "content"
    }
}
