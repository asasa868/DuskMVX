@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 20:55
 * @version 2.5.0
 * @description: 用 dusk-ui 重写的阅读详情页
 *
 * 加载策略、离线回退与收藏同步沿用 2.4.0 的 ReaderScreen；顶栏返回仍由宿主页面提供（测试标签 back），
 * 其余操作、菜单、字号弹窗与加载/错误反馈全部换成 dusk-ui 组件。原页面保留以便对照与回退。
 * 传入 [ReaderSessionRecorder] 的阅读入口会记录当前文章与阅读位置，进程被杀后重新启动时回到原处。
 */
package com.example.duskmvx.wanandroid

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import com.lzq.dusk.ui.token.DuskDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.core.state.OfflineState
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskProgressBar
import com.lzq.dusk.ui.component.display.DuskDivider
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.webview.core.DuskSafeWebView
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import com.lzq.dusk.webview.core.DuskWebViewSettings
import com.lzq.dusk.webview.core.DuskWebViews
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** 同一阅读器用于全屏路由和宽屏详情栏，离开时框架自动停止加载并销毁网页。 */
@Composable
internal fun ReaderScreenV2(
    model: WanViewModel,
    destination: ReaderDestination,
    back: () -> Unit,
    navigator: WanNavigator,
    session: ReaderSessionRecorder? = null,
) {
    var article by rememberSaveable(destination.article.link) { mutableStateOf(WanJson.encodeToString(Article.serializer(), destination.article)) }
    val current = remember(article) { runCatching { WanJson.decodeFromString(Article.serializer(), article) }.getOrDefault(destination.article) }
    val title = remember(current.title) { plainText(current.title) }
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val flags by model.featureValues.collectAsStateWithLifecycle()
    val online by Dusk.isConnected.collectAsStateWithLifecycle()
    val offlineEnabled = model.offlineReadingEnabled(flags)
    val fallbackState = remember { MutableStateFlow(OfflineState<CachedArticle>(null, null, null, false, null)) }
    val resource = remember(current.link, offlineEnabled) { if (offlineEnabled) model.articleResource(current) else null }
    val cachedState by (resource?.state ?: fallbackState).collectAsStateWithLifecycle()
    val (selected, pending) = readerFavoriteState(model, current)
    // 开关关闭时回到纯网络模式：不读缓存、不写缓存，也不展示离线标注。
    LaunchedEffect(current.link, offlineEnabled) { if (offlineEnabled) model.loadArticle(current) }
    val cached = cachedState.data
    // 设备离线或本次刷新失败且存在缓存时才回退到缓存正文，在线路径保持原有 URL 加载。
    val offlineFallback = readerOfflineFallback(offlineEnabled, online, cached, cachedState)
    // 阅读位置：跟随正文网页的滚动保存进度，进程重建后据此回到原位置。
    val position = rememberReaderPosition(session, current)
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val activity = LocalActivity.current as? MainActivity
    DisposableEffect(activity, position) {
        val handler = position?.let { it::handlePageKey }
        if (handler != null) activity?.readerPageKeyHandler = handler
        onDispose {
            if (activity?.readerPageKeyHandler === handler) activity?.readerPageKeyHandler = null
        }
    }
    val goBack: () -> Unit = { web?.takeIf { it.canGoBack() }?.goBack() ?: back() }
    BackHandler { goBack() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        WanNavigationBar(title, navigation = { DuskIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回",goBack,Modifier.testTag(WanTestTags.BACK)) }, actions = {
            WanFavoriteToggle(selected,{ model.favorite(current) },"收藏文章",Modifier.testTag(WanTestTags.FAVORITE + current.id))
            // 把正文导出到 FileProvider 暴露的 cache/share，再交给系统分享面板；接收方读取的是文件而不是剪贴板文本。
            DuskIconButton(Icons.Rounded.Share, "分享", {
                runCatching {
                    val directory = Dusk.share().cacheDirectory(context).apply { mkdirs() }
                    val file = File(directory, "article-${current.id}.txt")
                    file.writeText(cached?.html?.takeIf { it.isNotBlank() } ?: (title + "\n" + current.link))
                    context.startActivity(Dusk.share().intent(context, listOf(file), "text/plain", "分享文章"))
                }.onFailure { model.notice("暂时无法分享") }
            }, Modifier.testTag("reader-share"))
            DuskIconButton(DuskIcons.MoreVert, "更多阅读选项", { menu = true })
        })
        if (pending != null) ReaderFavoriteSyncBanner(pending) { model.retryFavorite(current) }
        if (offlineFallback && cached != null) {
            CachedArticleBodyV2(cached, settings.textZoom, Modifier.weight(1f), noImages = settings.noImages, position = position)
        } else {
            WebArticleV2(current.link, settings.textZoom, Modifier.weight(1f), noImages = settings.noImages, onWeb = { web = it }, position = position)
        }
        if (destination.siblings.isNotEmpty()) {
            val index = destination.siblings.indexOfFirst { it.id == current.id && it.link == current.link }
            Row(Modifier.fillMaxWidth().padding(horizontal = DuskDensity.page,vertical=8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                DuskButton("上一篇", { val next = destination.siblings[index - 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, variant = DuskButtonVariant.TEXT, enabled = index > 0, modifier = Modifier.testTag("reader-previous"))
                DuskButton("下一篇", { val next = destination.siblings[index + 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, variant = DuskButtonVariant.TEXT, enabled = index >= 0 && index < destination.siblings.lastIndex, modifier = Modifier.testTag("reader-next"))
            }
        }
    }
    if (menu) DuskBottomSheet(onDismissRequest = { menu = false }, title = "阅读选项") {
        if (position != null) {
            // 标准按钮可由读屏服务激活，翻页经过与正文滚动相同的进度记录器。
            DuskListItem("向上翻一屏", onClick = { menu = false; position.page(down = false) })
            DuskListItem("向下翻一屏", onClick = { menu = false; position.page(down = true) })
        }
        DuskListItem("复制链接", onClick = { menu = false; copyText(context, current.link); model.notice("链接已复制") })
        DuskListItem("浏览器打开", onClick = { menu = false; openBrowser(context, current.link, model) })
        DuskListItem("阅读字号", onClick = { menu = false; zoom = true }, modifier = Modifier.testTag(WanTestTags.READER_ZOOM))
        DuskListItem("查看作者文章", onClick = { menu = false; navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, query = current.author.ifBlank { current.shareUser }), current.author.ifBlank { current.shareUser })) })
    }
    if (zoom) DuskBottomSheet(onDismissRequest = { model.storage.persistSettings(); zoom = false }, title = "阅读字号") {
        Text(settings.textZoom.toString() + "%")
        DuskSlider(
            value = settings.textZoom.toFloat(),
            onValueChange = { value -> model.storage.previewTextZoom(value.toInt()) },
            onValueChangeFinished = { model.storage.persistSettings() },
            valueRange = 100f..145f,
            steps = 8,
            contentDescription = "阅读字号",
            modifier = Modifier.testTag("reader-zoom-slider"),
        )
        DuskButton("完成", { model.storage.persistSettings(); zoom = false })
    }
}

/**
 * 原文承载：直接使用 2.0 安全 WebView，脚本、存储与图片策略由框架统一冻结，
 * SSL 错误一律取消，渲染进程退出时由框架重建；示例只负责加载状态与重试入口。
 */
@Composable
internal fun WebArticleV2(
    url: String,
    zoom: Int,
    modifier: Modifier = Modifier,
    noImages: Boolean = false,
    onWeb: (WebView?) -> Unit = {},
    position: ReadingPosition? = null,
) {
    var generation by remember(url) { mutableIntStateOf(0) }
    var error by remember(url, generation) { mutableStateOf(if (safeWebUrl(url)) "" else "无效的原文地址") }
    var loading by remember(url, generation) { mutableStateOf(safeWebUrl(url)) }
    // 弱网下 20 秒没有主文档完成就给出可重试提示，重新加载会取消这段计时。
    LaunchedEffect(url, generation) {
        if (!loading) return@LaunchedEffect
        kotlinx.coroutines.delay(20_000)
        if (loading) {
            loading = false
            error = "原文加载超时（20 秒），请重试"
        }
    }
    // 框架的重载兜底放长，用户可见的 20 秒超时由下方效果统一提示。
    val policy = remember { DuskWebViewPolicy(timeoutSeconds = 60) }
    Column(modifier.fillMaxWidth().testTag(WanTestTags.READER)) {
        if (loading) DuskProgressBar()
        Text(if (error.isNotBlank()) error else if (loading) "正在加载原文…" else "原文加载完成", Modifier.padding(horizontal = DuskDensity.page, vertical = 12.dp).testTag(WanTestTags.READER_STATUS), style = MaterialTheme.typography.labelSmall, color = if (error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if (error.isNotBlank()) {
            DuskErrorState("稍等一下，再试一次", description = error, modifier = Modifier.weight(1f))
            DuskButton("重试原文", { generation++ }, modifier = Modifier.testTag(WanTestTags.READER_RETRY))
        } else key(url, generation) {
            var currentView by remember { mutableStateOf<WebView?>(null) }
            val currentOnWeb by rememberUpdatedState(onWeb)
            // 读者是否正按着正文网页：网页据此区分读者的滚动与它自己的位移。
            val touching = remember { mutableStateOf(false) }
            SideEffect { currentOnWeb(currentView) }
            DisposableEffect(Unit) { onDispose { currentOnWeb(null) } }
            DuskSafeWebView(
                url = url,
                modifier = Modifier.fillMaxWidth().weight(1f).trackReaderTouch(touching),
                policy = policy,
                settings = DuskWebViewSettings(textZoom = zoom, loadsImagesAutomatically = !noImages, blockNetworkImage = noImages),
                onWebViewCreated = { created ->
                    currentView = created
                    position?.attach(WebViewReadingViewport(created, touching::value))
                },
                // 仅在无错误态时标记加载，避免错误回调后的页面开始事件清空错误态；错误态仅随地址或重算代数重置。
                onPageStarted = { if (error.isBlank()) loading = true },
                onPageFinished = {
                    loading = false
                    position?.pageReady()
                },
                onPageError = { message -> loading = false; error = message },
                onRenderProcessGone = { error = "原文渲染进程退出，请重试" },
            )
        }
    }
}

/**
 * 离线缓存正文。
 *
 * 与在线阅读共用同一套安全设置与字号开关，只是数据来自本地缓存而不是网络；
 * 离开组合时摘掉客户端并销毁网页，避免离线页在后台继续加载。
 * 传入 [position] 时同样跟随滚动并在装载后恢复到已保存的位置。
 */
@Composable
internal fun CachedArticleBodyV2(
    cached: CachedArticle,
    zoom: Int,
    modifier: Modifier = Modifier,
    noImages: Boolean = false,
    position: ReadingPosition? = null,
) {
    val policy = remember { DuskWebViewPolicy(timeoutSeconds = 60) }
    val settings = remember(zoom, noImages) {
        DuskWebViewSettings(textZoom = zoom, loadsImagesAutomatically = !noImages, blockNetworkImage = noImages)
    }
    Column(modifier.fillMaxWidth().testTag(WanTestTags.READER)) {
        Text(
            "离线缓存 · 保存于 " + cachedAt(cached.storedAtMillis),
            Modifier.padding(horizontal = DuskDensity.page, vertical = 12.dp).testTag(WanTestTags.READER_STATUS),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 链接或正文变化时重建网页并销毁旧实例，避免 AndroidView 复用上一篇文章的 HTML。
        key(cachedArticleContentKey(cached)) {
            val created = remember { mutableStateOf<WebView?>(null) }
            // 读者是否正按着正文网页：网页据此区分读者的滚动与它自己的位移。
            val touching = remember { mutableStateOf(false) }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag(WanTestTags.READER_OFFLINE).trackReaderTouch(touching),
                factory = { context ->
                    DuskWebViews.create(context, policy = policy, settings = settings).also { view ->
                        created.value = view
                        // 离线正文来自本地，装载指令同步生效，这里直接视为页面就绪；恢复位置按间隔重复施加。
                        position?.attach(WebViewReadingViewport(view, touching::value))
                        view.loadDataWithBaseURL(cached.link, cached.html, "text/html", "utf-8", null)
                        position?.pageReady()
                    }
                },
                update = { view -> DuskWebViews.applySettings(view, settings) },
            )
            DisposableEffect(Unit) {
                onDispose {
                    created.value?.let { view ->
                        view.webViewClient = WebViewClient()
                        view.stopLoading()
                        view.clearHistory()
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.destroy()
                    }
                    created.value = null
                }
            }
        }
    }
}
