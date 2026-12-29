/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:50
 * @version 2.0.0
 * @description: 薄原生 WebView 安全控制器
 *
 * 把导航白名单、SSL 决策、加载超时、渲染进程崩溃自愈与释放链收敛为可测试状态机；
 * 通过 [DuskWebViewHost] 抽象真实视图，单元测试可注入假实现断言调用顺序。
 */
package com.lzq.dusk.webview.core

import androidx.annotation.MainThread

/** 被控制器驱动的 WebView 视图抽象。 */
@MainThread
interface DuskWebViewHost {
    /** 加载指定地址。 */
    fun loadUrl(url: String)

    /** 重新加载当前页面。 */
    fun reload()

    /** 渲染进程崩溃后重建承载视图。 */
    fun recreate()

    /** 解绑全部客户端。 */
    fun detachClient()

    /** 从父容器移除视图。 */
    fun removeFromParent()

    /** 销毁视图并释放原生资源。 */
    fun destroy()

    /** 视图是否已经销毁。 */
    fun isDestroyed(): Boolean
}

/** 崩溃自愈结论。 */
enum class DuskWebViewRecovery {
    /** 已重建承载视图并重试。 */
    RECREATE,

    /** 达到恢复上限或视图已释放，放弃恢复。 */
    GIVE_UP,
}

/** 超时处置结论。 */
enum class DuskWebViewTimeoutAction {
    /** 已触发一次重载。 */
    RELOAD,

    /** 未超时、已处理过或已释放，忽略。 */
    IGNORE,
}

/**
 * WebView 安全控制器。
 *
 * @param host 真实视图抽象。
 * @param policy 安全策略。
 * @param clockMillis 时间读取方式，测试可注入假时钟。
 * @param maxRecoveries 渲染进程崩溃后的最大恢复次数。
 */
@MainThread
class DuskWebViewController(
    private val host: DuskWebViewHost,
    private val policy: DuskWebViewPolicy = DuskWebViewPolicy(),
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val maxRecoveries: Int = DEFAULT_MAX_RECOVERIES,
) {
    private var pageStartedAt: Long? = null
    private var timeoutHandled = false
    private var pageFailed = true
    private val recoveryBudget = DuskWebViewRecoveryBudget(maxRecoveries)

    /** 视图是否已释放。 */
    var isReleased: Boolean = false
        private set

    /** 已执行的崩溃恢复次数。 */
    val recoveryCount: Int
        get() = recoveryBudget.used

    /** 是否需要拦截该导航；`true` 表示拒绝加载。 */
    fun shouldInterceptNavigation(url: String): Boolean = !policy.isUrlAllowed(url)

    /** 页面开始加载，记录超时起点；非法地址直接回到空白页。 */
    fun onPageStarted(url: String) {
        if (isReleased) return
        if (!policy.isUrlAllowed(url)) {
            pageFailed = true
            host.loadUrl(BLANK_PAGE)
            return
        }
        pageFailed = false
        pageStartedAt = clockMillis()
        timeoutHandled = false
    }

    /** 页面加载完成，清除超时计时。 */
    fun onPageFinished() {
        if (isReleased) return
        pageStartedAt = null
        if (!pageFailed) recoveryBudget.reset()
    }

    /** 返回 SSL 错误的处置结论，永远为取消。 */
    fun onSslError(url: String, primaryError: Int): DuskSslDecision {
        pageFailed = true
        return policy.sslErrorDecision(url, primaryError)
    }

    /** 检查是否超时，超时后只重载一次。 */
    fun onTimeout(): DuskWebViewTimeoutAction {
        if (isReleased || timeoutHandled) return DuskWebViewTimeoutAction.IGNORE
        val startedAt = pageStartedAt ?: return DuskWebViewTimeoutAction.IGNORE
        if (clockMillis() - startedAt < policy.timeoutSeconds * 1_000L) return DuskWebViewTimeoutAction.IGNORE
        timeoutHandled = true
        pageStartedAt = clockMillis()
        host.reload()
        return DuskWebViewTimeoutAction.RELOAD
    }

    /** 渲染进程崩溃后的自愈状态机。 */
    fun onRenderProcessGone(): DuskWebViewRecovery {
        if (isReleased || host.isDestroyed()) return DuskWebViewRecovery.GIVE_UP
        if (!recoveryBudget.tryRecover()) return DuskWebViewRecovery.GIVE_UP
        host.recreate()
        return DuskWebViewRecovery.RECREATE
    }

    /** 规范释放链：解绑客户端 → 移除视图 → 销毁；重复调用无副作用。 */
    fun release() {
        if (isReleased) return
        isReleased = true
        pageStartedAt = null
        pageFailed = true
        host.detachClient()
        host.removeFromParent()
        host.destroy()
    }

    companion object {
        /** 默认最大恢复次数。 */
        const val DEFAULT_MAX_RECOVERIES: Int = 1

        /** 空白页地址，用于拦截非法导航。 */
        const val BLANK_PAGE: String = "about:blank"
    }
}
