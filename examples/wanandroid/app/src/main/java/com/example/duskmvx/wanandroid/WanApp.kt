@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.example.duskmvx.wanandroid

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors
import com.lzq.dusk.ui.token.duskReducedMotion
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.*
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.*
import androidx.navigation.compose.*
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.h5.DuskH5Destination
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.host.DuskNavHost
import com.lzq.dusk.navigation.host.rememberDuskNavController
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** 二级列表路由携带显式查询与可共享的路线封面。 */
@Serializable
data class FeedDestination(val key: PageKey, val title: String, val cover: String = "")

/** 供阅读器渲染和旧版路由恢复使用，教程相邻文章只在展示时组装。 */
@Serializable
data class ReaderDestination(val article: Article, val siblings: List<Article> = emptyList())

/** 页面只发送导航意图，避免组件持有导航控制器。 */
class WanNavigator internal constructor(
    val feed: (FeedDestination) -> Unit,
    internal val openReader: (Article, PageKey?) -> Unit,
    val route: (String) -> Unit,
    val login: () -> Unit,
    val article: (ReaderDestination) -> Unit = { openReader(it.article, null) },
) {
    /** 兼容原有页面和未提供来源的阅读入口。 */
    constructor(feed: (FeedDestination) -> Unit, article: (ReaderDestination) -> Unit, route: (String) -> Unit, login: () -> Unit) :
        this(feed, { row, _ -> article(ReaderDestination(row)) }, route, login, article)
}

