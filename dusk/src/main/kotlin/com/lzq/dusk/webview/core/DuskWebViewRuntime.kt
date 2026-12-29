/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:20
 * @version 2.0.0
 * @description: 内置 WebView 插件的运行时登记表
 *
 * `WebView` 插件安装时只冻结白名单、超时与安全默认策略，绝不加载 Chromium 内核；
 * [kernelInitializations] 统计真实创建 WebView 的次数，用于断言冷启动零内核触碰。
 */
package com.lzq.dusk.webview.core

import android.os.Build
import android.webkit.WebView
import androidx.annotation.AnyThread
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** WebView 能力运行时登记表。 */
@AnyThread
object DuskWebViewRuntime {
    private val lock = Any()
    private var installedPolicy: DuskWebViewPolicy? = null
    private val kernelCreations = AtomicInteger(0)
    private val suffixApplied = AtomicBoolean(false)

    /** 是否已由插件完成策略冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { installedPolicy != null }

    /** 已创建的真实 WebView 数量，冷启动必须为零。 */
    val kernelInitializations: Int
        get() = kernelCreations.get()

    /** 冻结插件策略，不触碰 Chromium 内核。 */
    internal fun install(policy: DuskWebViewPolicy) {
        synchronized(lock) { installedPolicy = policy }
    }

    /** 返回当前生效策略，未安装时返回安全默认策略。 */
    fun policy(): DuskWebViewPolicy = synchronized(lock) { installedPolicy ?: DEFAULT_POLICY }

    /** 记录一次真实 WebView 创建。 */
    internal fun recordKernelInitialization() {
        kernelCreations.incrementAndGet()
    }

    /**
     * 在创建任何 WebView 之前设置多进程数据目录后缀。
     *
     * 同一进程只设置一次；API 28 以下系统没有该能力，直接忽略。
     */
    fun ensureDataDirectorySuffix() {
        val suffix = policy().dataDirectorySuffix ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (!suffixApplied.compareAndSet(false, true)) return
        WebView.setDataDirectorySuffix(suffix)
    }

    /** 清空登记表与计数，供插件回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) { installedPolicy = null }
        kernelCreations.set(0)
        suffixApplied.set(false)
    }

    private val DEFAULT_POLICY = DuskWebViewPolicy()
}
