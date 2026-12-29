/**
 * @projectName com.lzq.dusk.webview.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/26 18:54"
 * @version 2.11.3
 * @description 管理单个网页视图的加载与释放
 *
 * 主线程独占计时状态，只有正在等待超时的任务需要持有视图。
 */
package com.lzq.dusk.webview.core

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.ValueCallback
import android.webkit.WebView
import com.lzq.dusk.core.plugin.builtin.DuskLog
import java.util.concurrent.atomic.AtomicBoolean

internal class DuskWebViewLifecycle(private val budget: DuskWebViewRecoveryBudget) {
    private val viewGeneration = budget.registerView()
    private val handler = Handler(Looper.getMainLooper())
    private val fileChooserLock = Any()
    private var currentView: WebView? = null
    private var timeout: Runnable? = null
    private var pendingFileChooser: PendingFileChooser? = null
    private var generation = 0L
    private var pageFailed = true
    private var recovered = false
    var isReleased = false
        private set

    fun start(view: WebView, policy: () -> DuskWebViewPolicy, notifyStarted: () -> Unit) {
        if (isReleased) return
        cancelTimeout()
        pageFailed = false
        val expected = generation
        // 宿主可能在回调内跳转、停止或释放，返回时只能给原加载登记计时。
        notifyStarted()
        if (expected != generation) return
        val delay = policy().timeoutSeconds * 1_000L
        if (expected != generation) return
        currentView = view
        val task = Runnable {
            if (isReleased || expected != generation) return@Runnable
            val target = currentView
            cancelTimeout()
            target?.reload()
        }
        timeout = task
        if (!handler.postDelayed(task, delay)) cancelTimeout()
    }

    fun finish() {
        cancelTimeout()
        if (!pageFailed) budget.reset()
    }

    fun tryRecover(): Boolean {
        recovered = budget.tryRecover()
        return recovered
    }

    // 保留同一实例重复报告崩溃时的耗尽提示，新实例接管后旧回调不得影响宿主。
    fun consumeRepeatCrash(): Boolean {
        if (!recovered || !budget.exhaustedFor(viewGeneration)) return false
        recovered = false
        return true
    }

    fun stop() {
        pageFailed = true
        cancelTimeout()
    }

    /**
     * 接管一次文件选择请求。
     *
     * 同一视图只保留一个挂起请求：新请求会先以 `null` 结算旧请求。宿主返回 `false` 时
     * 立即失效包装器，避免已交出的回调在系统默认回退后继续触达 WebView。
     */
    fun openFileChooser(
        callback: ValueCallback<Array<Uri>>,
        show: ((List<Uri>) -> Unit) -> Boolean,
    ): Boolean {
        if (isReleased) return true
        val previous = synchronized(fileChooserLock) {
            pendingFileChooser.also { pendingFileChooser = null }
        }
        previous?.let(::cancelChooser)
        if (isReleased) return true

        val request = PendingFileChooser(callback)
        synchronized(fileChooserLock) {
            if (isReleased) {
                request.settle()
                return true
            }
            pendingFileChooser = request
        }
        val accepted = try {
            show { uris -> completeChooser(request, uris) }
        } catch (error: Throwable) {
            completeChooser(request, emptyList())
            throw error
        }
        if (!accepted) discardChooser(request)
        return accepted
    }

    /** 取消当前挂起的文件选择；官方契约要求回传 `null` 而非空数组。 */
    fun cancelFileChooser() {
        val pending = synchronized(fileChooserLock) {
            pendingFileChooser.also { pendingFileChooser = null }
        }
        pending?.let(::cancelChooser)
    }

    fun close() {
        recovered = false
        if (isReleased) return
        isReleased = true
        stop()
        cancelFileChooser()
    }

    private fun completeChooser(request: PendingFileChooser, uris: List<Uri>) {
        if (!request.settle()) return
        clearChooser(request)
        request.deliver(uris)
    }

    private fun discardChooser(request: PendingFileChooser) {
        if (!request.settle()) return
        clearChooser(request)
    }

    private fun cancelChooser(request: PendingFileChooser) {
        if (!request.settle()) return
        request.deliver(emptyList())
    }

    private fun clearChooser(request: PendingFileChooser) {
        synchronized(fileChooserLock) {
            if (pendingFileChooser === request) pendingFileChooser = null
        }
    }

    private fun cancelTimeout() {
        generation++
        timeout?.let(handler::removeCallbacks)
        timeout = null
        currentView = null
    }

    private class PendingFileChooser(private val callback: ValueCallback<Array<Uri>>) {
        private val settled = AtomicBoolean(false)

        fun settle(): Boolean = settled.compareAndSet(false, true)

        fun deliver(uris: List<Uri>) {
            val payload = uris.takeIf { it.isNotEmpty() }?.toTypedArray()
            try {
                callback.onReceiveValue(payload)
            } catch (error: Throwable) {
                DuskLog.w(TAG, "文件选择回调投递失败", error)
            }
        }
    }

    private companion object {
        const val TAG: String = "DuskWebView"
    }
}
