/** 窗口设备用例通过限时消息访问主线程，收尾不依赖主线程进入空闲。 */
package com.lzq.dusk.compose.adaptive

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** 取证不再请求主线程，避免异常处理也被空闲等待卡住。 */
internal fun adaptiveThreadEvidence(reason: String): File {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val root = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        ?.let(::File) ?: instrumentation.targetContext.getExternalFilesDir(null)!!
    return File(root.apply { mkdirs() }, "adaptive-threads-${SystemClock.elapsedRealtimeNanos()}.txt").apply {
        bufferedWriter().use { output ->
            output.appendLine(reason)
            Thread.getAllStackTraces().entries.sortedBy { it.key.name }.forEach { (thread, stack) ->
                output.appendLine("线程：${thread.name}；状态：${thread.state}")
                stack.forEach { output.appendLine("    at $it") }
            }
        }
    }
}

/** 普通消息具有时限，超时撤销尚未执行的操作，原始异常返回测试线程。 */
internal fun <T> adaptiveMainThread(timeoutMs: Long = 10_000, action: () -> T): T {
    require(timeoutMs > 0)
    if (Looper.myLooper() == Looper.getMainLooper()) return action()
    val handler = Handler(Looper.getMainLooper())
    val task = FutureTask(action)
    check(handler.post(task)) { "无法投递主线程操作" }
    try {
        return task.get(timeoutMs, TimeUnit.MILLISECONDS)
    } catch (error: ExecutionException) {
        throw error.cause ?: error
    } catch (error: TimeoutException) {
        task.cancel(false)
        handler.removeCallbacks(task)
        throw AssertionError("主线程操作超过 $timeoutMs 毫秒；证据：${adaptiveThreadEvidence("主线程超时")}", error)
    } catch (error: InterruptedException) {
        task.cancel(false)
        handler.removeCallbacks(task)
        Thread.currentThread().interrupt()
        throw error
    }
}

/** 先释放有限动画，再直接移除任务并确认销毁；绕开旧系统空页面收尾时序。 */
internal fun finishAdaptiveActivity(compose: ComposeTestRule, activity: Activity, timeoutMs: Long = 10_000) {
    require(timeoutMs > 0)
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    fun remaining(): Long = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1)
    if (adaptiveMainThread(remaining()) { activity.isDestroyed }) return
    var failure: Throwable? = null
    fun attempt(action: () -> Unit) {
        try { action() } catch (error: Throwable) {
            if (failure == null) failure = error else failure!!.addSuppressed(error)
        }
    }
    attempt { adaptiveMainThread(remaining()) { compose.mainClock.advanceTimeBy(1_000) } }
    // 旧系统在可见页面直接结束任务时可能停在暂停态，先退到后台并确认停止事件。
    attempt {
        adaptiveMainThread(remaining()) { activity.moveTaskToBack(true) }
        while (!adaptiveMainThread(remaining()) {
            activity.isDestroyed || ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity) == Stage.STOPPED
        }) {
            if (SystemClock.elapsedRealtime() >= deadline) {
                throw AssertionError("页面未在 $timeoutMs 毫秒内停止；证据：${adaptiveThreadEvidence("停止超时")}")
            }
            SystemClock.sleep(10)
        }
    }
    attempt { adaptiveMainThread(remaining()) { activity.finishAndRemoveTask() } }
    attempt {
        while (!adaptiveMainThread(remaining()) { activity.isDestroyed }) {
            if (SystemClock.elapsedRealtime() >= deadline) {
                throw AssertionError("页面未在 $timeoutMs 毫秒内销毁；证据：${adaptiveThreadEvidence("收尾超时")}")
            }
            SystemClock.sleep(10)
        }
    }
    failure?.let { throw it }
}

/** 最外层时限覆盖框架建页与收尾，卡住时留下线程证据并结束仪器化测试。 */
internal class AdaptiveDeviceGuard(private val timeoutMs: Long = 180_000) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val finished = CountDownLatch(1)
            val decided = AtomicBoolean()
            val guard = Thread({
                if (!finished.await(timeoutMs, TimeUnit.MILLISECONDS) && decided.compareAndSet(false, true)) {
                    val message = "用例超时：$description；证据：${adaptiveThreadEvidence(description.toString())}"
                    Thread({
                        SystemClock.sleep(10_000)
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }, "adaptive-guard-exit").apply { isDaemon = true; start() }
                    InstrumentationRegistry.getInstrumentation().finish(Activity.RESULT_CANCELED, Bundle().apply {
                        putString("shortMsg", message)
                        putString("stream", message)
                    })
                }
            }, "adaptive-device-guard").apply { isDaemon = true; start() }
            try {
                base.evaluate()
            } finally {
                decided.compareAndSet(false, true)
                finished.countDown()
                guard.join(1_000)
                check(!guard.isAlive) { "测试守护线程未退出" }
            }
        }
    }
}
