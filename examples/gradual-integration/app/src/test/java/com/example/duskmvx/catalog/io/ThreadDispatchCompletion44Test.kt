package com.example.duskmvx.catalog.io

import android.os.Looper
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * 在独立模拟版本中逐项观察分发、延迟和周期重载的正常结果。
 * 同一测试使用完全部共享池后统一关闭，避免后续重载复用已经关闭的池。
 */
@Config(sdk = [32])
class ThreadDispatchCompletion44Test : IoCatalogTestBase() {
    private val ownedTasks = mutableListOf<ThreadCompletion44Probe>()
    private val ownedPools = linkedSetOf<ExecutorService>()
    private val ownerThread = Thread.currentThread()
    private val customPool by lazy {
        ownPool(ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue<Runnable>(),
            ThreadFactory { work ->
                Thread(work, "thread-completion-custom").apply {
                    priority = Thread.NORM_PRIORITY
                    isDaemon = false
                }
            }))
    }

    /** 各重载直接调用一次，各自比对完整固定业务值及对应的真实观察。 */
    @Test
    fun allFortyFourDispatchOverloadsCompleteWithIndependentResults() {
        assertSame(Looper.getMainLooper().thread, ownerThread)

        val case01 = probe("cached-immediate-default", ThreadUtils.cachedPool, Thread.NORM_PRIORITY, 0L, 0L)
        case01.beforeDispatch()
        ThreadUtils.executeByCached(case01)
        assertEquals(listOf(ThreadCompletion44Value("cached-immediate-default", 1, 42)), awaitObserved(case01))

        val case02 = probe("cached-immediate-priority", ThreadUtils.getCachedPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, 0L)
        case02.beforeDispatch()
        ThreadUtils.executeByCached(case02, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cached-immediate-priority", 1, 42)), awaitObserved(case02))

        val case03 = probe("cached-periodic-initial-default", ThreadUtils.cachedPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case03.beforeDispatch()
        ThreadUtils.executeByCachedAtFixRate(case03, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cached-periodic-initial-default", 1, 42), ThreadCompletion44Value("cached-periodic-initial-default", 2, 42), ThreadCompletion44Value("cached-periodic-initial-default", 3, 42)), awaitObserved(case03))

        val case04 = probe("cached-periodic-initial-priority", ThreadUtils.getCachedPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case04.beforeDispatch()
        ThreadUtils.executeByCachedAtFixRate(case04, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cached-periodic-initial-priority", 1, 42), ThreadCompletion44Value("cached-periodic-initial-priority", 2, 42), ThreadCompletion44Value("cached-periodic-initial-priority", 3, 42)), awaitObserved(case04))

        val case05 = probe("cached-periodic-default", ThreadUtils.cachedPool, Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case05.beforeDispatch()
        ThreadUtils.executeByCachedAtFixRate(case05, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cached-periodic-default", 1, 42), ThreadCompletion44Value("cached-periodic-default", 2, 42), ThreadCompletion44Value("cached-periodic-default", 3, 42)), awaitObserved(case05))

        val case06 = probe("cached-periodic-priority", ThreadUtils.getCachedPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, PERIOD_MILLIS)
        case06.beforeDispatch()
        ThreadUtils.executeByCachedAtFixRate(case06, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cached-periodic-priority", 1, 42), ThreadCompletion44Value("cached-periodic-priority", 2, 42), ThreadCompletion44Value("cached-periodic-priority", 3, 42)), awaitObserved(case06))

        val case07 = probe("cached-delayed-default", ThreadUtils.cachedPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case07.beforeDispatch()
        ThreadUtils.executeByCachedWithDelay(case07, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cached-delayed-default", 1, 42)), awaitObserved(case07))

        val case08 = probe("cached-delayed-priority", ThreadUtils.getCachedPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case08.beforeDispatch()
        ThreadUtils.executeByCachedWithDelay(case08, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cached-delayed-priority", 1, 42)), awaitObserved(case08))

        val case09 = probe("cpu-immediate-default", ThreadUtils.cpuPool, Thread.NORM_PRIORITY, 0L, 0L)
        case09.beforeDispatch()
        ThreadUtils.executeByCpu(case09)
        assertEquals(listOf(ThreadCompletion44Value("cpu-immediate-default", 1, 42)), awaitObserved(case09))

        val case10 = probe("cpu-immediate-priority", ThreadUtils.getCpuPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, 0L)
        case10.beforeDispatch()
        ThreadUtils.executeByCpu(case10, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cpu-immediate-priority", 1, 42)), awaitObserved(case10))

        val case11 = probe("cpu-periodic-initial-default", ThreadUtils.cpuPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case11.beforeDispatch()
        ThreadUtils.executeByCpuAtFixRate(case11, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cpu-periodic-initial-default", 1, 42), ThreadCompletion44Value("cpu-periodic-initial-default", 2, 42), ThreadCompletion44Value("cpu-periodic-initial-default", 3, 42)), awaitObserved(case11))

        val case12 = probe("cpu-periodic-initial-priority", ThreadUtils.getCpuPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case12.beforeDispatch()
        ThreadUtils.executeByCpuAtFixRate(case12, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cpu-periodic-initial-priority", 1, 42), ThreadCompletion44Value("cpu-periodic-initial-priority", 2, 42), ThreadCompletion44Value("cpu-periodic-initial-priority", 3, 42)), awaitObserved(case12))

        val case13 = probe("cpu-periodic-default", ThreadUtils.cpuPool, Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case13.beforeDispatch()
        ThreadUtils.executeByCpuAtFixRate(case13, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cpu-periodic-default", 1, 42), ThreadCompletion44Value("cpu-periodic-default", 2, 42), ThreadCompletion44Value("cpu-periodic-default", 3, 42)), awaitObserved(case13))

        val case14 = probe("cpu-periodic-priority", ThreadUtils.getCpuPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, PERIOD_MILLIS)
        case14.beforeDispatch()
        ThreadUtils.executeByCpuAtFixRate(case14, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cpu-periodic-priority", 1, 42), ThreadCompletion44Value("cpu-periodic-priority", 2, 42), ThreadCompletion44Value("cpu-periodic-priority", 3, 42)), awaitObserved(case14))

        val case15 = probe("cpu-delayed-default", ThreadUtils.cpuPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case15.beforeDispatch()
        ThreadUtils.executeByCpuWithDelay(case15, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("cpu-delayed-default", 1, 42)), awaitObserved(case15))

        val case16 = probe("cpu-delayed-priority", ThreadUtils.getCpuPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case16.beforeDispatch()
        ThreadUtils.executeByCpuWithDelay(case16, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("cpu-delayed-priority", 1, 42)), awaitObserved(case16))

        val case17 = probe("custom-immediate-default", customPool, Thread.NORM_PRIORITY, 0L, 0L)
        case17.beforeDispatch()
        ThreadUtils.executeByCustom(customPool, case17)
        assertEquals(listOf(ThreadCompletion44Value("custom-immediate-default", 1, 42)), awaitObserved(case17))

        val case18 = probe("custom-periodic-initial-default", customPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case18.beforeDispatch()
        ThreadUtils.executeByCustomAtFixRate(customPool, case18, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("custom-periodic-initial-default", 1, 42), ThreadCompletion44Value("custom-periodic-initial-default", 2, 42), ThreadCompletion44Value("custom-periodic-initial-default", 3, 42)), awaitObserved(case18))

        val case19 = probe("custom-periodic-default", customPool, Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case19.beforeDispatch()
        ThreadUtils.executeByCustomAtFixRate(customPool, case19, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("custom-periodic-default", 1, 42), ThreadCompletion44Value("custom-periodic-default", 2, 42), ThreadCompletion44Value("custom-periodic-default", 3, 42)), awaitObserved(case19))

        val case20 = probe("custom-delayed-default", customPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case20.beforeDispatch()
        ThreadUtils.executeByCustomWithDelay(customPool, case20, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("custom-delayed-default", 1, 42)), awaitObserved(case20))

        val case21 = probe("fixed-immediate-default", ThreadUtils.getFixedPool(FIXED_SIZE), Thread.NORM_PRIORITY, 0L, 0L)
        case21.beforeDispatch()
        ThreadUtils.executeByFixed(FIXED_SIZE, case21)
        assertEquals(listOf(ThreadCompletion44Value("fixed-immediate-default", 1, 42)), awaitObserved(case21))

        val case22 = probe("fixed-immediate-priority", ThreadUtils.getFixedPool(FIXED_SIZE, EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, 0L)
        case22.beforeDispatch()
        ThreadUtils.executeByFixed(FIXED_SIZE, case22, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("fixed-immediate-priority", 1, 42)), awaitObserved(case22))

        val case23 = probe("fixed-periodic-initial-default", ThreadUtils.getFixedPool(FIXED_SIZE), Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case23.beforeDispatch()
        ThreadUtils.executeByFixedAtFixRate(FIXED_SIZE, case23, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("fixed-periodic-initial-default", 1, 42), ThreadCompletion44Value("fixed-periodic-initial-default", 2, 42), ThreadCompletion44Value("fixed-periodic-initial-default", 3, 42)), awaitObserved(case23))

        val case24 = probe("fixed-periodic-initial-priority", ThreadUtils.getFixedPool(FIXED_SIZE, EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case24.beforeDispatch()
        ThreadUtils.executeByFixedAtFixRate(FIXED_SIZE, case24, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("fixed-periodic-initial-priority", 1, 42), ThreadCompletion44Value("fixed-periodic-initial-priority", 2, 42), ThreadCompletion44Value("fixed-periodic-initial-priority", 3, 42)), awaitObserved(case24))

        val case25 = probe("fixed-periodic-default", ThreadUtils.getFixedPool(FIXED_SIZE), Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case25.beforeDispatch()
        ThreadUtils.executeByFixedAtFixRate(FIXED_SIZE, case25, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("fixed-periodic-default", 1, 42), ThreadCompletion44Value("fixed-periodic-default", 2, 42), ThreadCompletion44Value("fixed-periodic-default", 3, 42)), awaitObserved(case25))

        val case26 = probe("fixed-periodic-priority", ThreadUtils.getFixedPool(FIXED_SIZE, EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, PERIOD_MILLIS)
        case26.beforeDispatch()
        ThreadUtils.executeByFixedAtFixRate(FIXED_SIZE, case26, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("fixed-periodic-priority", 1, 42), ThreadCompletion44Value("fixed-periodic-priority", 2, 42), ThreadCompletion44Value("fixed-periodic-priority", 3, 42)), awaitObserved(case26))

        val case27 = probe("fixed-delayed-default", ThreadUtils.getFixedPool(FIXED_SIZE), Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case27.beforeDispatch()
        ThreadUtils.executeByFixedWithDelay(FIXED_SIZE, case27, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("fixed-delayed-default", 1, 42)), awaitObserved(case27))

        val case28 = probe("fixed-delayed-priority", ThreadUtils.getFixedPool(FIXED_SIZE, EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case28.beforeDispatch()
        ThreadUtils.executeByFixedWithDelay(FIXED_SIZE, case28, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("fixed-delayed-priority", 1, 42)), awaitObserved(case28))

        val case29 = probe("io-immediate-default", ThreadUtils.ioPool, Thread.NORM_PRIORITY, 0L, 0L)
        case29.beforeDispatch()
        ThreadUtils.executeByIo(case29)
        assertEquals(listOf(ThreadCompletion44Value("io-immediate-default", 1, 42)), awaitObserved(case29))

        val case30 = probe("io-immediate-priority", ThreadUtils.getIoPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, 0L)
        case30.beforeDispatch()
        ThreadUtils.executeByIo(case30, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("io-immediate-priority", 1, 42)), awaitObserved(case30))

        val case31 = probe("io-periodic-initial-default", ThreadUtils.ioPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case31.beforeDispatch()
        ThreadUtils.executeByIoAtFixRate(case31, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("io-periodic-initial-default", 1, 42), ThreadCompletion44Value("io-periodic-initial-default", 2, 42), ThreadCompletion44Value("io-periodic-initial-default", 3, 42)), awaitObserved(case31))

        val case32 = probe("io-periodic-initial-priority", ThreadUtils.getIoPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case32.beforeDispatch()
        ThreadUtils.executeByIoAtFixRate(case32, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("io-periodic-initial-priority", 1, 42), ThreadCompletion44Value("io-periodic-initial-priority", 2, 42), ThreadCompletion44Value("io-periodic-initial-priority", 3, 42)), awaitObserved(case32))

        val case33 = probe("io-periodic-default", ThreadUtils.ioPool, Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case33.beforeDispatch()
        ThreadUtils.executeByIoAtFixRate(case33, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("io-periodic-default", 1, 42), ThreadCompletion44Value("io-periodic-default", 2, 42), ThreadCompletion44Value("io-periodic-default", 3, 42)), awaitObserved(case33))

        val case34 = probe("io-periodic-priority", ThreadUtils.getIoPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, PERIOD_MILLIS)
        case34.beforeDispatch()
        ThreadUtils.executeByIoAtFixRate(case34, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("io-periodic-priority", 1, 42), ThreadCompletion44Value("io-periodic-priority", 2, 42), ThreadCompletion44Value("io-periodic-priority", 3, 42)), awaitObserved(case34))

        val case35 = probe("io-delayed-default", ThreadUtils.ioPool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case35.beforeDispatch()
        ThreadUtils.executeByIoWithDelay(case35, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("io-delayed-default", 1, 42)), awaitObserved(case35))

        val case36 = probe("io-delayed-priority", ThreadUtils.getIoPool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case36.beforeDispatch()
        ThreadUtils.executeByIoWithDelay(case36, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("io-delayed-priority", 1, 42)), awaitObserved(case36))

        val case37 = probe("single-immediate-default", ThreadUtils.singlePool, Thread.NORM_PRIORITY, 0L, 0L)
        case37.beforeDispatch()
        ThreadUtils.executeBySingle(case37)
        assertEquals(listOf(ThreadCompletion44Value("single-immediate-default", 1, 42)), awaitObserved(case37))

        val case38 = probe("single-immediate-priority", ThreadUtils.getSinglePool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, 0L)
        case38.beforeDispatch()
        ThreadUtils.executeBySingle(case38, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("single-immediate-priority", 1, 42)), awaitObserved(case38))

        val case39 = probe("single-periodic-initial-default", ThreadUtils.singlePool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case39.beforeDispatch()
        ThreadUtils.executeBySingleAtFixRate(case39, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("single-periodic-initial-default", 1, 42), ThreadCompletion44Value("single-periodic-initial-default", 2, 42), ThreadCompletion44Value("single-periodic-initial-default", 3, 42)), awaitObserved(case39))

        val case40 = probe("single-periodic-initial-priority", ThreadUtils.getSinglePool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, PERIOD_MILLIS)
        case40.beforeDispatch()
        ThreadUtils.executeBySingleAtFixRate(case40, INITIAL_DELAY_MILLIS, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("single-periodic-initial-priority", 1, 42), ThreadCompletion44Value("single-periodic-initial-priority", 2, 42), ThreadCompletion44Value("single-periodic-initial-priority", 3, 42)), awaitObserved(case40))

        val case41 = probe("single-periodic-default", ThreadUtils.singlePool, Thread.NORM_PRIORITY, 0L, PERIOD_MILLIS)
        case41.beforeDispatch()
        ThreadUtils.executeBySingleAtFixRate(case41, PERIOD_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("single-periodic-default", 1, 42), ThreadCompletion44Value("single-periodic-default", 2, 42), ThreadCompletion44Value("single-periodic-default", 3, 42)), awaitObserved(case41))

        val case42 = probe("single-periodic-priority", ThreadUtils.getSinglePool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, 0L, PERIOD_MILLIS)
        case42.beforeDispatch()
        ThreadUtils.executeBySingleAtFixRate(case42, PERIOD_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("single-periodic-priority", 1, 42), ThreadCompletion44Value("single-periodic-priority", 2, 42), ThreadCompletion44Value("single-periodic-priority", 3, 42)), awaitObserved(case42))

        val case43 = probe("single-delayed-default", ThreadUtils.singlePool, Thread.NORM_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case43.beforeDispatch()
        ThreadUtils.executeBySingleWithDelay(case43, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS)
        assertEquals(listOf(ThreadCompletion44Value("single-delayed-default", 1, 42)), awaitObserved(case43))

        val case44 = probe("single-delayed-priority", ThreadUtils.getSinglePool(EXPLICIT_PRIORITY), EXPLICIT_PRIORITY, INITIAL_DELAY_MILLIS, 0L)
        case44.beforeDispatch()
        ThreadUtils.executeBySingleWithDelay(case44, INITIAL_DELAY_MILLIS, TimeUnit.MILLISECONDS, EXPLICIT_PRIORITY)
        assertEquals(listOf(ThreadCompletion44Value("single-delayed-priority", 1, 42)), awaitObserved(case44))
    }

    /** 将公开池加入本沙箱的统一释放清单，不逐重载关闭再复用。 */
    private fun ownPool(pool: ExecutorService): ExecutorService {
        ownedPools.add(pool)
        return pool
    }

    /** 每个公开重载使用全新的任务实例与独立结果记录。 */
    private fun probe(label: String, pool: ExecutorService, priority: Int,
        initialDelayMillis: Long, periodMillis: Long): ThreadCompletion44Probe {
        return ThreadCompletion44Probe(label, ownPool(pool), priority, initialDelayMillis, periodMillis)
            .also { ownedTasks.add(it) }
    }

    /**
     * 等待真实终态交付后在测试线程断言，失败原样报告。
     * 定时器以毫秒排程：墙钟下界精确到毫秒，单调时钟仅留两毫秒量化差。
     * 周期下界相对调用起点，不能用相邻工作线程间隔误判合法的迟到补偿。
     */
    private fun awaitObserved(task: ThreadCompletion44Probe): List<ThreadCompletion44Value> {
        assertTrue(task.label + "未在截止时间内交付终态", task.terminalDelivery.await(5L, TimeUnit.SECONDS))
        if (task.failures.isNotEmpty()) {
            throw AssertionError(task.label + "后台执行失败", task.failures.first()).apply {
                task.failures.drop(1).forEach { addSuppressed(it) }
            }
        }
        assertEquals(task.expectedRounds, task.bodyCalls.get())
        assertEquals(task.expectedRounds, task.work.size)
        assertEquals(task.expectedRounds, task.deliveries.size)
        assertEquals(1, task.maximumConcurrentBodies.get())
        assertEquals(0, task.activeBodies.get())
        task.work.forEachIndexed { index, actual ->
            assertEquals(index + 1, actual.round)
            assertNotSame(ownerThread, actual.thread)
            assertNotSame(Looper.getMainLooper().thread, actual.thread)
            assertEquals(task.expectedPriority, actual.priority)
            assertFalse(actual.daemon)
            assertSame(task.expectedPool, actual.pool)
            assertSame(actual.thread, task.deliveries[index].thread)
            val earliestMillis = task.initialDelayMillis + index * task.periodMillis
            assertTrue(task.label + "某轮业务体提前执行",
                actual.wallTimeMillis - task.submittedWallTimeMillis >= earliestMillis)
            assertTrue(task.label + "单调时钟观察到提前执行",
                actual.nanoTime - task.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(earliestMillis - 2L))
        }
        assertTrue(task.isDone)
        assertEquals(if (task.periodMillis == 0L) 0 else 1, task.cancellations.get())
        assertEquals(task.periodMillis > 0L, task.isCanceled)
        assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        if (task.periodMillis > 0L) {
            val quietMillis = INITIAL_DELAY_MILLIS + (task.expectedRounds + 1) * PERIOD_MILLIS + 20L
            assertFalse(task.label + "停止后仍进入额外业务体",
                task.unexpectedBackground.await(quietMillis, TimeUnit.MILLISECONDS))
            assertEquals(3, task.bodyCalls.get())
            assertEquals(3, task.deliveries.size)
        }
        val observed = task.deliveries.map { it.value }
        val cancellations = task.cancellations.get()
        task.cancel(false)
        assertEquals(cancellations, task.cancellations.get())
        assertEquals(observed, task.deliveries.map { it.value })
        assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        return observed
    }

    /** 始终尝试释放全部资源，汇总后重新抛出清理异常，不能静默遗留线程。 */
    @After
    fun releaseOwnedTasksAndPools() {
        val errors = mutableListOf<Throwable>()
        ownedTasks.forEach { task ->
            try { task.cancel(false) } catch (error: Throwable) { errors.add(error) }
        }
        ownedPools.forEach { pool ->
            try { pool.shutdownNow() } catch (error: Throwable) { errors.add(error) }
        }
        ownedPools.forEach { pool ->
            try {
                assertTrue("自有工作池未在截止时间内退出", pool.awaitTermination(5L, TimeUnit.SECONDS))
                assertTrue(pool.isShutdown)
                assertTrue(pool.isTerminated)
                if (pool is ThreadPoolExecutor) {
                    assertEquals(0, pool.poolSize)
                    assertEquals(0, pool.activeCount)
                    assertTrue(pool.queue.isEmpty())
                }
            } catch (error: Throwable) {
                if (error is InterruptedException) Thread.currentThread().interrupt()
                errors.add(error)
            }
        }
        ownedTasks.forEach { task ->
            try { assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task)) }
            catch (error: Throwable) { errors.add(error) }
        }
        if (errors.isNotEmpty()) {
            throw AssertionError("任务或工作池释放失败", errors.first()).apply {
                errors.drop(1).forEach { addSuppressed(it) }
            }
        }
    }

    private companion object {
        const val FIXED_SIZE = 2
        const val EXPLICIT_PRIORITY = 2
        const val INITIAL_DELAY_MILLIS = 120L
        const val PERIOD_MILLIS = 80L
    }
}
