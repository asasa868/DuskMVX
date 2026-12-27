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

import android.os.Handler
import android.os.Looper
import android.webkit.WebView

internal class DuskWebViewLifecycle(private val budget: DuskWebViewRecoveryBudget) {
    private val viewGeneration = budget.registerView()
    private val handler = Handler(Looper.getMainLooper())
    private var currentView: WebView? = null
    private var timeout: Runnable? = null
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

    fun close() {
        recovered = false
        if (isReleased) return
        isReleased = true
        stop()
    }

    private fun cancelTimeout() {
        generation++
        timeout?.let(handler::removeCallbacks)
        timeout = null
        currentView = null
    }
}
