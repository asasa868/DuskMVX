package com.example.duskmvx.catalog.completion567execution

import com.lzq.dawn.util.execution.thread.SimpleTask
import com.lzq.dawn.util.execution.thread.Task
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T22:36:00+08:00
 * @version 1.0.0
 * @description 线程执行域补例夹具：只暴露公开可继承点与真实观察字段，不覆盖框架 final 成员，
 * 不直调 protected 成员；全部任务使用同步直接交付器，使断言在调用线程内完成，避免主 Looper 调度差异。
 *
 * 生命周期约定：夹具自身不创建线程池；任务实例由测试类的 @After 统一取消，
 * 超时场景的 runner 线程由测试方法 finally 释放，夹具不持有任何需要单独关闭的资源。
 */

/** 固定空操作，仅作为真实提交给线程池或线程工厂的 Runnable 载荷。 */
internal object Completion567Noop : Runnable {
    override fun run() = Unit
}

/**
 * 可观察的 Task 夹具。
 *
 * @description 记录后台调用次数、成功值、失败对象与取消次数；可选开始/释放闸门用于真实并发场景。
 * 交付器固定为同步直接执行器，保证 onSuccess/onFail/onCancel 在触发线程内直接执行。
 * @param fixedResult 后台成功时返回的固定值
 * @param fixedFailure 非空时后台抛出该对象，用于失败分支
 * @param started 后台开始时计数的闸门，可为空
 * @param release 后台等待的释放闸门，可为空；中断时由 await 抛出 InterruptedException
 */
internal class Completion567HookTask(
    private val fixedResult: Int = 42,
    private val fixedFailure: Throwable? = null,
    private val started: CountDownLatch? = null,
    private val release: CountDownLatch? = null,
) : Task<Int>() {
    /** 每次成功交付的原始值，按交付顺序保存。 */
    val successValues = CopyOnWriteArrayList<Int>()

    /** 每次失败交付的原始异常对象，按交付顺序保存。 */
    val failureValues = CopyOnWriteArrayList<Throwable>()

    /** 取消回调的真实调用次数。 */
    val cancellations = AtomicInteger()

    /** doInBackground 的真实进入次数。 */
    val backgroundCalls = AtomicInteger()

    init {
        setDeliver(Executor { command -> command.run() })
    }

    /** 计数后按固定值/固定异常返回；释放闸门最多等待 5 秒，未在时限内释放按真实失败抛出。 */
    override fun doInBackground(): Int {
        backgroundCalls.incrementAndGet()
        started?.countDown()
        release?.let { latch ->
            check(latch.await(5, TimeUnit.SECONDS)) { "后台等待释放闸门超过 5 秒" }
        }
        fixedFailure?.let { throw it }
        return fixedResult
    }

    /** 保存真实成功值。 */
    override fun onSuccess(result: Int) {
        successValues.add(result)
    }

    /** 只累计真实取消次数。 */
    override fun onCancel() {
        cancellations.incrementAndGet()
    }

    /** 保存真实失败对象。 */
    override fun onFail(t: Throwable) {
        failureValues.add(t)
    }
}

/**
 * 超时监听器夹具。
 *
 * @description 记录 onTimeout 的真实调用次数，并用闸门向测试线程报告首次触发；
 * 同一实例同时用于直接调用与真实超时调度两条路径，计数独立。
 */
internal class Completion567TimeoutListener : Task.OnTimeoutListener {
    /** onTimeout 的真实调用次数。 */
    val invocations = AtomicInteger()

    /** 首次 onTimeout 触发时计数，供有界等待。 */
    val fired = CountDownLatch(1)

    /** 累计调用次数并释放首次触发闸门。 */
    override fun onTimeout() {
        invocations.incrementAndGet()
        fired.countDown()
    }
}

/**
 * SimpleTask 默认 onCancel 的观察夹具。
 *
 * @description 覆写后显式调用 super，保留框架默认诊断日志，同时暴露可断言的调用次数；
 * 不修改 SimpleTask 的任何 final 行为，只增加本夹具自己的计数。
 */
internal class Completion567SimpleTaskRecorder : SimpleTask<String>() {
    /** 覆写入口被真实调用的次数，包含对 super 的委托。 */
    val cancelHooks = AtomicInteger()

    /** 固定后台结果，本夹具不通过 run() 执行。 */
    override fun doInBackground(): String = "固定结果"

    /** 本夹具只验证取消钩子，成功路径不做处理。 */
    override fun onSuccess(result: String) = Unit

    /** 先执行框架默认诊断，再累计本夹具的调用次数。 */
    override fun onCancel() {
        super.onCancel()
        cancelHooks.incrementAndGet()
    }
}
