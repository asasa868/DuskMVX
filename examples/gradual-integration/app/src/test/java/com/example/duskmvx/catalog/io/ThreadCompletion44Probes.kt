package com.example.duskmvx.catalog.io

import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicInteger

/** 保存真实计算交付的完整值，预期值由测试方法独立列出。 */
internal data class ThreadCompletion44Value(val label: String, val round: Int, val total: Int)

/** 记录业务体开始的双时钟、线程和实际注册的目标池。 */
internal data class ThreadCompletion44Work(
    val round: Int,
    val nanoTime: Long,
    val wallTimeMillis: Long,
    val thread: Thread,
    val priority: Int,
    val daemon: Boolean,
    val pool: ExecutorService?,
)

/** 记录实际成功回调所在的线程，不在工作线程内放置可能被框架捕获的断言。 */
internal data class ThreadCompletion44Delivery(val value: ThreadCompletion44Value, val thread: Thread)

/**
 * 沿用现有完成探针的任务级直接交付约定，增加有界等待、时间和资源观察。
 * 保留框架的执行方法，第三个周期结果成功交付后才停止后续调度。
 */
internal class ThreadCompletion44Probe(
    val label: String,
    val expectedPool: ExecutorService,
    val expectedPriority: Int,
    val initialDelayMillis: Long,
    val periodMillis: Long,
) : Task<ThreadCompletion44Value>() {
    val expectedRounds = if (periodMillis == 0L) 1 else 3
    val bodyCalls = AtomicInteger()
    val activeBodies = AtomicInteger()
    val maximumConcurrentBodies = AtomicInteger()
    val cancellations = AtomicInteger()
    val failures = CopyOnWriteArrayList<Throwable>()
    val work = CopyOnWriteArrayList<ThreadCompletion44Work>()
    val deliveries = CopyOnWriteArrayList<ThreadCompletion44Delivery>()
    val terminalDelivery = CountDownLatch(1)
    val unexpectedBackground = CountDownLatch(1)
    var submittedNanoTime: Long = 0L
        private set
    var submittedWallTimeMillis: Long = 0L
        private set

    init {
        setDeliver(Executor { command ->
            try {
                command.run()
            } finally {
                if (isDone) terminalDelivery.countDown()
            }
        })
    }

    /** 紧邻目标公开调用记录起点，不推进模拟时钟或替换调度器。 */
    fun beforeDispatch() {
        check(submittedNanoTime == 0L) { "同一探针只能提交一次" }
        submittedWallTimeMillis = System.currentTimeMillis()
        submittedNanoTime = System.nanoTime()
    }

    /** 真实业务体计算固定输入之和，并观察每轮进入时的原始事实。 */
    override fun doInBackground(): ThreadCompletion44Value {
        val round = bodyCalls.incrementAndGet()
        if (round > expectedRounds) unexpectedBackground.countDown()
        val active = activeBodies.incrementAndGet()
        maximumConcurrentBodies.updateAndGet { maxOf(it, active) }
        try {
            val current = Thread.currentThread()
            work.add(ThreadCompletion44Work(round, System.nanoTime(), System.currentTimeMillis(),
                current, current.priority, current.isDaemon, ThreadUtils.TASK_POOL_MAP[this]))
            val total = (1..6).sumOf { it * 2 }
            return ThreadCompletion44Value(label, round, total)
        } finally {
            activeBodies.decrementAndGet()
        }
    }

    /** 只保存真实结果，完整观察三轮后才执行周期任务的显式停止。 */
    override fun onSuccess(result: ThreadCompletion44Value) {
        deliveries.add(ThreadCompletion44Delivery(result, Thread.currentThread()))
        if (periodMillis > 0L && deliveries.size == expectedRounds) cancel(false)
    }

    /** 保存原异常，由等待方在测试线程重新抛出，不能用取消或超时掩盖失败。 */
    override fun onFail(t: Throwable) {
        failures.add(t)
    }

    /** 只观察真实取消次数，清理任务登记仍由框架终态钩子负责。 */
    override fun onCancel() {
        cancellations.incrementAndGet()
    }
}
