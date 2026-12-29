/**
 * @projectName com.lzq.dusk.webview.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 17:16"
 * @version 2.11.5
 * @description WebView 渲染进程崩溃恢复预算
 *
 * 在单次成功加载之前累计恢复次数，达到上限后拒绝继续重建。
 */
package com.lzq.dusk.webview.core

import androidx.annotation.MainThread

/**
 * 渲染进程崩溃恢复预算。
 *
 * 在单次成功加载之前累计恢复次数；达到 `maxRecoveries` 后拒绝继续重建，
 * 与 [DuskWebViewController] 的恢复上限语义保持一致。
 * 由 [DuskWebViews] 在生命周期回调中独占访问，不提供跨线程同步。
 */
@MainThread
internal class DuskWebViewRecoveryBudget(
    private val maxRecoveries: Int = DuskWebViewController.DEFAULT_MAX_RECOVERIES,
) {
    private var recoveries = 0
    private var viewGeneration = 0L

    init {
        require(maxRecoveries >= 0) { "最大恢复次数不得为负数" }
    }

    /** 已消耗的恢复次数。 */
    val used: Int
        get() = recoveries

    fun registerView(): Long = ++viewGeneration

    fun exhaustedFor(generation: Long): Boolean = generation == viewGeneration && recoveries >= maxRecoveries

    /** 尝试占用一次恢复预算；预算用尽返回 `false`。 */
    fun tryRecover(): Boolean {
        if (recoveries >= maxRecoveries) return false
        recoveries += 1
        return true
    }

    /** 页面成功加载后清零，只有连续崩溃才会触发上限。 */
    fun reset() {
        recoveries = 0
    }
}
