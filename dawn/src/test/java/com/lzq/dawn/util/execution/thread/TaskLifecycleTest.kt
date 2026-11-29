package com.lzq.dawn.util.execution.thread

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 验证任务计算、终态互斥、周期交付及取消后的资源释放。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class TaskLifecycleTest {
    private val tasks = mutableListOf<Probe>()

    @After fun releaseTasks() {
        tasks.forEach { it.cancel(false) }
    }

    @Test fun successfulTaskComputesAndDeliversOnlyOnce() {
        val task = probe { "结果" }

        task.run()
        task.run()

        assertEquals(1, task.calls.get())
        assertEquals(listOf("成功:结果"), task.events)
        assertTrue(task.isDone)
        assertFalse(task.isCanceled)
    }

    @Test fun backgroundFailureKeepsTheOriginalThrowableAndEndsTheTask() {
        val expected = IllegalStateException("预期异常")
        val task = probe { throw expected }

        task.run()

        assertSame(expected, task.failure)
        assertEquals(listOf("失败"), task.events)
        assertTrue(task.isDone)
        assertFalse(task.isCanceled)
    }

    @Test fun periodicTaskCanComputeRepeatedlyUntilCanceled() {
        val task = probe { "周期结果" }
        task.setSchedule(true)

        task.run()
        task.run()
        assertFalse(task.isDone)
        task.cancel(false)
        task.run()

        assertEquals(2, task.calls.get())
        assertEquals(listOf("成功:周期结果", "成功:周期结果", "取消"), task.events)
        assertTrue(task.isCanceled)
    }

    @Test fun cancellationBeforeExecutionSuppressesCalculationAndIsIdempotent() {
        val task = probe { "不能交付" }

        task.cancel(false)
        task.cancel()
        task.run()

        assertEquals(0, task.calls.get())
        assertEquals(listOf("取消"), task.events)
        assertTrue(task.isDone)
    }

    @Test fun cancelingDuringCalculationSuppressesItsLateResult() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val task = probe { entered.countDown(); release.await(); "过期结果" }
        val worker = Thread(task)
        try {
            worker.start()
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            task.cancel(false)
            release.countDown()
            worker.join(5000)

            assertFalse(worker.isAlive)
            assertEquals(listOf("取消"), task.events)
        } finally {
            release.countDown()
            task.cancel()
            worker.join(5000)
        }
    }

    @Test fun timeoutInterruptsCalculationAndDeliversOnlyTheTimeoutCallback() {
        val entered = CountDownLatch(1)
        val timedOut = CountDownLatch(1)
        val task = probe { entered.countDown(); CountDownLatch(1).await(); "不能交付" }
        task.setTimeout(100, object : Task.OnTimeoutListener {
            override fun onTimeout() { task.events.add("超时"); timedOut.countDown() }
        })
        val worker = Thread(task)
        try {
            worker.start()
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertTrue(timedOut.await(5, TimeUnit.SECONDS))
            worker.join(5000)
            task.cancel()

            assertFalse(worker.isAlive)
            assertEquals(listOf("超时"), task.events)
            assertTrue(task.isDone)
        } finally {
            worker.interrupt()
            worker.join(5000)
        }
    }

    @Test fun negativeTimeoutIsRejectedBeforeExecution() {
        val task = probe { "结果" }

        assertThrows(IllegalArgumentException::class.java) { task.setTimeout(-1, null) }
        assertThrows(IllegalArgumentException::class.java) { task.setTimeout(Long.MAX_VALUE, null) }

        assertEquals(0, task.calls.get())
        assertFalse(task.isDone)
    }

    @Test fun timeoutThatOverflowsAfterConfigurationFailsOnceAndReleasesRegistration() {
        val task = probe { "不得开始计算" }
        val overflowAfter = System.currentTimeMillis() + 1_000L
        task.setTimeout(Long.MAX_VALUE - overflowAfter, object : Task.OnTimeoutListener {
            override fun onTimeout() { fail("初始化失败不得交付超时回调") }
        })
        val pool = Executors.newSingleThreadExecutor()
        ThreadUtils.TASK_POOL_MAP[task] = pool
        try {
            // 等待真实墙钟跨过配置时合法的边界，不改系统时钟或私有状态。
            val waitMillis = maxOf(0L, overflowAfter - System.currentTimeMillis()) + 50L
            CountDownLatch(1).await(waitMillis, TimeUnit.MILLISECONDS)
            assertTrue(System.currentTimeMillis() > overflowAfter)

            task.run()
            task.run()

            assertEquals(0, task.calls.get())
            assertEquals(listOf("失败"), task.events)
            assertTrue(task.failure is IllegalArgumentException)
            assertTrue(task.isDone)
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            val next = probe { "后续结果" }
            next.run()
            assertEquals(listOf("成功:后续结果"), next.events)
        } finally { pool.shutdownNow() }
    }

    @Test fun rejectedCompletionDeliveryStillReleasesTheTaskRegistration() {
        val task = probe { "结果" }
        val pool = Executors.newSingleThreadExecutor()
        task.setDeliver(Executor { throw RejectedExecutionException("回调执行器已关闭") })
        ThreadUtils.TASK_POOL_MAP[task] = pool
        try {
            assertThrows(RejectedExecutionException::class.java) { task.run() }

            assertTrue(task.isDone)
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(task.events.isEmpty())
        } finally { pool.shutdownNow() }
    }

    @Test fun rejectedPeriodicDeliveryTerminatesAndPreventsLaterCalculations() {
        val task = probe { "周期结果" }
        val pool = Executors.newSingleThreadExecutor()
        task.setSchedule(true)
        task.setDeliver(Executor { throw RejectedExecutionException("回调执行器已关闭") })
        ThreadUtils.TASK_POOL_MAP[task] = pool
        try {
            assertThrows(RejectedExecutionException::class.java) { task.run() }
            task.run()

            assertEquals(1, task.calls.get())
            assertTrue(task.isDone)
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(task.events.isEmpty())
        } finally { pool.shutdownNow() }
    }

    @Test fun synchronousThrowingTerminalCallbacksDeliverOnceAndReleaseRegistration() {
        for (terminal in listOf("成功", "失败", "取消")) {
            val callbacks = AtomicInteger()
            val pool = Executors.newSingleThreadExecutor()
            val task = object : Task<String>() {
                init { setDeliver(Executor { it.run() }) }
                override fun doInBackground(): String {
                    if (terminal == "失败") throw IllegalStateException("后台失败")
                    return "结果"
                }
                private fun throwCallback(): Unit {
                    callbacks.incrementAndGet()
                    throw IllegalArgumentException("回调失败")
                }
                override fun onSuccess(result: String) = throwCallback()
                override fun onFail(t: Throwable) = throwCallback()
                override fun onCancel() = throwCallback()
            }
            ThreadUtils.TASK_POOL_MAP[task] = pool
            try {
                assertThrows(IllegalArgumentException::class.java) {
                    if (terminal == "取消") task.cancel(false) else task.run()
                }

                assertEquals(terminal, 1, callbacks.get())
                assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
                assertTrue(task.isDone)
                task.cancel(false)
            } finally {
                pool.shutdownNow()
            }
        }
    }

    @Test fun submittingToAClosedPoolThrowsAndDoesNotLeaveARegisteredTask() {
        val task = probe { "不能执行" }
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        pool.shutdownNow()

        assertThrows(RejectedExecutionException::class.java) { ThreadUtils.executeByCustom(pool, task) }

        assertEquals(0, task.calls.get())
        assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
    }

    private fun probe(body: () -> String) = Probe(body).also(tasks::add)

    private class Probe(private val body: () -> String) : Task<String>() {
        val calls = AtomicInteger()
        val events = CopyOnWriteArrayList<String>()
        var failure: Throwable? = null
        init { setDeliver(Executor { it.run() }) }
        override fun doInBackground(): String { calls.incrementAndGet(); return body() }
        override fun onSuccess(result: String) { events.add("成功:$result") }
        override fun onCancel() { events.add("取消") }
        override fun onFail(t: Throwable) { failure = t; events.add("失败") }
    }
}
