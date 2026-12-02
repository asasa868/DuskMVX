package com.example.duskmvx.catalog.completion567execution

import android.app.Application
import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T23:22:00+08:00
 * @version 1.0.0
 * @description 线程执行域 v3 补强：对 ThreadUtils 的 10 条固定频率(AtFixRate)精确重载逐一真实调度，
 * 每条任务至少真实执行并交付 3 次固定结果后才取消，用闸门与原子计数证明“确实开始、确实重复投递”，
 * 而不是只登记后立刻取消。
 *
 * 依赖初始化：Robolectric API 28 宿主，manifest 为空，主 Looper 为 PAUSED；不依赖 DawnBridge 初始化，
 * 不启动业务模块，不访问外网与用户数据。
 * 调用边界：测试只调用框架公开调度入口，从不自行重复调用 Task.run() 伪造调度；每个用例使用唯一任务实例，
 * 交付器为同步直接执行器。
 * 计时边界：首轮 initialDelay 只做下界断言（与既有 44 重载用例同口径），不依赖精确墙钟，不宣称数学固定周期精度；
 * 周期连续性与重复次数由“3 次真实 doInBackground + 3 次 onSuccess”闸门证明。
 * 整轮边界：探针覆写 run() 并在进入时计数、在 finally 释放，覆盖基类状态检查、doInBackground、onSuccess/onCancel
 * 交付与基类 finally；取消后只等待已进入整轮退出再读取最终快照，因此取消前已获许可的轮次不会漏计。
 * 异常边界：覆写 run() 捕获并重新抛出所有逸出 super.run() 的 Throwable，同时记入 escaped，
 * 不吞异常；onFail 只记录 doInBackground 失败交付，不能替代线程异常出口。
 * 资源边界：不关闭、不修改 ThreadUtils 共享池与全局 Timer（这些入口实际使用共享池）；finally 取消自有任务、
 * 等待取消交付完成、有界等待已进入整轮退出后再断言终态，不杀其他任务。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class Completion567FixedRateConsumerTest {
    /**
     * 用途：验证 executeByCachedAtFixRate(Task, initialDelay, period, TimeUnit) 正常重复执行。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；initialDelay=60ms、period=30ms、默认优先级。
     * 调用：ThreadUtils.executeByCachedAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为 NORM；首轮不早于 initialDelay 下界（55ms）。
     * 边界：不验证数学固定周期精度；共享池不关闭，仅取消本任务。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567CachedAtFixRateInitialDelayExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        probe.beforeDispatch()
        try {
            ThreadUtils.executeByCachedAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(Thread.NORM_PRIORITY, Thread.NORM_PRIORITY, Thread.NORM_PRIORITY), probe.bodyPriorities.take(3))
            assertTrue(probe.firstBodyNanoTime - probe.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(55L))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByCachedAtFixRate(Task, period, TimeUnit, priority) 正常重复执行与优先级效果。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；period=30ms、显式优先级 3。
     * 调用：ThreadUtils.executeByCachedAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为显式 3。
     * 边界：该重载无 initialDelay，不做时间下界断言；不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567CachedAtFixRatePriorityExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        try {
            ThreadUtils.executeByCachedAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(3, 3, 3), probe.bodyPriorities.take(3))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByCpuAtFixRate(Task, initialDelay, period, TimeUnit) 正常重复执行。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；initialDelay=60ms、period=30ms、默认优先级。
     * 调用：ThreadUtils.executeByCpuAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为 NORM；首轮不早于 initialDelay 下界（55ms）。
     * 边界：不验证数学固定周期精度；共享池不关闭，仅取消本任务。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567CpuAtFixRateInitialDelayExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        probe.beforeDispatch()
        try {
            ThreadUtils.executeByCpuAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(Thread.NORM_PRIORITY, Thread.NORM_PRIORITY, Thread.NORM_PRIORITY), probe.bodyPriorities.take(3))
            assertTrue(probe.firstBodyNanoTime - probe.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(55L))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByCpuAtFixRate(Task, period, TimeUnit, priority) 正常重复执行与优先级效果。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；period=30ms、显式优先级 3。
     * 调用：ThreadUtils.executeByCpuAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为显式 3。
     * 边界：该重载无 initialDelay，不做时间下界断言；不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567CpuAtFixRatePriorityExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        try {
            ThreadUtils.executeByCpuAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(3, 3, 3), probe.bodyPriorities.take(3))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByIoAtFixRate(Task, initialDelay, period, TimeUnit) 正常重复执行。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；initialDelay=60ms、period=30ms、默认优先级。
     * 调用：ThreadUtils.executeByIoAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为 NORM；首轮不早于 initialDelay 下界（55ms）。
     * 边界：不验证数学固定周期精度；共享池不关闭，仅取消本任务。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567IoAtFixRateInitialDelayExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        probe.beforeDispatch()
        try {
            ThreadUtils.executeByIoAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(Thread.NORM_PRIORITY, Thread.NORM_PRIORITY, Thread.NORM_PRIORITY), probe.bodyPriorities.take(3))
            assertTrue(probe.firstBodyNanoTime - probe.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(55L))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByIoAtFixRate(Task, period, TimeUnit, priority) 正常重复执行与优先级效果。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；period=30ms、显式优先级 3。
     * 调用：ThreadUtils.executeByIoAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为显式 3。
     * 边界：该重载无 initialDelay，不做时间下界断言；不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567IoAtFixRatePriorityExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        try {
            ThreadUtils.executeByIoAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(3, 3, 3), probe.bodyPriorities.take(3))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeBySingleAtFixRate(Task, initialDelay, period, TimeUnit) 正常重复执行。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；initialDelay=60ms、period=30ms、默认优先级。
     * 调用：ThreadUtils.executeBySingleAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为 NORM；首轮不早于 initialDelay 下界（55ms）。
     * 边界：不验证数学固定周期精度；共享池不关闭，仅取消本任务。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567SingleAtFixRateInitialDelayExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        probe.beforeDispatch()
        try {
            ThreadUtils.executeBySingleAtFixRate(probe, 60L, 30L, TimeUnit.MILLISECONDS)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(Thread.NORM_PRIORITY, Thread.NORM_PRIORITY, Thread.NORM_PRIORITY), probe.bodyPriorities.take(3))
            assertTrue(probe.firstBodyNanoTime - probe.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(55L))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeBySingleAtFixRate(Task, period, TimeUnit, priority) 正常重复执行与优先级效果。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；period=30ms、显式优先级 3。
     * 调用：ThreadUtils.executeBySingleAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为显式 3。
     * 边界：该重载无 initialDelay，不做时间下界断言；不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567SingleAtFixRatePriorityExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        try {
            ThreadUtils.executeBySingleAtFixRate(probe, 30L, TimeUnit.MILLISECONDS, 3)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(3, 3, 3), probe.bodyPriorities.take(3))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByFixedAtFixRate(size, Task, initialDelay, period, TimeUnit) 正常重复执行。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；size=2、initialDelay=60ms、period=30ms、默认优先级。
     * 调用：ThreadUtils.executeByFixedAtFixRate(2, probe, 60L, 30L, TimeUnit.MILLISECONDS)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为 NORM；首轮不早于 initialDelay 下界（55ms）。
     * 边界：size=2 作为真实公开实参传入，但本用例不制造并发去证明线程数；不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567FixedAtFixRateInitialDelayExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        probe.beforeDispatch()
        try {
            ThreadUtils.executeByFixedAtFixRate(2, probe, 60L, 30L, TimeUnit.MILLISECONDS)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(Thread.NORM_PRIORITY, Thread.NORM_PRIORITY, Thread.NORM_PRIORITY), probe.bodyPriorities.take(3))
            assertTrue(probe.firstBodyNanoTime - probe.submittedNanoTime >= TimeUnit.MILLISECONDS.toNanos(55L))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 用途：验证 executeByFixedAtFixRate(size, Task, period, TimeUnit, priority) 正常重复执行与优先级效果。
     * 初始化：唯一任务实例，固定结果 42，同步直接交付器；size=2、period=30ms、显式优先级 3。
     * 调用：ThreadUtils.executeByFixedAtFixRate(2, probe, 30L, TimeUnit.MILLISECONDS, 3)。
     * 预期：首轮开始与 3 次成功交付在 5 秒内有界到达；前 3 次交付均为固定 42；后台至少执行 3 次；
     *      执行线程非测试主线程且优先级为显式 3。
     * 边界：size=2 作为真实公开实参传入，但本用例不制造并发去证明线程数；该重载无 initialDelay，不做时间下界断言；
     *      不验证数学固定周期精度；共享池不关闭。
     * 清理：finally cancel(false) 后等待 onCancel 交付、自有工作空闲、TASK_POOL_MAP 移除，断言无失败交付。
     */
    @Test
    fun completion567FixedAtFixRatePriorityExecutesRepeatedRounds() {
        val probe = Completion567FixedRateProbe(expectedRounds = 3, fixedResult = 42)
        try {
            ThreadUtils.executeByFixedAtFixRate(2, probe, 30L, TimeUnit.MILLISECONDS, 3)
            val firstBody = probe.bodyStarted.await(5, TimeUnit.SECONDS)
            val threeDeliveries = probe.delivered.await(5, TimeUnit.SECONDS)
            assertTrue(firstBody && threeDeliveries)
            assertEquals(listOf(42, 42, 42), probe.successRounds.take(3))
            assertTrue(probe.bodyRounds.size >= 3)
            assertTrue(probe.bodyThreads.none { it === Thread.currentThread() })
            assertEquals(listOf(3, 3, 3), probe.bodyPriorities.take(3))
        } finally {
            probe.cancel(false)
            assertTrue(probe.cancelled.await(2, TimeUnit.SECONDS))
            assertTrue(probe.awaitRoundsIdle(2_000L))
            assertTrue(probe.escaped.isEmpty())
            assertTrue(probe.isDone)
            assertTrue(probe.isCanceled)
            assertEquals(1, probe.cancellations.get())
            assertTrue(probe.failures.isEmpty())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(probe))
            assertTrue(probe.successRounds.all { it == 42 })
        }
    }

    /**
     * 固定频率真实重复执行探针。
     *
     * @description 记录每次 doInBackground 的轮次、线程与优先级，记录每次 onSuccess 的固定结果；
     * 首轮开始、3 次交付、取消交付分别用闸门报告；覆写 run() 以整轮计数（进入即计数、finally 释放），
     * 配合条件变量提供有界整轮退出等待；escaped 记录所有逸出 super.run() 的 Throwable 并原样重抛。
     * 交付器固定为同步直接执行器，保证 onSuccess/onCancel 在触发线程内执行，便于测试线程断言。
     * @param expectedRounds 需要等待的真实成功交付次数
     * @param fixedResult 每轮后台返回的固定结果
     */
    private class Completion567FixedRateProbe(
        expectedRounds: Int,
        private val fixedResult: Int,
    ) : Task<Int>() {
        /** 每轮 doInBackground 的真实轮次。 */
        val bodyRounds = CopyOnWriteArrayList<Int>()

        /** 每次 onSuccess 收到的固定结果。 */
        val successRounds = CopyOnWriteArrayList<Int>()

        /** 每轮后台执行所在线程。 */
        val bodyThreads = CopyOnWriteArrayList<Thread>()

        /** 每轮后台执行时的线程优先级。 */
        val bodyPriorities = CopyOnWriteArrayList<Int>()

        /** 取消回调的真实调用次数。 */
        val cancellations = AtomicInteger()

        /** 失败交付集合，正常情况下必须为空。 */
        val failures = CopyOnWriteArrayList<Throwable>()

        /** 首轮真实开始闸门。 */
        val bodyStarted = CountDownLatch(1)

        /** 达到期望真实交付次数的闸门。 */
        val delivered = CountDownLatch(expectedRounds)

        /** onCancel 交付完成闸门。 */
        val cancelled = CountDownLatch(1)

        /** 首轮真实开始时刻（System.nanoTime），用于 initialDelay 下界断言。 */
        @Volatile
        var firstBodyNanoTime = 0L

        /** 调用调度入口前的单调时刻，用于 initialDelay 下界断言。 */
        @Volatile
        var submittedNanoTime = 0L

        /** 覆盖整次真实 run() 的在飞轮次计数：进入 run() 即加一，super.run() 返回或抛出后的 finally 减一。 */
        private val roundsInFlight = AtomicInteger()

        /** 逸出 super.run() 的 Throwable；记录后原样重抛，不吞异常。 */
        val escaped = CopyOnWriteArrayList<Throwable>()

        private val bodyStarts = AtomicInteger()
        private val idleLock = ReentrantLock()
        private val idleCondition = idleLock.newCondition()

        init {
            setDeliver(Executor { command -> command.run() })
        }

        /** 紧邻目标公开调用记录起点，不推进时钟、不替换调度器。 */
        fun beforeDispatch() {
            submittedNanoTime = System.nanoTime()
        }

        /**
         * 覆盖整次真实 run()：先计入在飞轮次，再执行基类状态检查、后台、交付与 finally；
         * 逸出的 Throwable 记入 escaped 后原样重抛；无论正常返回还是抛出，finally 都释放整轮握手。
         */
        override fun run() {
            roundsInFlight.incrementAndGet()
            try {
                super.run()
            } catch (error: Throwable) {
                escaped.add(error)
                throw error
            } finally {
                if (roundsInFlight.decrementAndGet() == 0) {
                    idleLock.lock()
                    try {
                        idleCondition.signalAll()
                    } finally {
                        idleLock.unlock()
                    }
                }
            }
        }

        /** 记录轮次、线程与优先级后返回固定结果；整轮在飞计数由 run() 维护。 */
        override fun doInBackground(): Int {
            val round = bodyStarts.incrementAndGet()
            if (round == 1) firstBodyNanoTime = System.nanoTime()
            bodyRounds.add(round)
            bodyThreads.add(Thread.currentThread())
            bodyPriorities.add(Thread.currentThread().priority)
            bodyStarted.countDown()
            return fixedResult
        }

        /** 保存真实交付的固定结果并释放交付闸门。 */
        override fun onSuccess(result: Int) {
            successRounds.add(result)
            delivered.countDown()
        }

        /** 只累计真实取消次数并释放取消闸门。 */
        override fun onCancel() {
            cancellations.incrementAndGet()
            cancelled.countDown()
        }

        /** 保存任何真实失败交付。 */
        override fun onFail(t: Throwable) {
            failures.add(t)
        }

        /** 有界等待已进入的整轮 run() 全部退出（含交付与 finally）；返回 false 表示等待超时。 */
        fun awaitRoundsIdle(timeoutMillis: Long): Boolean {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            idleLock.lock()
            try {
                while (roundsInFlight.get() > 0) {
                    val remaining = deadline - System.nanoTime()
                    if (remaining <= 0L) return false
                    idleCondition.awaitNanos(remaining)
                }
                return true
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            } finally {
                idleLock.unlock()
            }
        }
    }
}
