/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: H5 目的地承载与 JS 互跳
 *
 * 页面加载完全委托 [com.lzq.dusk.webview.core.DuskSafeWebViewInternal] 的安全策略；
 * 本包只做主机白名单交集判定、域外跳转策略与两条 JS 协议的分发，不自行创建 WebView。
 */
package com.lzq.dusk.navigation.h5

import android.content.Intent
import android.webkit.WebView
import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.lzq.dusk.R
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.webview.core.DuskSafeWebViewInternal
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import com.lzq.dusk.webview.core.DuskWebViews

/** H5 页面被拒绝或转交外部后的占位原因。 */
private data class DuskH5Blocked(val url: String, val decision: DuskH5Decision)

/**
 * H5 一等目的地。
 *
 * 初始地址与页面内跳转都按白名单判定：域外地址按配置打开系统浏览器或直接拒绝，
 * 并始终通过事件回调告知宿主；JSBridge 只对白名单来源开放两条协议。
 *
 * @param route H5 路由。
 * @param controller 当前导航控制器，用于 JS 发起的导航与结果回传。
 * @param modifier 容器修饰符。
 */
@UiThread
@Composable
fun DuskH5Destination(
    route: DuskH5Route,
    controller: DuskNavController,
    modifier: Modifier = Modifier,
) {
    val options = DuskNavigationRuntime.options()
    val routeConfigState by DuskNavigationRuntime.routeConfigState().collectAsState()
    val policy = remember(options, routeConfigState) {
        val resolver = DuskNavigationRuntime.resolver()
        val hosts = options.h5Whitelist + DuskNavigationRuntime.routeConfig().routes
            .filter { resolver.isEnabled(it.id) }
            .flatMap { it.h5Hosts }
        DuskH5AccessPolicy(hosts, DuskWebViewRuntime.policy(), options.h5ExternalPolicy)
    }
    val context = LocalContext.current
    val events = options.onEvent
    // 首帧就确定初始地址能否加载，拒绝时绝不把地址交给 WebView。
    val initialDecision = remember(route.url, policy) { policy.decide(route.url) }
    // 拦截状态跨策略变化保持稳定，只随路由地址重建：旧回调写入与新组合读取的是同一个状态。
    // 白名单在运行期更新时由下方副作用据此重算，「拒绝→允许」撤掉占位页，「允许→拒绝」卸载 WebView。
    var blocked by remember(route.url) {
        mutableStateOf(if (initialDecision == DuskH5Decision.ALLOW) null else DuskH5Blocked(route.url, initialDecision))
    }
    // 已派发过拒绝或外部跳转的地址：配置刷新后同一地址仍在拦截中时，不得重复上报或重复拉起浏览器。
    var dispatchedUrl by remember(route.url) { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    // 最近一次主文档地址只取 WebViewClient 回调：策略变化时旧实例已被释放，getUrl() 读到的是空白页或上一页。
    var loadedUrl by remember(route.url) { mutableStateOf<String?>(null) }
    // 渲染进程反复崩溃后 WebView 已被销毁且不再重建，这里记住失败类型以便用占位页收口。
    var pageFailure by remember(route.url) { mutableStateOf<DuskH5PageFailure?>(null) }

    fun openExternal(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        events?.invoke(DuskNavEvent.H5ExternalOpened(url, opened))
        return opened
    }

    fun dispatchBlocked(url: String, decision: DuskH5Decision) {
        if (decision == DuskH5Decision.OPEN_EXTERNAL) {
            openExternal(url)
        } else {
            events?.invoke(DuskNavEvent.H5UrlRejected(url))
        }
    }

    /** 记录拦截；同一地址只在首次拦截时派发一次事件或外部跳转。 */
    fun block(url: String, decision: DuskH5Decision) {
        blocked = DuskH5Blocked(url, decision)
        if (dispatchedUrl == url) return
        dispatchedUrl = url
        dispatchBlocked(url, decision)
    }

    // 策略变化后复核当前地址，依次取拦截中的地址、已加载的页面地址、路由地址：仍被拒绝则保持拦截
    // 且不重复派发，重新放行则撤掉占位页。页面内跳转不会改变 route.url，只能由这里主动收口。
    LaunchedEffect(policy, route.url) {
        val current = blocked?.url ?: loadedUrl ?: route.url
        if (current.startsWith("about:")) return@LaunchedEffect
        val decision = policy.decide(current)
        if (decision == DuskH5Decision.ALLOW) {
            if (blocked != null) {
                blocked = null
                dispatchedUrl = null
            }
        } else {
            block(current, decision)
        }
    }

    val failure = pageFailure
    if (failure != null) {
        val message = when (failure) {
            DuskH5PageFailure.RecoveryExhausted ->
                stringResource(R.string.dusk_error_webview_recovery_exhausted)
            is DuskH5PageFailure.Message -> failure.message
        }
        DuskH5Placeholder(modifier, message)
        return
    }
    if (blocked != null) {
        DuskH5Placeholder(
            modifier,
            stringResource(R.string.dusk_error_h5_page_not_allowed_h5_allowlist),
        )
        return
    }

    // 事件回调按最新组合读取，桥只由放行来源与控制器决定：来源集合真正变化才重建桥与 WebView
    // （旧通道无法撤销，只能换实例），配置刷新或重新安装但白名单内容不变时页面不应被打断。
    val latestOnEvent by rememberUpdatedState(events)
    val bridge = remember(policy.allowedOrigins, controller) {
        createDuskH5Bridge(controller, policy) { event -> latestOnEvent?.invoke(event) }
    }
    DuskSafeWebViewInternal(
        url = route.url,
        modifier = modifier,
        policy = DuskWebViewRuntime.policy(),
        jsBridge = bridge,
        onWebViewCreated = { webView = it },
        onPageStarted = { startedUrl ->
            loadedUrl = startedUrl
            // 判定必须使用 WebViewClient 回调给出的目标地址；webView.url 在部分实现下仍是上一页。
            if (startedUrl != null && !startedUrl.startsWith("about:")) {
                val decision = policy.decide(startedUrl)
                if (decision != DuskH5Decision.ALLOW) {
                    block(startedUrl, decision)
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                }
            }
        },
        // 恢复次数用尽后原实例已被销毁且不会再重建，继续承载只会留下一块空白。
        onPageError = { message ->
            if (classifyDuskH5PageFailure(message) == DuskH5PageFailure.RecoveryExhausted) {
                pageFailure = DuskH5PageFailure.RecoveryExhausted
            }
        },
    )
}

/** 恢复耗尽对应的稳定资源键，供导航层识别失败类型。 */
internal const val DUSK_H5_RECOVERY_EXHAUSTED_KEY: String = "dusk_error_webview_recovery_exhausted"

/** 导航层内部页面失败类型；展示文案在渲染时按当前语言解析。 */
internal sealed interface DuskH5PageFailure {
    /** 渲染进程反复崩溃且恢复预算耗尽。 */
    data object RecoveryExhausted : DuskH5PageFailure

    /** 其他页面错误，保留原始展示文案。 */
    data class Message(val message: String) : DuskH5PageFailure
}

/**
 * 把 WebView 页面错误归类为稳定失败类型。
 *
 * WebView 当前只通过字符串回调传递失败信息；这里识别稳定资源键、当前语言资源结果与旧版常量，
 * 控制流只依赖分类结果，避免在不同语言下比较本地化文案。
 */
@AnyThread
internal fun classifyDuskH5PageFailure(message: String): DuskH5PageFailure =
    if (
        message == DUSK_H5_RECOVERY_EXHAUSTED_KEY ||
        message == DuskErrorText.resolveKey(DUSK_H5_RECOVERY_EXHAUSTED_KEY) ||
        message == DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE
    ) {
        DuskH5PageFailure.RecoveryExhausted
    } else {
        DuskH5PageFailure.Message(message)
    }

/** 页面无法继续承载时展示的占位内容。 */
@UiThread
@Composable
private fun DuskH5Placeholder(modifier: Modifier, message: String) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
