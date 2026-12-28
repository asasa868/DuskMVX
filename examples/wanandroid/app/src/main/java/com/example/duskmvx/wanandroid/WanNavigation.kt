/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.2.0
 * @description: Navigation 3 路由、深链与后端页面指令接线
 *
 * 示例把单 Activity 的主导航交给框架的 `DuskNavHost`：主界面是列表目的地，
 * 阅读页与深链文章页是详情目的地，由 `ListDetailSceneStrategy` 在平板双栏、手机单栏之间自适应。
 * 后端下发的「页面 + 参数」通过页面注册表映射到同一组路由，未知页面回落到主界面。
 */
package com.example.duskmvx.wanandroid

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.WanViewModel
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.navigation.config.DuskRouteConfigSource
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.plugin.NavigationPlugin
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** 主界面：五个一级页与宽屏列表-详情左栏。 */
@Serializable
data object MainRoute : DuskRoute

/** 二级列表页，值仍是示例既有的 Base64 编码。 */
@Serializable
data class FeedRoute(val value: String) : DuskRoute

/** 兼容旧版返回栈中的字符串阅读页。 */
@Serializable
data class ReaderRoute(val value: String) : DuskRoute

/** 深链直达的文章页：按编号在浏览记录或首页数据里解析文章。 */
@Serializable
data class ArticleRoute(val id: Int) : DuskRoute

/** 搜索页，`wx` 非空表示公众号内搜索。 */
@Serializable
data class SearchRoute(val wx: Int? = null) : DuskRoute

/** 设置页。 */
@Serializable
data object SettingsRoute : DuskRoute

/** 关于页。 */
@Serializable
data object AboutRoute : DuskRoute

/** 媒体实验室。 */
@Serializable
data object MediaLabRoute : DuskRoute

/** 调试面板。 */
@Serializable
data object DebugPanelRoute : DuskRoute

/** dusk-ui 组件画廊，只在示例内提供。 */
@Serializable
data object GalleryRoute : DuskRoute

/** 相机实验室。 */
@Serializable
data object CameraLabRoute : DuskRoute

/** 示例内的深链、H5 与调试入口常量。 */
object WanLinks {
    /** 帮助页 H5 固定端口：白名单在插件安装期冻结，设备用例据此启动本地服务。 */
    const val HELP_PORT: Int = 18080

    /** H5 白名单只放开本机回环上的帮助页端口。 */
    val H5_WHITELIST: Set<String> = setOf("127.0.0.1:$HELP_PORT", "localhost:$HELP_PORT")

    /** 调试启动参数注入的帮助页地址；空值时不展示入口。 */
    @Volatile
    var helpUrl: String? = null

    /** 站外页面示例地址，用于验证白名单拒绝。 */
    const val EXTERNAL_HELP_URL: String = "https://example.com/help"

    /** 设备用例注入的 Mock MP4 地址；为空时媒体实验室提示等待注入。 */
    @Volatile
    var mediaUrl: String? = null
}

/** 列表-详情场景键：主界面与阅读页共享同一个场景。 */
const val READER_SCENE: String = "wan-reader"

/** 深链声明：`dusk://article/{id}`。 */
fun wanDeepLinks(): List<DuskDeepLink> = listOf(
    DuskDeepLink("dusk", "article", "/{id}") { params ->
        params["id"]?.toIntOrNull()?.let(::ArticleRoute)
    },
)

/** 页面注册表：后端 payload 的 `article`（有参）与 `settings`（无参）映射到示例路由。 */
fun wanRouteRegistry(): DuskRouteRegistry = DuskRouteRegistry().apply {
    register("article") { params ->
        val id = (params?.get("id") as? JsonPrimitive)?.jsonPrimitive?.content?.toIntOrNull()
            ?: throw IllegalArgumentException("article 页面缺少 id 参数")
        ArticleRoute(id)
    }
    register("settings") { SettingsRoute }
}

/**
 * 后端路由配置源。
 *
 * 地址由设备用例写入示例私有偏好，运行期读取；没有配置地址时返回 null，
 * 导航插件会保持默认配置并跳过远端刷新。
 */
class WanRouteConfigSource(private val context: Context) : DuskRouteConfigSource {
    private val client by lazy { OkHttpClient() }

    override suspend fun fetch(): String? = withContext(Dispatchers.IO) {
        val url = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ROUTE_CONFIG_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?: return@withContext null
        runCatching {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                response.body.string()
            }
        }.getOrNull()
    }

    companion object {
        /** 示例私有偏好文件名。 */
        const val PREFS: String = "wan_platform"

        /** 后端路由配置地址键。 */
        const val KEY_ROUTE_CONFIG_URL: String = "route_config_url"
    }
}

/** 把示例的导航配置并入宿主插件配置。 */
internal fun DuskConfiguration.Builder.installWanNavigation(context: Context) {
    install(NavigationPlugin) {
        deepLinks = wanDeepLinks()
        h5Whitelist = WanLinks.H5_WHITELIST
        fallbackRoute = MainRoute
        registry = wanRouteRegistry()
        routeConfigSource = WanRouteConfigSource(context.applicationContext)
    }
}

/**
 * 深链文章页。
 *
 * 先查浏览记录（随浏览记录变化更新），再等首页数据到达后按编号匹配；
 * 首页尚未加载时触发首次加载，加载失败或已加载但无此文章时给出重试与返回入口。
 */
