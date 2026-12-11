@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.webview.core.DuskSafeWebView
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import com.lzq.dusk.webview.core.DuskWebViewSettings

/** 同一阅读器用于全屏路由和宽屏详情栏，离开时框架自动停止加载并销毁网页。 */
@Composable
fun ReaderScreen(model: WanViewModel, destination: ReaderDestination, back: () -> Unit, navigator: WanNavigator) {
    var article by rememberSaveable(destination.article.link) { mutableStateOf(WanJson.encodeToString(Article.serializer(), destination.article)) }
    val current = remember(article) { runCatching { WanJson.decodeFromString(Article.serializer(), article) }.getOrDefault(destination.article) }
    val title = remember(current.title) { plainText(current.title) }
    val state by model.state.collectAsStateWithLifecycle()
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val goBack: () -> Unit = { web?.takeIf { it.canGoBack() }?.goBack() ?: back() }
    BackHandler { goBack() }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }, navigationIcon = { IconButton(goBack, Modifier.testTag(WanTestTags.BACK)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") } }, actions = {
            val selected = state.favoriteOverrides[current.link] ?: model.isFavorite(current)
            FilledIconToggleButton(selected, { model.favorite(current) }, modifier = Modifier.testTag(WanTestTags.FAVORITE + current.id)) { Icon(if (selected) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "收藏文章") }
            IconButton({ runCatching { context.startActivity(shareTextIntent(title + "\n" + current.link)) }.onFailure { model.notice("暂时无法分享") } }, Modifier.testTag("reader-share")) { Icon(Icons.Rounded.Share, "分享") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "更多阅读选项") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("复制链接") }, { menu = false; copyText(context, current.link); model.notice("链接已复制") })
                    DropdownMenuItem({ Text("浏览器打开") }, { menu = false; openBrowser(context, current.link, model) })
                    DropdownMenuItem({ Text("阅读字号") }, { menu = false; zoom = true }, modifier = Modifier.testTag(WanTestTags.READER_ZOOM))
                    DropdownMenuItem({ Text("查看作者文章") }, { menu = false; navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, query = current.author.ifBlank { current.shareUser }), current.author.ifBlank { current.shareUser })) })
                }
            }
        }, windowInsets = WindowInsets(0))
        WebArticle(current.link, settings.textZoom, Modifier.weight(1f), noImages = settings.noImages, onWeb = { web = it })
        if (destination.siblings.isNotEmpty()) {
            val index = destination.siblings.indexOfFirst { it.id == current.id && it.link == current.link }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ val next = destination.siblings[index - 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, enabled = index > 0, modifier = Modifier.testTag("reader-previous")) { Text("上一篇") }
                TextButton({ val next = destination.siblings[index + 1]; model.storage.rememberArticle(next); article = WanJson.encodeToString(Article.serializer(), next) }, enabled = index >= 0 && index < destination.siblings.lastIndex, modifier = Modifier.testTag("reader-next")) { Text("下一篇") }
            }
        }
    }
    if (zoom) AlertDialog(onDismissRequest = { model.storage.persistSettings(); zoom = false }, title = { Text("阅读字号") }, text = { Column { Text(settings.textZoom.toString() + "%"); Slider(settings.textZoom.toFloat(), { value -> model.storage.previewTextZoom(value.toInt()) }, onValueChangeFinished = { model.storage.persistSettings() }, valueRange = 100f..145f, steps = 8, modifier = Modifier.testTag("reader-zoom-slider")) } }, confirmButton = { TextButton({ model.storage.persistSettings(); zoom = false }) { Text("完成") } })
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
        Text(if (error.isNotBlank()) error else if (loading) "正在加载原文…" else "原文加载完成", Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag(WanTestTags.READER_STATUS), style = MaterialTheme.typography.labelSmall, color = if (error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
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
                onPageStarted = { loading = true; error = "" },
                onPageFinished = { loading = false },
                onPageError = { message -> loading = false; error = message },
                onRenderProcessGone = { error = "原文渲染进程退出，请重试" },
            )
        }
    }
}