internal val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
internal val LocalTransition = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** 五页导航、全局一次性事件和宽屏侧栏的组合入口。 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun WanApp(
    model: WanViewModel,
    width: WindowWidthSizeClass,
    deepLink: android.net.Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 进程重建后框架没有交还返回栈时，用持久化的阅读会话直接回到原文章；深链启动以深链为准。
    val nav = rememberDuskNavController(*rememberReaderRestore(model.storage, deepLink != null).toTypedArray())
    // 阅读页离开返回栈或页面被结束后清除阅读会话，之后的冷启动回到首页。
    val stack = nav.stack
    ReaderSessionLifetime(model.storage, stack) { nav.stack }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val login = rememberWanLogin(model.pendingEffects, model::acknowledgeEffect)
    WanNoticeEffects(model, snackbar)
    val navigator = remember(nav, model, login) {
        WanNavigator(
            feed = { nav.navigate(FeedRoute(WanRoutes.encodeFeed(it))) },
            openReader = { article, source ->
                model.storage.rememberArticle(article)
                val reference = ReaderReference(article, source)
                val top = nav.current
                val routes = nav.stack
                if (routes.getOrNull(routes.lastIndex - 1) == MainRoute && top.isReaderRoute()) {
                    if (top != reference) nav.replace(reference)
                } else {
                    nav.navigate(reference)
                }
            },
            route = { value ->
                when {
                    value == "home" -> nav.reset(MainRoute)
                    value == "search" -> nav.navigate(SearchRoute())
                    value.startsWith("search/") -> nav.navigate(SearchRoute(value.removePrefix("search/").toIntOrNull() ?: 0))
                    value == "settings" -> nav.navigate(SettingsRoute)
                    value == "about" -> nav.navigate(AboutRoute)
                    value == "media" -> nav.navigate(MediaLabRoute)
                    value == "camera" -> nav.navigate(CameraLabRoute)
                    value == "gallery" -> nav.navigate(GalleryRoute)
                }
            },
            login = {
                if (!login.value && model.pendingEffects.value.none { it.effect == WanEffect.Login }) {
                    model.authenticated {}
                }
            },
        )
    }
    // 系统意图交给所在活动的返回栈，动态深链规则仍由框架解析。
    LaunchedEffect(nav, deepLink) {
        val uri = deepLink ?: return@LaunchedEffect
        DuskNavigation.parseDeepLink(uri)?.takeUnless { it == nav.current }?.let(nav::navigate)
        onDeepLinkHandled()
    }
    val splitReader = width == WindowWidthSizeClass.Expanded &&
        stack.getOrNull(stack.lastIndex - 1) == MainRoute && nav.current.isReaderRoute()
    val connected by Dusk.isConnected.collectAsStateWithLifecycle()
    Scaffold(modifier = modifier, snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            AnimatedVisibility(!connected, enter = slideInVertically() + fadeIn(), exit = slideOutVertically() + fadeOut()) {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer) { Text("当前离线，浏览记录仍可查看", Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium) }
            }
            SharedTransitionLayout(Modifier.weight(1f).fillMaxWidth()) {
                val shared = this
                DuskNavHost(nav, modifier = Modifier.fillMaxSize()) {
                    // 主界面作为列表目的地，阅读页与深链文章页作为详情目的地：
                    // 平板同屏双栏，手机单栏，返回语义与返回栈一致。
                    // 一级页已自行承载体系等页面的双栏；只有真正进入路由详情时才参与外层列表详情场景。
                    // 否则场景会为尚未打开的详情预留大栏，把整个一级页限制在默认列表宽度内。
                    entry<MainRoute>(metadata = if (splitReader) ListDetailSceneStrategy.listPane(sceneKey = READER_SCENE) else emptyMap()) {
                        CompositionLocalProvider(LocalShared provides shared) {
                            // 路由详情同屏时，一级列表只占一个窄栏，不能沿用整个窗口的宽屏导航侧栏。
                            RootScreenContent(model, if (splitReader) WindowWidthSizeClass.Compact else width, navigator, Modifier) {
                                if (splitReader) nav.pop()
                            }
                        }
                    }
                    entry<FeedRoute> { route ->
                        val destination = remember(route) { WanRoutes.decodeFeed(route.value) ?: FeedDestination(PageKey(Feed.HOME), Feed.HOME.title) }
                        var displayedKey by remember(destination) { mutableStateOf(destination.key) }
                        CompositionLocalProvider(LocalShared provides shared) {
                            SecondaryPage(destination.title, { nav.pop() }, actions = { DuskIconButton(Icons.Rounded.Refresh, "刷新",{ model.refresh(displayedKey) }, Modifier.testTag(WanTestTags.REFRESH)) }) {
                                AccountFeedScreen(model, destination, navigator, onActive = { displayedKey = it })
                            }
                        }
                    }
                    entry<ReaderReference>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { reference ->
                        ReaderPane(splitReader) { ReaderRouteScreen(model, reference, { nav.pop() }, navigator) }
                    }
                    entry<ReaderRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { route ->
                        ReaderPane(splitReader) { SavedReaderScreen(model, route.value, { nav.pop() }, navigator) }
                    }
                    entry<ArticleRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { route ->
                        ReaderPane(splitReader) { ArticleRouteScreen(model, route.id, { nav.pop() }, navigator) }
                    }
                    entry<SearchRoute> { route -> SearchScreen(model, navigator, { nav.pop() }, route.wx ?: 0) }
                    entry<SettingsRoute> {
                        SettingsScreenV2(
                            model,
                            onBack = { nav.pop() },
                            onOpenHelp = { WanLinks.helpUrl?.let { nav.navigate(DuskH5Route(it)) } },
                            onOpenExternal = { nav.navigate(DuskH5Route(WanLinks.EXTERNAL_HELP_URL)) },
                            onOpenDebugPanel = { nav.navigate(DebugPanelRoute) },
                        )
                    }
                    entry<AboutRoute> {
                        SecondaryPage("关于暮光", { nav.pop() }) {
                            // 只读取公开应用与设备信息，不读取受限标识。
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(DuskDensity.page), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                WanPageHeading("关于暮光", "让每一次探索都有所收获")
                                Text("暮光阅读 " + appVersionName() + "\nDuskMVX " + com.lzq.dusk.ui.DuskUi.VERSION + "\n内容来自玩安卓开放接口", style = MaterialTheme.typography.bodyLarge)
                                Text("当前设备：" + deviceLabel(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("开源许可：AndroidX 与 Compose 遵循 Apache 2.0；Coil 遵循 Apache 2.0。", style = MaterialTheme.typography.bodyMedium)
                                TextButton({ openBrowser(context, "https://www.wanandroid.com/", model) }) { Text("查看接口来源") }
                            }
                        }
                    }
                    entry<MediaLabRoute> { SecondaryPage("媒体实验室", { nav.pop() }) { MediaLabScreen() } }
                    entry<DebugPanelRoute> { SecondaryPage("调试面板", { nav.pop() }) { DebugPanelScreen() } }
                    entry<CameraLabRoute> { SecondaryPage("相机实验室", { nav.pop() }) { CameraLabScreen() } }
                    entry<GalleryRoute> { GalleryScreen({ nav.pop() }) }
                    entry<DuskH5Route> { route -> DuskH5Destination(route, nav) }
                }
            }
        }
    }
    if (login.value) LoginSheet(model, { login.value = false })
}

private fun com.lzq.dusk.navigation.route.DuskRoute.isReaderRoute(): Boolean =
    this is ReaderReference || this is ReaderRoute || this is ArticleRoute

