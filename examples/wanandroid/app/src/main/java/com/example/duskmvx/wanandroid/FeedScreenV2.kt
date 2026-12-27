@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 20:40
 * @version 2.5.0
 * @description: 用 dusk-ui 重写的通用列表页
 *
 * 下拉刷新、四态、加载件与操作按钮来自组件库。旧入口委托到这里，评论弹层复用列表内容。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.component.scaffold.DuskPullRefresh
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.duskReducedMotion
import kotlinx.coroutines.flow.distinctUntilChanged

/** 列表页四态：文案与测试标签与 2.4.0 完全一致，只把呈现换成 dusk-ui 组件。 */
@Composable
internal fun DuskFeedStatus(
    state: FeedState,
    retry: () -> Unit,
    cancel: () -> Unit,
    modifier: Modifier = Modifier,
    empty: EmptyContent,
    emptyAction: () -> Unit,
) {
    val reduced=duskReducedMotion()
    val phase = when {
        state.loading -> "loading"
        state.error != null -> "error"
        state.cancelled -> "cancelled"
        else -> "empty"
    }
    AnimatedContent(
        phase,
        modifier.fillMaxWidth(),
        transitionSpec = { if(reduced) EnterTransition.None togetherWith ExitTransition.None else (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
        label = "页面四态",
    ) { value ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (value) {
                "loading" -> {
                    DuskLoading(text = "正在寻找值得读的内容")
                    DuskButton("取消请求", cancel, variant = DuskButtonVariant.TEXT, modifier = Modifier.testTag(WanTestTags.CANCEL))
                }
                "error" -> {
                    DuskErrorState("稍等一下，再试一次", description = state.error?.message.orEmpty())
                    DuskButton("重新加载", retry, modifier = Modifier.testTag(WanTestTags.RETRY))
                }
                "cancelled" -> {
                    DuskEmptyState("请求已取消", description = "下拉刷新或点击按钮重新加载")
                    DuskButton("重新加载", retry, modifier = Modifier.testTag(WanTestTags.RETRY))
                }
                else -> {
                    DuskEmptyState(empty.title, description = empty.description)
                    DuskButton(empty.action, emptyAction, modifier = Modifier.testTag(WanTestTags.RETRY))
                }
            }
        }
    }
}

/** 通用列表保留分页、刷新、取消、重试和稳定条目身份。 */
@Composable
fun FeedScreenV2(model: WanViewModel, key: PageKey, navigator: WanNavigator, modifier: Modifier = Modifier, scrollTick: Int = 0, cover: String = "", onActive: (PageKey) -> Unit = {}, filter: String = "", onScrolling: (Boolean) -> Unit = {}, onEmpty: (() -> Unit)? = null) {
    var comment by remember(key) { mutableIntStateOf(0) }
    FeedListContent(model, key, navigator, modifier, scrollTick, cover, onActive, filter, onScrolling, onEmpty) {
        comment = it
    }
    if (key.feed == Feed.QA && comment > 0) {
        ModalBottomSheet({ comment = 0 }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
                Text("问答评论", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                FeedListContent(model, PageKey(Feed.COMMENTS, id = comment), navigator)
            }
        }
    }
}

@Composable
private fun FeedListContent(
    model: WanViewModel,
    key: PageKey,
    navigator: WanNavigator,
    modifier: Modifier = Modifier,
    scrollTick: Int = 0,
    cover: String = "",
    onActive: (PageKey) -> Unit = {},
    filter: String = "",
    onScrolling: (Boolean) -> Unit = {},
    onEmpty: (() -> Unit)? = null,
    onComment: ((Int) -> Unit)? = null,
) {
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
    val empty = emptyContent(key.feed, filter.isNotBlank())
    var share by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var fab by remember { mutableStateOf(false) }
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
        DuskEmptyState(
            "登录后可用",
            description = "登录后查看并管理你的内容。",
            actionText = "去登录",
            onActionClick = { if (!all.loggingOut) navigator.login() },
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    DuskPullRefresh(isRefreshing && pageItems.isNotEmpty(), { model.refresh(key) }, modifier.fillMaxSize().testTag("feed-page-" + key.taskKey)) {
        LazyColumn(Modifier.fillMaxSize().testTag(WanTestTags.LIST), state = list, contentPadding = PaddingValues(horizontal=DuskDensity.page,vertical=20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (key.feed == Feed.HOME) item("home-header") { HomeHeader(model, navigator) }
            if (cover.isNotBlank() && !settings.noImages) item("route-cover") { RouteCover(cover, Modifier.fillMaxWidth().height(160.dp)) }
            if (visibleItems.isEmpty()) item("status") {
                val emptyClick = { if (onEmpty != null) onEmpty() else if (empty.goHome) navigator.route("home") else model.retry(key) }
                DuskFeedStatus(page, { model.retry(key) }, { model.cancel(key) }, empty = empty, emptyAction = emptyClick)
            }
            if (pageItems.isNotEmpty() && pageError != null) item("error") { DuskFeedStatus(page, { model.retry(key) }, { model.cancel(key) }, empty = empty, emptyAction = { model.retry(key) }) }
            items(visibleItems, key = ::rowIdentity) { row ->
                val article = row as? Article
                ManagedEntry(model, key, row, navigator) {
                    if (article != null && article.link.isNotBlank() && article.title.isNotBlank()) {
                        ArticleCard(article, { navigator.openReader(article, key) }, { model.favorite(article) }, if(reduced) Modifier else Modifier.animateItem(), selected = model.isFavorite(article), noImages = settings.noImages,
                            onComment = onComment?.takeIf { key.feed == Feed.QA }?.let { open -> { open(article.id) } },
                            onProject = if (article.projectLink.isNotBlank()) {
                                { navigator.openReader(Article.linkEntry(article.title, article.projectLink, article.author), key) }
                            } else {
                                null
                            },
                            onCategory = { navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, id = article.chapterId), article.category.ifBlank { article.chapterName })) },
                            onAuthor = { navigator.feed(FeedDestination(if (article.userId > 0) PageKey(Feed.SHARES, id = article.userId) else PageKey(Feed.ARTICLES, query = article.author), article.author.ifBlank { article.shareUser })) })
                    } else {
                        AccountRow(model, key, row, navigator, if(reduced) Modifier else Modifier.animateItem())
                    }
                }
            }
            if (pageItems.isNotEmpty()) item("more") {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    when {
                        isAppending -> DuskLoading()
                        isOver -> Text("已经读到这里了", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> DuskButton(if (page.retryAppend) "重试加载" else "继续加载", { if (page.retryAppend) model.retry(key) else model.append(key) }, variant = DuskButtonVariant.TEXT, modifier = Modifier.testTag(WanTestTags.MORE))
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
}
