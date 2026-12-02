package com.example.duskmvx.catalog.io

import com.lzq.dawn.util.execution.thread.Task
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.util.concurrent.Executor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 观察取消和清理，交付器只在本任务实例生效。
 */
internal class CancellationProbe : Task<String>() {
    val cancellations = AtomicInteger()
    private val released = CountDownLatch(1)

    init {
        setDeliver(Executor { it.run() })
    }

    /** 保持任务运行到取消或超时中断，避免正常完成抢先结束取消场景。 */
    override fun doInBackground(): String {
        released.await()
        return "结果"
    }

    /** 取消测试不依赖完成路径，完成交付由专门的回归测试约束。 */
    override fun onSuccess(result: String) { check(result == "结果") }

    /** 累计交付次数以验证重复取消的幂等性。 */
    override fun onCancel() {
        cancellations.incrementAndGet()
        released.countDown()
    }

    /** 将非预期失败交回测试线程。 */
    override fun onFail(t: Throwable) { throw AssertionError("不应进入失败分支", t) }

    /** 暴露受保护的结束钩子以验证子类必须遵守的清理约定。 */
    fun finishForContract() { onDone() }
}

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 独立观察业务体和成功失败交付，不覆盖框架执行方法。
 */
internal class CompletionProbe(private val shouldFail: Boolean) : Task<String>() {
    val backgroundCalls = AtomicInteger()
    val success = AtomicReference<String>()
    val failure = AtomicReference<Throwable>()

    init { setDeliver(Executor { it.run() }) }

    /** 返回固定值或抛出固定异常，分别约束正常与失败路径。 */
    override fun doInBackground(): String {
        backgroundCalls.incrementAndGet()
        if (shouldFail) throw IllegalStateException("预期异常")
        return "结果"
    }

    /** 保存成功交付的原始值。 */
    override fun onSuccess(result: String) { success.set(result) }

    /** 释放超时资源由框架取消入口负责，测试不添加额外任务。 */
    override fun onCancel() { success.compareAndSet(null, "已取消") }

    /** 保存实际失败对象供测试比较消息。 */
    override fun onFail(t: Throwable) { failure.set(t) }
}
