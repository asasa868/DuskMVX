@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.example.duskmvx.wanandroid

import android.os.SystemClock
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.*
import androidx.navigation.compose.*
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.debug.panel.DuskDebugPanel
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.h5.DuskH5Destination
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.host.DuskNavHost
import com.lzq.dusk.navigation.host.rememberDuskNavController
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** 二级列表路由携带显式查询与可共享的路线封面。 */
@Serializable
data class FeedDestination(val key: PageKey, val title: String, val cover: String = "")

/** 阅读路由保留教程同页文章以支持相邻篇切换。 */
@Serializable
data class ReaderDestination(val article: Article, val siblings: List<Article> = emptyList())

/** 页面只发送导航意图，避免组件持有导航控制器。 */
class WanNavigator(val feed: (FeedDestination) -> Unit, val article: (ReaderDestination) -> Unit, val route: (String) -> Unit, val login: () -> Unit)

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
    val nav = rememberDuskNavController(MainRoute)
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pendingEffects by model.pendingEffects.collectAsStateWithLifecycle()
    var login by rememberSaveable { mutableStateOf(false) }
    val state by model.state.collectAsStateWithLifecycle()
    val navigator = remember(nav) {
        WanNavigator(
            feed = { nav.navigate(FeedRoute(WanRoutes.encodeFeed(it))) },
            article = { model.storage.rememberArticle(it.article); nav.navigate(ReaderRoute(WanRoutes.encodeReader(it))) },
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
            login = { login = true },
        )
    }
    LaunchedEffect(pendingEffects) {
        pendingEffects.filter { it.effect == WanEffect.Login }.forEach { login = true; model.acknowledgeEffect(it.id) }
    }
    val notice = pendingEffects.lastOrNull { (it.effect as? WanEffect.Notice)?.undo == null && it.effect is WanEffect.Notice }
        ?: pendingEffects.firstOrNull { (it.effect as? WanEffect.Notice)?.undo != null }
    // 失败提示打断可撤销提示时先收起后者但不确认，提示关闭后撤销入口还能回来。
    var currentUndo by remember { mutableStateOf<Long?>(null) }
    val interruptedUndo = remember { mutableSetOf<Long>() }
    LaunchedEffect(notice?.id) {
        notice?.let { pending ->
            val effect = pending.effect as WanEffect.Notice
            pendingEffects.filter { it.id < pending.id && (it.effect as? WanEffect.Notice)?.let { value -> value.undo == null } == true }.forEach { model.acknowledgeEffect(it.id) }
            // 无撤销动作的提示走 2.0 全局门面；若正在展示可撤销提示，先收起它再由宿主提示承接，关闭后撤销入口恢复。
            if (effect.undo == null) {
                val activeUndo = currentUndo
                if (activeUndo != null) {
                    interruptedUndo += activeUndo
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(effect.text, withDismissAction = true, duration = SnackbarDuration.Indefinite)
                } else {
                    Dusk.snackbar(effect.text)
                }
                model.acknowledgeEffect(pending.id)
                return@let
            }
            // 协程取消不会确认被打断或重建中的事件。
            val result = coroutineScope {
                var remaining = 10000L
                val timer = launch {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        val started = SystemClock.elapsedRealtime()
                        try {
                            delay(remaining)
                            snackbar.currentSnackbarData?.dismiss()
                        } finally {
                            remaining = (remaining - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0)
                        }
                    }
                }
                currentUndo = pending.id
                try {
                    snackbar.showSnackbar(effect.text, "撤销", withDismissAction = true, duration = SnackbarDuration.Indefinite)
                } finally {
                    timer.cancel()
                }
            }
            currentUndo = null
            if (result == SnackbarResult.ActionPerformed) effect.undo?.let(model::undo)
            if (!interruptedUndo.remove(pending.id)) model.acknowledgeEffect(pending.id)
        }
    }
    // 导航宿主在组合期挂载控制器，等首帧后再把深链交给统一入口，避免 DeepLinkUnattached。
    LaunchedEffect(nav, deepLink) {
        val uri = deepLink ?: return@LaunchedEffect
        repeat(3) {
            if (DuskNavigation.handleDeepLink(uri)) {
                onDeepLinkHandled()
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }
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
                    entry<MainRoute>(metadata = if (nav.current is MainRoute) emptyMap() else ListDetailSceneStrategy.listPane(sceneKey = READER_SCENE)) {
                        CompositionLocalProvider(LocalShared provides shared) {
                            // 路由详情同屏时，一级列表只占一个窄栏，不能沿用整个窗口的宽屏导航侧栏。
                            RootScreen(model, if (nav.current is MainRoute) width else WindowWidthSizeClass.Compact, navigator)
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
                    entry<ReaderRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { route ->
                        val value = remember(route) { WanRoutes.decodeReader(route.value) }
                        if (value != null) ReaderScreenV2(model, value, { nav.pop() }, navigator)
                    }
                    entry<ArticleRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = READER_SCENE)) { route ->
                        ArticleRouteScreen(model, route.id, { nav.pop() }, navigator)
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
                    entry<DebugPanelRoute> { SecondaryPage("调试面板", { nav.pop() }) { DuskDebugPanel(Modifier.fillMaxSize()) } }
                    entry<CameraLabRoute> { SecondaryPage("相机实验室", { nav.pop() }) { CameraLabScreen() } }
                    entry<GalleryRoute> { GalleryScreen({ nav.pop() }) }
                    entry<DuskH5Route> { route -> DuskH5Destination(route, nav) }
                }
            }
        }
    }
    if (login) LoginSheet(model, { login = false })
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
fun RootScreen(model: WanViewModel, width: WindowWidthSizeClass, navigator: WanNavigator, modifier: Modifier = Modifier) {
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
    var pane by rememberSaveable { mutableStateOf("") }
    val localNavigator = remember(navigator, expanded, selected) {
        WanNavigator(navigator.feed, { if (expanded && selected in 1..3) { model.storage.rememberArticle(it.article); pane = WanRoutes.encodeReader(it) } else navigator.article(it) }, navigator.route, navigator.login)
    }
    fun select(index: Int) {
        focus.clearFocus(); keyboard?.hide()
        if (selected == index) {
            tick++
            scope.launch { if(reduced) scroll.state.heightOffset=0f else animate(scroll.state.heightOffset, 0f) { value, _ -> scroll.state.heightOffset = value } }
        } else {
            selected = index; pane = ""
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
                }, modifier=Modifier.padding(horizontal=12.dp,vertical=6.dp).duskGlass(),colors=TopAppBarDefaults.largeTopAppBarColors(containerColor=Color.Transparent,scrolledContainerColor=Color.Transparent,titleContentColor=glassColors.content,navigationIconContentColor=glassColors.content,actionIconContentColor=glassColors.content),expandedHeight = 112.dp * LocalDensity.current.fontScale.coerceAtLeast(1f), scrollBehavior = scroll, windowInsets = WindowInsets(0))
            AdaptiveSplit(expanded && selected in 1..3, modifier = Modifier.weight(1f), list = {
                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(selected, transitionSpec = { if(reduced) EnterTransition.None togetherWith ExitTransition.None else fadeIn() togetherWith fadeOut() }, label = "一级页切换") { page ->
                        holder.SaveableStateProvider(page) {
                            when (page) {
                                in 0..3 -> DiscoveryScreen(model, page, localNavigator, tick, { current = it }, catalogFiltering)
                                else -> ProfileNavigation(model, localNavigator, scrollTick = tick)
                            }
                        }
                    }
                }
            }, detail = {
                Surface(Modifier.fillMaxSize().padding(12.dp).testTag(WanTestTags.WIDE), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                    val reading = WanRoutes.decodeReader(pane)
                    if (reading != null) ReaderScreenV2(model, reading, { pane = "" }, navigator)
                    else Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { Icon(Icons.Rounded.AutoStories, null); Text("选一篇，开始阅读", style = MaterialTheme.typography.headlineSmall); Text("让每一次探索都有所收获", color = MaterialTheme.colorScheme.onSurfaceVariant) }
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

/** 通用列表保留分页、刷新、取消、重试和稳定条目身份。 */
@Composable
fun FeedScreen(model: WanViewModel, key: PageKey, navigator: WanNavigator, modifier: Modifier = Modifier, scrollTick: Int = 0, cover: String = "", onActive: (PageKey) -> Unit = {}, filter: String = "", onScrolling: (Boolean) -> Unit = {}, onEmpty: (() -> Unit)? = null) {
    val reduced=duskReducedMotion()
    val all by model.state.collectAsStateWithLifecycle()
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val user by model.storage.user.collectAsStateWithLifecycle()
    val page = all.pages[key] ?: FeedState(loading = true)
    val pageItems = page.items
    val isRefreshing = page.loading
    val isAppending = page.appending
    val isOver = page.over
    val pageError = page.error
    val canAppend = pageItems.isNotEmpty() && !isRefreshing && !isAppending && pageError == null && !isOver
    val list = rememberLazyListState()
    val searchableItems = remember(pageItems) { pageItems.map { it to plainText(it.toString()) } }
    val visibleItems = remember(searchableItems, filter) { searchableItems.filter { filter.isBlank() || it.second.contains(filter, true) }.map { it.first } }
    val siblings = remember(pageItems, key.order) { if (key.order == 1) pageItems.map(model.client::article) else emptyList() }
    val empty = emptyContent(key.feed, filter.isNotBlank())
    var share by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var fab by remember { mutableStateOf(false) }
    var comment by remember { mutableIntStateOf(0) }
    // 表单绑定打开时的账号与会话，登录后续接的新表单仍属于新会话。
    LaunchedEffect(all.session, user.id) { if (share != (all.session to user.id)) share = null; fab = false }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { onScrolling(it); if (it) fab = false } }
    LaunchedEffect(key, if (key.feed.requiresLogin) all.session else 0L, if (key.feed.requiresLogin) user.id else 0) { onActive(key); model.enter(key) }
    LaunchedEffect(key, all.session) { if (!key.feed.requiresLogin && model.needsEnter(key)) model.enter(key) }
    LaunchedEffect(scrollTick) { if (scrollTick > 0) {if(reduced) list.scrollToItem(0) else list.animateScrollToItem(0)} }
    LaunchedEffect(key, pageItems.size, isOver, isRefreshing, isAppending, pageError, canAppend) {
        snapshotFlow {
            val layout = list.layoutInfo
            list.isScrollInProgress && layout.visibleItemsInfo.isNotEmpty() && layout.totalItemsCount > 0 && (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - 3
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && canAppend) model.append(key)
        }
    }
    if (key.feed.requiresLogin && (user.id == 0 || all.loggingOut)) {
        Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("登录后可用", style = MaterialTheme.typography.titleMedium)
            Text("登录后查看并管理你的内容。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(navigator.login, enabled = !all.loggingOut) { Text("去登录") }
        }
        return
    }
    PullToRefreshBox(isRefreshing && pageItems.isNotEmpty(), { model.refresh(key) }, modifier.fillMaxSize().testTag("feed-page-" + key.taskKey)) {
        LazyColumn(Modifier.fillMaxSize().testTag(WanTestTags.LIST), state = list, contentPadding = PaddingValues(horizontal=DuskDensity.page,vertical=20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (key.feed == Feed.HOME) item("home-header") { HomeHeader(model, navigator) }
            if (cover.isNotBlank() && !settings.noImages) item("route-cover") { RouteCover(cover, Modifier.fillMaxWidth().height(160.dp)) }
            if (visibleItems.isEmpty()) item("status") {
                val emptyClick = { if (onEmpty != null) onEmpty() else if (empty.goHome) navigator.route("home") else model.retry(key) }
                FeedStatus(page, { model.retry(key) }, { model.cancel(key) }, empty = empty, emptyAction = emptyClick)
            }
            if (pageItems.isNotEmpty() && pageError != null) item("error") { FeedStatus(page, { model.retry(key) }, { model.cancel(key) }) }
            items(visibleItems, key = ::rowIdentity) { row ->
                val article = remember(row, key.feed) { if (key.feed == Feed.COLLECTIONS) model.client.collectionArticle(row) else model.client.article(row) }
                ManagedEntry(model, key, row, navigator) {
                    if (article.link.isNotBlank() && article.title.isNotBlank() && key.feed !in setOf(Feed.FRIENDS, Feed.TOOLS, Feed.USER_TOOLS)) {
                        ArticleCard(article, { navigator.article(ReaderDestination(article, siblings)) }, { model.favorite(article) }, if(reduced) Modifier else Modifier.animateItem(), selected = model.isFavorite(article), noImages = settings.noImages,
                            onComment = if (key.feed == Feed.QA) {
                                { comment = article.id }
                            } else {
                                null
                            },
                            onProject = if (article.projectLink.isNotBlank()) {
                                { navigator.article(ReaderDestination(Article.linkEntry(article.title, article.projectLink, article.author))) }
                            } else {
                                null
                            },
                            onCategory = { navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, id = article.chapterId), article.category)) },
                            onAuthor = { navigator.feed(FeedDestination(if (article.userId > 0) PageKey(Feed.SHARES, id = article.userId) else PageKey(Feed.ARTICLES, query = article.author), article.author.ifBlank { article.shareUser })) })
                    } else {
                        AccountRow(model, key, row, navigator, if(reduced) Modifier else Modifier.animateItem())
                    }
                }
            }
            if (pageItems.isNotEmpty()) item("more") {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    when {
                        isAppending -> CircularWavyProgressIndicator()
                        isOver -> Text("已经读到这里了", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> TextButton({ if (page.retryAppend) model.retry(key) else model.append(key) }, Modifier.testTag(WanTestTags.MORE)) { Text(if (page.retryAppend) "重试加载" else "继续加载") }
                    }
                }
            }
            if (key.feed == Feed.HOME && pageItems.isNotEmpty()) item("home-footer") { HomeFooter(model, navigator) }
        }
        if (key.feed == Feed.SQUARE) FloatingActionButtonMenu(fab, button = { ToggleFloatingActionButton(fab, { fab = it }, Modifier.testTag("square-fab")) { Icon(if (fab) Icons.Rounded.Close else Icons.Rounded.Add, "分享菜单") } }, modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp)) {
            FloatingActionButtonMenuItem({ fab = false; model.authenticated { share = model.state.value.session to model.storage.user.value.id } }, text = { Text("分享文章") }, icon = { Icon(Icons.Rounded.Edit, null) })
            FloatingActionButtonMenuItem({ fab = false; model.authenticated { navigator.feed(FeedDestination(PageKey(Feed.SHARES, id = model.storage.user.value.id), "我的分享")) } }, text = { Text("我的分享") }, icon = { Icon(Icons.Rounded.Person, null) })
        }
    }
    if (share != null) MutationSheet(model, Feed.SHARES, dismiss = { share = null }, saved = { model.refresh(key) })
    if (comment > 0) ModalBottomSheet({ comment = 0 }) { Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) { Text("问答评论", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge); FeedScreen(model, PageKey(Feed.COMMENTS, id = comment), navigator) } }
}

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
