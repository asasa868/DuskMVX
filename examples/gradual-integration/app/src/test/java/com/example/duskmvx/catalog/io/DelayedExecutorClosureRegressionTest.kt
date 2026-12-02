package com.example.duskmvx.catalog.io

import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 独立模拟系统版本隔离共享调度器，验证取消自定义任务后仍能继续调度。
 */
@Config(sdk = [30])
class DelayedExecutorClosureRegressionTest : IoCatalogTestBase() {
    /** 自定义池正常退出不应使后续无关的延迟任务永久失去调度。 */
    @Test
    fun cancelledCustomExecutorDoesNotPoisonLaterTimers() {
        val rejection = CountDownLatch(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closed = object : ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()) {
            override fun execute(command: Runnable) {
                entered.countDown()
                check(release.await(2, TimeUnit.SECONDS)) { "测试交接必须在截止时间内释放" }
                try {
                    super.execute(command)
                } catch (error: RejectedExecutionException) {
                    rejection.countDown()
                    throw error
                }
            }
        }
        val next = DispatchObservingExecutor()
        val cancelled = CancellationProbe()
        val control = CancellationProbe()
        try {
            ThreadUtils.executeByCustomWithDelay(closed, cancelled, 20L, TimeUnit.MILLISECONDS)
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            cancelled.cancel(false)
            closed.shutdownNow()
            release.countDown()
            assertTrue(rejection.await(2, TimeUnit.SECONDS))

            ThreadUtils.executeByCustomWithDelay(next, control, 20L, TimeUnit.MILLISECONDS)

            assertTrue("前一任务取消不能破坏后续调度", next.dispatched.await(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            cancelled.cancel(false)
            control.cancel(false)
            closed.shutdownNow()
            next.shutdownNow()
            assertTrue(closed.awaitTermination(2, TimeUnit.SECONDS))
            assertTrue(next.awaitTermination(2, TimeUnit.SECONDS))
        }
    }
}
