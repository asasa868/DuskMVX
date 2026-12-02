package com.example.duskmvx.catalog.final27

import android.app.Application
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T22:55:00+08:00
 * @version 1.0.0
 * @description Task 生命周期（执行/成功/失败/取消/超时/投递器）与 ThreadUtils 固定速率调度、线程池/类型常量/主线程标记的外部消费者示例。
 *
 * 前置条件：Robolectric API 28 宿主；固定速率任务使用 50ms 周期并在断言后取消；每个任务只调度一次。
 * 限制：超时与定时断言使用 2 秒上限，依赖真实计时器；不验证线程优先级数值。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ThreadTaskFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    /** 记录成功/失败/取消结果的直接交付任务。 */
    private class RecordingTask(
        private val result: Int? = 7,
        private val failure: Throwable? = null,
        private val started: CountDownLatch? = null,
        private val release: CountDownLatch? = null,
        private val runs: CountDownLatch? = null,
        private val runCount: AtomicInteger? = null
    ) : Task<Int>() {
        val success = AtomicInteger(-1)
        val cancelled = AtomicBoolean(false)
        val failed = AtomicBoolean(false)

        override fun doInBackground(): Int {
            started?.countDown()
            release?.await(5, TimeUnit.SECONDS)
            runCount?.incrementAndGet()
            runs?.countDown()
            failure?.let { throw it }
            return result ?: 0
        }

        override fun onSuccess(result: Int) {
            success.set(result)
        }

        override fun onCancel() {
            cancelled.set(true)
        }

        override fun onFail(t: Throwable) {
            failed.set(true)
        }
    }

    @Test fun runDeliversSuccessThroughExplicitExecutor() {
        val received = AtomicInteger(-1)
        val task = object : Task<Int>() {
            override fun doInBackground(): Int = 7
            override fun onSuccess(result: Int) {
                received.set(result)
            }

            override fun onCancel() = Unit
            override fun onFail(t: Throwable) = Unit
        }
        val direct = Executor { it.run() }
        assertSame(task, task.setDeliver(direct))
        task.run()
        assertEquals(7, received.get())
        assertTrue(task.isDone)
    }

    @Test fun failureInvokesOnFail() {
        val task = RecordingTask(failure = IllegalStateException("final27"))
        task.setDeliver(Executor { it.run() })
        task.run()
        assertTrue(task.failed.get())
        assertTrue(task.isDone)
    }

    @Test fun cancelWithInterruptDeliversOnCancel() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val task = RecordingTask(started = started, release = release)
        task.setDeliver(Executor { it.run() })
        val thread = Thread { task.run() }
        thread.start()
        assertTrue(started.await(2, TimeUnit.SECONDS))
        task.cancel(true)
        release.countDown()
        thread.join(2_000)
        assertTrue(task.isCanceled)
        assertTrue(task.cancelled.get())
    }

    @Test fun cancelWithoutInterruptAlsoDeliversOnCancel() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val task = RecordingTask(started = started, release = release)
        task.setDeliver(Executor { it.run() })
        val thread = Thread { task.run() }
        thread.start()
        assertTrue(started.await(2, TimeUnit.SECONDS))
        task.cancel(false)
        release.countDown()
        thread.join(2_000)
        assertTrue(task.isCanceled)
    }

    @Test fun timeoutListenerFiresForSlowBackgroundWork() {
        val listener = CountDownLatch(1)
        val release = CountDownLatch(1)
        val task = object : Task<Int>() {
            override fun doInBackground(): Int {
                release.await(5, TimeUnit.SECONDS)
                return 1
            }

            override fun onSuccess(result: Int) = Unit
            override fun onCancel() = Unit
            override fun onFail(t: Throwable) = Unit
        }
        task.setDeliver(Executor { it.run() })
        val timeoutListener = object : Task.OnTimeoutListener {
            override fun onTimeout() {
                listener.countDown()
            }
        }
        assertSame(task, task.setTimeout(50, timeoutListener))
        val thread = Thread { task.run() }
        thread.start()
        assertTrue(listener.await(2, TimeUnit.SECONDS))
        release.countDown()
        thread.join(2_000)
    }

    @Test fun poolPropertiesExposeExecutorsAndTypeConstants() {
        assertNotNull(ThreadUtils.cachedPool)
        assertNotNull(ThreadUtils.cpuPool)
        assertNotNull(ThreadUtils.ioPool)
        assertNotNull(ThreadUtils.singlePool)
        assertEquals((-1).toByte(), ThreadUtils.TYPE_SINGLE)
        assertEquals((-2).toByte(), ThreadUtils.TYPE_CACHED)
        assertEquals((-4).toByte(), ThreadUtils.TYPE_IO)
        assertEquals((-8).toByte(), ThreadUtils.TYPE_CPU)
        assertEquals(Runtime.getRuntime().availableProcessors(), ThreadUtils.CPU_COUNT)
        assertTrue(ThreadUtils.isMainThread)
        assertNotNull(ThreadUtils.TASK_POOL_MAP)
    }

    @Test fun explicitGlobalDeliverIsReturned() {
        val direct = Executor { it.run() }
        ThreadUtils.setDeliver(direct)
        assertSame(direct, ThreadUtils.globalDeliver)
        ThreadUtils.setDeliver(null)
    }

    /** 提交并等待至少一次固定速率执行，然后取消任务。 */
    private fun awaitFixedRate(start: (Task<Int>) -> Unit) {
        val runs = CountDownLatch(1)
        val count = AtomicInteger()
        val task = RecordingTask(runs = runs, runCount = count)
        start(task)
        assertTrue(runs.await(3, TimeUnit.SECONDS))
        assertTrue(count.get() >= 1)
        task.cancel(true)
    }

    @Test fun cachedFixRateWithInitialDelayRuns() =
        awaitFixedRate { ThreadUtils.executeByCachedAtFixRate(it, 0, 50, TimeUnit.MILLISECONDS) }

    @Test fun cachedFixRateWithPriorityRuns() =
        awaitFixedRate { ThreadUtils.executeByCachedAtFixRate(it, 50, TimeUnit.MILLISECONDS, 5) }

    @Test fun cpuFixRateWithInitialDelayRuns() =
        awaitFixedRate { ThreadUtils.executeByCpuAtFixRate(it, 0, 50, TimeUnit.MILLISECONDS) }

    @Test fun cpuFixRateWithPriorityRuns() =
        awaitFixedRate { ThreadUtils.executeByCpuAtFixRate(it, 50, TimeUnit.MILLISECONDS, 5) }

    @Test fun ioFixRateWithInitialDelayRuns() =
        awaitFixedRate { ThreadUtils.executeByIoAtFixRate(it, 0, 50, TimeUnit.MILLISECONDS) }

    @Test fun ioFixRateWithPriorityRuns() =
        awaitFixedRate { ThreadUtils.executeByIoAtFixRate(it, 50, TimeUnit.MILLISECONDS, 5) }

    @Test fun singleFixRateWithInitialDelayRuns() =
        awaitFixedRate { ThreadUtils.executeBySingleAtFixRate(it, 0, 50, TimeUnit.MILLISECONDS) }

    @Test fun singleFixRateWithPriorityRuns() =
        awaitFixedRate { ThreadUtils.executeBySingleAtFixRate(it, 50, TimeUnit.MILLISECONDS, 5) }

    @Test fun fixedPoolFixRateWithInitialDelayRuns() =
        awaitFixedRate { ThreadUtils.executeByFixedAtFixRate(1, it, 0, 50, TimeUnit.MILLISECONDS) }

    @Test fun fixedPoolFixRateWithPriorityRuns() =
        awaitFixedRate { ThreadUtils.executeByFixedAtFixRate(1, it, 50, TimeUnit.MILLISECONDS, 5) }
}
