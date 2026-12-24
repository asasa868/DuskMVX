@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import com.lzq.dusk.ui.component.button.DuskIconButton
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
import com.lzq.dusk.webview.core.DuskSafeWebView
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import com.lzq.dusk.webview.core.DuskWebViewSettings
import com.lzq.dusk.webview.core.DuskWebViews
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 同一阅读器用于全屏路由和宽屏详情栏，离开时框架自动停止加载并销毁网页。 */
@Composable
fun ReaderScreen(model: WanViewModel, destination: ReaderDestination, back: () -> Unit, navigator: WanNavigator) {
    var article by rememberSaveable(destination.article.link) { mutableStateOf(WanJson.encodeToString(Article.serializer(), destination.article)) }
    val current = remember(article) { runCatching { WanJson.decodeFromString(Article.serializer(), article) }.getOrDefault(destination.article) }
    val title = remember(current.title) { plainText(current.title) }
    val state by model.state.collectAsStateWithLifecycle()
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val flags by model.featureValues.collectAsStateWithLifecycle()
    val online by Dusk.isConnected.collectAsStateWithLifecycle()
    val offlineEnabled = model.offlineReadingEnabled(flags)
    val fallbackState = remember { MutableStateFlow(OfflineState<CachedArticle>(null, null, null, false, null)) }
    val resource = remember(current.link, offlineEnabled) { if (offlineEnabled) model.articleResource(current) else null }
    val cachedState by (resource?.state ?: fallbackState).collectAsStateWithLifecycle()
    val pendingFavorites by model.favoritePending.collectAsStateWithLifecycle()
    val pending = pendingFavorites.values.lastOrNull { it.request.identity == articleIdentity(current) }
    // 开关关闭时回到纯网络模式：不读缓存、不写缓存，也不展示离线标注。
    LaunchedEffect(current.link, offlineEnabled) { if (offlineEnabled) model.loadArticle(current) }
    val cached = cachedState.data
    // 设备离线或本次刷新失败且存在缓存时才回退到缓存正文，在线路径保持原有 URL 加载。
    val offlineFallback = readerOfflineFallback(offlineEnabled, online, cached, cachedState)
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val goBack: () -> Unit = { web?.takeIf { it.canGoBack() }?.goBack() ?: back() }
    BackHandler { goBack() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        WanNavigationBar(title, navigation = { DuskIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回",goBack,Modifier.testTag(WanTestTags.BACK)) }, actions = {
            val selected = state.favoriteOverrides[current.link] ?: model.isFavorite(current)
            WanFavoriteToggle(selected,{ model.favorite(current) },"收藏文章",Modifier.testTag(WanTestTags.FAVORITE + current.id))
            // 把正文导出到 FileProvider 暴露的 cache/share，再交给系统分享面板；接收方读取的是文件而不是剪贴板文本。
            IconButton({
                runCatching {
                    val directory = Dusk.share().cacheDirectory(context).apply { mkdirs() }
                    val file = File(directory, "article-${current.id}.txt")
                    file.writeText(cached?.html?.takeIf { it.isNotBlank() } ?: (title + "\n" + current.link))
                    context.startActivity(Dusk.share().intent(context, listOf(file), "text/plain", "分享文章"))
                }.onFailure { model.notice("暂时无法分享") }
            }, Modifier.testTag("reader-share")) { Icon(Icons.Rounded.Share, "分享") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "更多阅读选项") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("复制链接") }, { menu = false; copyText(context, current.link); model.notice("链接已复制") })
                    DropdownMenuItem({ Text("浏览器打开") }, { menu = false; openBrowser(context, current.link, model) })
                    DropdownMenuItem({ Text("阅读字号") }, { menu = false; zoom = true }, modifier = Modifier.testTag(WanTestTags.READER_ZOOM))
                    DropdownMenuItem({ Text("查看作者文章") }, { menu = false; navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, query = current.author.ifBlank { current.shareUser }), current.author.ifBlank { current.shareUser })) })
                }
            }
        })
        if (pending != null) FavoriteSyncBanner(pending) { model.retryFavorite(current) }
        if (offlineFallback && cached != null) {
            CachedArticleBody(cached, settings.textZoom, Modifier.weight(1f), noImages = settings.noImages)
        } else {
            WebArticle(current.link, settings.textZoom, Modifier.weight(1f), noImages = settings.noImages, onWeb = { web = it })
        }
        if (destination.siblings.isNotEmpty()) {
            val index = destination.siblings.indexOfFirst { it.id == current.id && it.link == current.link }
            Row(Modifier.fillMaxWidth().padding(horizontal = DuskDensity.page,vertical=8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ val next = destination.siblings[index - 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, enabled = index > 0, modifier = Modifier.testTag("reader-previous")) { Text("上一篇") }
                TextButton({ val next = destination.siblings[index + 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, enabled = index >= 0 && index < destination.siblings.lastIndex, modifier = Modifier.testTag("reader-next")) { Text("下一篇") }
            }
        }
    }
    if (zoom) AlertDialog(onDismissRequest = { model.storage.persistSettings(); zoom = false }, title = { Text("阅读字号") }, text = { val sliderState = rememberSliderState(value = settings.textZoom.toFloat(), steps = 8, trackRange = 100f..145f); sliderState.value = settings.textZoom.toFloat(); Column { Text(settings.textZoom.toString() + "%"); Slider(state = sliderState, onValueChange = { value -> model.storage.previewTextZoom(value.toInt()) }, modifier = Modifier.testTag("reader-zoom-slider"), enabled = true, onValueChangeFinished = { model.storage.persistSettings() }) } }, confirmButton = { TextButton({ model.storage.persistSettings(); zoom = false }) { Text("完成") } })
}

/**
 * 原文承载：直接使用 2.0 安全 WebView，脚本、存储与图片策略由框架统一冻结，
 * SSL 错误一律取消，渲染进程退出时由框架重建；示例只负责加载状态与重试入口。
 */
@Composable
fun WebArticle(url: String, zoom: Int, modifier: Modifier = Modifier, noImages: Boolean = false, onWeb: (WebView?) -> Unit = {}) {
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
        if (loading) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(if (error.isNotBlank()) error else if (loading) "正在加载原文…" else "原文加载完成", Modifier.padding(horizontal = DuskDensity.page, vertical = 12.dp).testTag(WanTestTags.READER_STATUS), style = MaterialTheme.typography.labelSmall, color = if (error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if (error.isNotBlank()) {
            FeedStatus(FeedState(error = WanFailure.Business(-1, error)), { generation++ }, {}, Modifier.weight(1f))
            TextButton({ generation++ }, Modifier.testTag(WanTestTags.READER_RETRY)) { Text("重试原文") }
        } else key(url, generation) {
            DuskSafeWebView(
                url = url,
                modifier = Modifier.fillMaxWidth().weight(1f),
                policy = policy,
                settings = DuskWebViewSettings(textZoom = zoom, loadsImagesAutomatically = !noImages, blockNetworkImage = noImages),
                onWebViewCreated = { created -> onWeb(created) },
                // 仅在无错误态时标记加载，避免错误回调后的页面开始事件清空错误态；错误态仅随地址或重算代数重置。
                onPageStarted = { if (error.isBlank()) loading = true },
                onPageFinished = { loading = false },
                onPageError = { message -> loading = false; error = message },
                onRenderProcessGone = { error = "原文渲染进程退出，请重试" },
            )
        }
    }
}

/**
 * 收藏同步状态条：待同步时说明会自动提交，失败时提供手动重试。
 */
@Composable
fun FavoriteSyncBanner(pending: FavoritePending, retry: () -> Unit) {
    val failed = pending.state == FavoriteSyncState.FAILED
    Surface(color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag(WanTestTags.FAVORITE_SYNC),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                if (failed) "收藏同步失败：" + pending.message.ifBlank { "稍后重试" } else "收藏待同步，联网后自动提交",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (failed) TextButton({ retry() }) { Text("重试") }
        }
    }
}

/**
 * 离线缓存正文。
 *
 * 与在线阅读共用同一套安全设置与字号开关，只是数据来自本地缓存而不是网络；
 * 离开组合时摘掉客户端并销毁网页，避免离线页在后台继续加载。
 */
@Composable
fun CachedArticleBody(cached: CachedArticle, zoom: Int, modifier: Modifier = Modifier, noImages: Boolean = false) {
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
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag(WanTestTags.READER_OFFLINE),
                factory = { context ->
                    DuskWebViews.create(context, policy = policy, settings = settings).also { view ->
                        created.value = view
                        view.loadDataWithBaseURL(cached.link, cached.html, "text/html", "utf-8", null)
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

/** 缓存时间按本地时区展示，缺少时间戳时明确标注未知。 */
internal fun cachedAt(millis: Long): String =
    if (millis <= 0L) "未知时间" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