@Composable
private fun ReaderPane(split: Boolean, content: @Composable () -> Unit) {
    Box(if (split) Modifier.fillMaxSize().testTag(WanTestTags.WIDE) else Modifier.fillMaxSize()) { content() }
}

/** 二级页面统一顶栏和返回目标，内容区不写死高度。 */
@Composable
fun SecondaryPage(title: String, back: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        WanNavigationBar(title, navigation={DuskIconButton(Icons.AutoMirrored.Rounded.ArrowBack,"返回",back,Modifier.testTag(WanTestTags.BACK))},actions=actions)
        content()
    }
}

/** 一级页在紧凑窗口使用底栏，中宽窗口使用导航侧栏。 */
@Composable
fun RootScreen(model: WanViewModel, width: WindowWidthSizeClass, navigator: WanNavigator, modifier: Modifier = Modifier) =
    RootScreenContent(model, width, navigator, modifier) {}

@Composable
private fun RootScreenContent(
    model: WanViewModel,
    width: WindowWidthSizeClass,
    navigator: WanNavigator,
    modifier: Modifier,
    closeReader: () -> Unit,
) {
    val reduced=duskReducedMotion()
    val glassColors=duskGlassColors(DuskGlassMaterial.FROSTED,MaterialTheme.colorScheme,LocalDuskGlassPolicy.current.highContrast)
    val menuColors=duskGlassColors(DuskGlassMaterial.THICK,MaterialTheme.colorScheme,LocalDuskGlassPolicy.current.highContrast)
    val labels = listOf("首页", "体系", "公众号", "导航", "我的")
    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.Dashboard, Icons.Rounded.Subscriptions, Icons.Rounded.Explore, Icons.Rounded.Person)
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var tick by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(PageKey(Feed.HOME)) }
    var catalogFiltering by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val holder = rememberSaveableStateHolder()
    val state by model.state.collectAsStateWithLifecycle()
    val wide = width != WindowWidthSizeClass.Compact
    val expanded = width == WindowWidthSizeClass.Expanded
    fun select(index: Int) {
        focus.clearFocus(); keyboard?.hide()
        if (selected == index) {
            tick++
            scope.launch { if(reduced) scroll.state.heightOffset=0f else animate(scroll.state.heightOffset, 0f) { value, _ -> scroll.state.heightOffset = value } }
        } else {
            closeReader()
            selected = index
        }
    }
    val navigationIcon: @Composable (Int) -> Unit = { index ->
        BadgedBox(badge = { AnimatedVisibility(index == 4 && state.unread > 0, enter = if(reduced) EnterTransition.None else scaleIn(), exit = if(reduced) ExitTransition.None else scaleOut()) { Badge { Text(state.unread.toString()) } } }) { Icon(icons[index], null) }
    }
    Row(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (wide) NavigationRail(Modifier.fillMaxHeight().padding(8.dp).width(if (expanded) 120.dp else 80.dp).duskGlass(), containerColor = Color.Transparent, contentColor=glassColors.content, header = { Icon(Icons.Rounded.AutoStories, null, Modifier.padding(20.dp)); Text("暮光", style = MaterialTheme.typography.titleMedium) }) { Spacer(Modifier.height(28.dp)); labels.forEachIndexed { index, label -> NavigationRailItem(selected == index, { select(index) }, { navigationIcon(index) }, label = { Text(label) }, modifier = Modifier.testTag(WanTestTags.NAV + index)) } }
        Column(Modifier.weight(1f).nestedScroll(scroll.nestedScrollConnection)) {
            LargeTopAppBar(title = { Column { Text(if (selected == 0) "暮光阅读" else labels[selected], fontWeight = FontWeight.SemiBold) } },
                actions = {
                    DuskIconButton(if (selected == 1 && current.feed == Feed.TREE && catalogFiltering) Icons.Rounded.Close else Icons.Rounded.Search, if (selected == 1 && current.feed == Feed.TREE) "筛选体系章节" else "搜索",{ if (selected == 1 && current.feed == Feed.TREE) catalogFiltering = !catalogFiltering else navigator.route(if (selected == 2 && current.feed == Feed.WX) "search/" + current.id else "search") }, Modifier.testTag(WanTestTags.SEARCH))
                    Box {
                        DuskIconButton(Icons.Rounded.MoreVert, "更多",{ menu = true })
                        DropdownMenu(menu, { menu = false },modifier=Modifier.duskGlass(DuskGlassMaterial.THICK),containerColor=Color.Transparent) {
                            DropdownMenuItem({ Text("刷新") }, { menu = false; if (selected == 4) model.account() else model.refresh(current) }, modifier = Modifier.testTag(WanTestTags.REFRESH),colors=MenuDefaults.itemColors(textColor=menuColors.content))
                            listOf(
                                "设置" to "settings",
                                "关于" to "about",
                                "媒体实验室" to "media",
                                "相机实验室" to "camera",
                                "组件画廊" to "gallery",
                            ).forEach { (title, route) -> DropdownMenuItem({ Text(title) }, { menu = false; navigator.route(route) },colors=MenuDefaults.itemColors(textColor=menuColors.content)) }
                        }
                    }
                }, modifier=Modifier.padding(horizontal=12.dp,vertical=6.dp).duskGlass(),colors=TopAppBarDefaults.topAppBarColors(containerColor=Color.Transparent,scrolledContainerColor=Color.Transparent,titleContentColor=glassColors.content,navigationIconContentColor=glassColors.content,actionIconContentColor=glassColors.content),expandedHeight = 112.dp * LocalDensity.current.fontScale.coerceAtLeast(1f), scrollBehavior = scroll, windowInsets = WindowInsets(0))
            AdaptiveSplit(expanded && selected in 1..3, modifier = Modifier.weight(1f), list = {
                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(selected, transitionSpec = { if(reduced) EnterTransition.None togetherWith ExitTransition.None else fadeIn() togetherWith fadeOut() }, label = "一级页切换") { page ->
                        holder.SaveableStateProvider(page) {
                            when (page) {
                                in 0..3 -> DiscoveryScreen(model, page, navigator, tick, { current = it }, catalogFiltering)
                                else -> ProfileNavigation(model, navigator, scrollTick = tick)
                            }
                        }
                    }
                }
            }, detail = {
                Surface(Modifier.fillMaxSize().padding(12.dp).testTag(WanTestTags.WIDE), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { Icon(Icons.Rounded.AutoStories, null); Text("选一篇，开始阅读", style = MaterialTheme.typography.headlineSmall); Text("让每一次探索都有所收获", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            })
            if (!wide) WanBottomNavigation(labels,selected,::select,navigationIcon)
        }
    }
}

/** 大窗口使用官方自适应列表详情容器，缩小后恢复单栏。 */
@OptIn(androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveSplit(expanded: Boolean, list: @Composable () -> Unit, detail: @Composable () -> Unit, modifier: Modifier = Modifier) {
    if (expanded) {
        val navigator = rememberListDetailPaneScaffoldNavigator<String>()
        ListDetailPaneScaffold(navigator.scaffoldDirective, navigator.scaffoldValue,
            listPane = { AnimatedPane { list() } }, detailPane = { AnimatedPane { detail() } }, modifier = modifier)
    } else Box(modifier) { list() }
}

/** 旧列表入口沿用同一套分页、刷新和评论交互。 */
@Composable
fun FeedScreen(model: WanViewModel, key: PageKey, navigator: WanNavigator, modifier: Modifier = Modifier, scrollTick: Int = 0, cover: String = "", onActive: (PageKey) -> Unit = {}, filter: String = "", onScrolling: (Boolean) -> Unit = {}, onEmpty: (() -> Unit)? = null) =
    FeedScreenV2(model, key, navigator, modifier, scrollTick, cover, onActive, filter, onScrolling, onEmpty)

/** 个人导航按账户、内容、待办与通用分组，重建后仍保留登录入口。 */
@Composable
fun ProfileNavigation(model: WanViewModel, navigator: WanNavigator, modifier: Modifier = Modifier, scrollTick: Int = 0) {
    val reduced=duskReducedMotion()
    val user by model.storage.user.collectAsStateWithLifecycle()
    val all by model.state.collectAsStateWithLifecycle()
    val history by model.storage.historyEntries.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    var addCollection by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    LaunchedEffect(all.session, user.id) { if (addCollection != (all.session to user.id)) addCollection = null }
    LaunchedEffect(user.id) { model.account() }
    LaunchedEffect(scrollTick) { if (scrollTick > 0) {if(reduced) list.scrollToItem(0) else list.animateScrollToItem(0)} }
    fun open(feed: Feed) {
        val action = { navigator.feed(FeedDestination(PageKey(feed, id = if (feed == Feed.SHARES) user.id else 0), if (feed == Feed.SHARES) "我的分享" else feed.title)) }
        if (feed in setOf(Feed.HISTORY, Feed.RANKING)) action() else model.authenticated(action)
    }
    val groups = listOf("账户" to listOf(Feed.COINS, Feed.RANKING, Feed.UNREAD), "内容" to listOf(Feed.COLLECTIONS, Feed.USER_TOOLS, Feed.SHARES, Feed.PRIVATE), "待办" to listOf(Feed.TODOS), "通用" to listOf(Feed.HISTORY))
    LazyColumn(modifier.fillMaxSize().testTag("profile-list"), state = list, contentPadding = PaddingValues(DuskDensity.page), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        item("identity") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (user.id > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primary) {
                                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { Text(user.displayName.take(1), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimary) }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary) { Text("等级 " + all.coin.level, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary) }
                            }
                            IconButton({ open(Feed.UNREAD) }, Modifier.testTag("profile-messages")) {
                                BadgedBox(badge = { androidx.compose.animation.AnimatedVisibility(all.unread > 0, enter = if(reduced) EnterTransition.None else scaleIn(), exit = if(reduced) ExitTransition.None else scaleOut()) { Badge { Text(all.unread.toString()) } } }) { Icon(Icons.Rounded.NotificationsNone, "站内消息", tint = MaterialTheme.colorScheme.onSurface) }
                            }
                        }
                        Text("积分 " + all.coin.coinCount + " · 排名 " + all.coin.rank, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    } else {
                        Text("你的知识，值得被珍藏", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                        DuskButton("登录 / 注册",navigator.login, Modifier.fillMaxWidth().heightIn(min=DuskDensity.touch).testTag(WanTestTags.LOGIN))
                    }
                    Text("读过的、喜欢的、准备做的，都在这里。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        groups.forEach { (group, feeds) ->
            item("group-" + group) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(group, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                        Column {
                            feeds.forEachIndexed { index, feed ->
                                val icon = when (feed) {
                                    Feed.COINS -> Icons.Rounded.Stars
                                    Feed.RANKING -> Icons.Rounded.Leaderboard
                                    Feed.UNREAD -> Icons.Rounded.MarkEmailUnread
                                    Feed.COLLECTIONS -> Icons.Rounded.Bookmarks
                                    Feed.USER_TOOLS -> Icons.Rounded.Language
                                    Feed.SHARES -> Icons.Rounded.Share
                                    Feed.PRIVATE -> Icons.Rounded.Lock
                                    Feed.TODOS -> Icons.Rounded.Checklist
                                    else -> Icons.Rounded.History
                                }
                                val subtitle = if (user.id == 0 && feed !in setOf(Feed.HISTORY, Feed.RANKING)) {
                                    "登录后同步"
                                } else {
                                    when (feed) {
                                        Feed.COINS -> "积分 " + all.coin.coinCount + " · 等级 " + all.coin.level
                                        Feed.RANKING -> if (user.id > 0) "我的排名 " + all.coin.rank else "发现社区贡献者"
                                        Feed.UNREAD -> all.unread.toString() + " 条未读"
                                        Feed.COLLECTIONS -> "保存喜欢的文章与站外链接"
                                        Feed.USER_TOOLS -> "常用网站，随时直达"
                                        Feed.SHARES -> "分享发现，与社区交流"
                                        Feed.PRIVATE -> "管理尚未公开的文章"
                                        Feed.TODOS -> "记录计划，按优先级完成"
                                        else -> "最近 " + history.size + " 篇阅读"
                                    }
                                }
                                MenuRow(if (feed == Feed.SHARES) "我的分享" else feed.title, subtitle, { open(feed) }, Modifier.testTag(WanTestTags.MENU + feed.name), leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) })
                                if (index < feeds.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                            if (group == "内容") {
                                HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                MenuRow("添加收藏", "把站外好文章也留在这里", { model.authenticated { addCollection = model.state.value.session to model.storage.user.value.id } }, Modifier.testTag("profile-add-collection"), leading = { Icon(Icons.Rounded.BookmarkAdd, null, tint = MaterialTheme.colorScheme.primary) })
                            }
                            if (group == "通用") {
                                listOf(Triple("settings", "设置", "主题、阅读偏好与缓存"), Triple("about", "关于暮光", "版本、接口来源与开源许可"), Triple("gallery", "组件画廊", "Dusk UI 组件、状态与页面模板")).forEach { (route, title, subtitle) ->
                                    HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    MenuRow(title, subtitle, { navigator.route(route) }, Modifier.testTag(WanTestTags.MENU + route), leading = { Icon(if (route == "settings") Icons.Rounded.Settings else Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary) })
                                }
                                if (user.id > 0) TextButton({ model.logout() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !all.loggingOut) { Text(if (all.loggingOut) "正在退出登录" else "退出登录") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (addCollection != null) MutationSheet(model, Feed.COLLECTIONS, dismiss = { addCollection = null }, saved = { model.refresh(PageKey(Feed.COLLECTIONS)) })
}