@Composable
fun ArticleRouteScreen(model: WanViewModel, id: Int, back: () -> Unit, navigator: WanNavigator) {
    val state by model.state.collectAsStateWithLifecycle()
    val history by model.storage.historyEntries.collectAsStateWithLifecycle()
    val home = state.pages[PageKey(Feed.HOME)]
    // 首页缓存保存的是原始 JSON 行，按公共模型解析后再匹配编号。
    val resolution = remember(id, history, home) {
        resolveWanArticleRoute(id, history, home)
    }
    LaunchedEffect(id, home?.started) {
        if (resolution is WanArticleRouteState.Loading && home?.started != true) model.enter(PageKey(Feed.HOME))
    }
    when (val current = resolution) {
        is WanArticleRouteState.Found -> {
            LaunchedEffect(current.article) { model.storage.rememberArticle(current.article) }
            val reference = ReaderReference(current.article, null)
            ReaderScreenV2(model, ReaderDestination(current.article), back, navigator, rememberReaderSession(model, reference))
        }
        WanArticleRouteState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("正在打开文章 $id", Modifier.testTag("article-loading"))
        }
        is WanArticleRouteState.Failed -> ArticleRouteFallback(
            title = "暂时无法打开文章",
            detail = current.message + "。编号链接只查找浏览记录和首页已加载的文章。",
            action = "重试加载首页",
            actionTag = "article-retry",
            retry = { model.refresh(PageKey(Feed.HOME)) },
            back = back,
        )
        is WanArticleRouteState.Missing -> ArticleRouteFallback(
            title = "未找到这篇文章",
            detail = current.message + "。编号链接只查找浏览记录和首页已加载的文章。",
            action = "重新加载首页",
            actionTag = "article-retry",
            retry = { model.refresh(PageKey(Feed.HOME)) },
            back = back,
        )
    }
}

/** 兼容旧版返回栈的两种阅读编码。 */
@Composable
internal fun SavedReaderScreen(model: WanViewModel, value: String, back: () -> Unit, navigator: WanNavigator) {
    val reference = remember(value) { WanRoutes.decodeReference(value) }
    if (reference != null) {
        ReaderRouteScreen(model, reference, back, navigator)
        return
    }
    val legacy = remember(value) { WanRoutes.decodeReader(value) }
    if (legacy != null) {
        val legacyReference = ReaderReference(legacy.article, null)
        ReaderScreenV2(model, legacy, back, navigator, rememberReaderSession(model, legacyReference))
    } else {
        ArticleRouteFallback(
            title = "无法恢复阅读记录",
            detail = "阅读地址已失效，请重新选择文章。",
            action = "重新加载首页",
            actionTag = "article-retry",
            retry = { model.refresh(PageKey(Feed.HOME)); back() },
            back = back,
        )
    }
}

@Composable
internal fun ReaderRouteScreen(model: WanViewModel, reference: ReaderReference, back: () -> Unit, navigator: WanNavigator) {
    val state by model.state.collectAsStateWithLifecycle()
    val history by model.storage.historyEntries.collectAsStateWithLifecycle()
    // 阅读页打开即登记阅读会话，进程重建后据此回到这篇文章与位置。
    val session = rememberReaderSession(model, reference)
    ReaderRouteContent(reference, state.pages[reference.pageKey], history, model::enter, { model.refresh(it) }, back) {
        ReaderScreenV2(model, it, back, navigator, session)
    }
}

@Composable
private fun rememberReaderSession(model: WanViewModel, reference: ReaderReference): ReaderSessionRecorder =
    remember(model.storage, reference.link, reference.source) { ReaderSessionRecorder(model.storage, reference) }

@Composable
internal fun ReaderRouteContent(
    reference: ReaderReference,
    page: FeedState?,
    history: List<Article>,
    enter: (PageKey) -> Unit,
    retry: (PageKey) -> Unit,
    back: () -> Unit,
    content: @Composable (ReaderDestination) -> Unit,
) {
    val destination = remember(reference, page, history) { resolveReader(reference, page, history) }
    // 恢复时先显示本地摘要，教程另外补载来源以恢复上一篇和下一篇。
    if (page?.started != true && (reference.pageKey.order == 1 || destination == null)) {
        LaunchedEffect(reference) { enter(reference.pageKey) }
    }
    when {
        destination != null -> content(destination)
        page?.error == null && (page?.started != true || page.loading) -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在打开文章", Modifier.testTag("article-loading"))
            }
        }
        else -> ArticleRouteFallback(
            title = if (page.error == null) "未找到这篇文章" else "暂时无法打开文章",
            detail = page.error?.message?.takeIf(String::isNotBlank) ?: "请重新加载来源列表，或返回选择其他文章。",
            action = "重新加载列表",
            actionTag = "article-retry",
            retry = { retry(reference.pageKey) },
            back = back,
        )
    }
}

/** 解析失败或无匹配时的说明页，提供重新加载与返回入口，避免停在加载占位。 */
@Composable
private fun ArticleRouteFallback(
    title: String,
    detail: String,
    action: String,
    actionTag: String,
    retry: () -> Unit,
    back: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(DuskDensity.page).testTag("article-error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        DuskButton(action, retry, modifier = Modifier.testTag(actionTag))
        Spacer(Modifier.height(8.dp))
        DuskButton("返回", back, variant = DuskButtonVariant.TEXT, modifier = Modifier.testTag("article-back"))
    }
}
