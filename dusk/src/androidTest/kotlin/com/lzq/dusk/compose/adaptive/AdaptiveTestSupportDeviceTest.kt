/** 校验限时主线程读写和页面收尾，覆盖持续重绘、异常与超时撤销。 */
package com.lzq.dusk.compose.adaptive

import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class AdaptiveTestSupportDeviceTest {
    @get:Rule(order = 0) val guard: TestRule = AdaptiveDeviceGuard()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var page: ComponentActivity

    @Before fun rememberPage() { page = compose.activity }
    @After fun finishPage() { finishAdaptiveActivity(compose, page) }

    @Test fun mainThreadAccessReturnsValueAndOriginalFailure() {
        assertTrue(adaptiveMainThread { Looper.myLooper() == Looper.getMainLooper() })
        val expected = AssertionError("受控主线程异常")
        val actual = runCatching { adaptiveMainThread { throw expected } }.exceptionOrNull()
        assertSame(expected, actual)
    }

    @Test fun timedOutQueuedActionIsCancelled() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val invoked = AtomicBoolean()
        Handler(Looper.getMainLooper()).post {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS)) { "受控阻塞未解除" }
        }
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            val failure = runCatching { adaptiveMainThread(50) { invoked.set(true) } }.exceptionOrNull()
            assertNotNull("必须确实触发超时", failure)
            assertTrue(failure is AssertionError && failure.message.orEmpty().contains("主线程操作超过"))
        } finally {
            release.countDown()
        }
        adaptiveMainThread { assertFalse("超时操作不能稍后执行", invoked.get()) }
    }

    @Test fun closingTwiceStillRequiresDestroyedActivity() {
        finishAdaptiveActivity(compose, page)
        assertTrue(adaptiveMainThread { page.isDestroyed })
        finishAdaptiveActivity(compose, page)
        assertTrue(adaptiveMainThread { page.isDestroyed })
    }

    @Test fun continuousRedrawAllowsBoundedReadAndDestruction() {
        val view = adaptiveMainThread {
            RedrawView(page).also { page.addContentView(it, ViewGroup.LayoutParams(100, 100)) }
        }
        val deadline = SystemClock.elapsedRealtime() + 3_000
        while (view.draws.get() < 5 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(10)
        assertTrue("必须确实发生持续重绘", view.draws.get() >= 5)
        assertTrue(adaptiveMainThread(2_000) { !page.isDestroyed })
        finishAdaptiveActivity(compose, page, 5_000)
        assertTrue("重绘中收尾也必须销毁页面", adaptiveMainThread { page.isDestroyed })
    }

    private class RedrawView(context: Context) : View(context) {
        val draws = AtomicInteger()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            draws.incrementAndGet()
            invalidate()
        }
    }
}
