@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.example.duskmvx.wanandroid

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.crossfade
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.core.plugin.builtin.DuskLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.input.DuskSearchBar
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.duskReducedMotion

/** 四个内容域共用可滑动子页；每个子页保存独立列表状态。 */
@Composable
fun DiscoveryScreen(model: WanViewModel, section: Int, navigator: WanNavigator, scrollTick: Int, onActive: (PageKey)->Unit, catalogFiltering: Boolean = false) {
    val all by model.state.collectAsStateWithLifecycle()
    val wxKey=PageKey(Feed.WX_CHAPTERS)
    LaunchedEffect(section) {if(section==2) model.enter(wxKey)}
    LaunchedEffect(section,all.session) {if(section==2 && model.state.value.pages[wxKey]==null)model.enter(wxKey)}
    val wx=all.pages[wxKey]
    val tabs=remember(section,wx?.items){when(section) {
        0->listOf(Feed.HOME,Feed.QA,Feed.SQUARE,Feed.LATEST).map {it.title to PageKey(it)}
        1->listOf(Feed.TREE,Feed.PROJECT_TREE,Feed.TUTORIALS,Feed.HARMONY,Feed.COLUMNS,Feed.ROUTES).map {it.title to PageKey(it)}
        2->wx?.items.orEmpty().filterIsInstance<WxChapter>().map { plainText(it.name) to PageKey(Feed.WX,id=it.id) }
        else->listOf(Feed.NAV,Feed.FRIENDS,Feed.TOOLS,Feed.MAVEN).map {it.title to PageKey(it)}
    }}
    if(tabs.isEmpty()) {FeedStatus(wx?:FeedState(loading=true),{model.refresh(wxKey)},{model.cancel(wxKey)},empty=emptyContent(Feed.WX_CHAPTERS));return}
    val pager=rememberPagerState {tabs.size}
    val scope=rememberCoroutineScope()
    val reduced=duskReducedMotion()
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(pager.currentPage,edgePadding=DuskDensity.page,containerColor=MaterialTheme.colorScheme.background) {tabs.forEachIndexed {index,(title,_) ->
            Tab(pager.currentPage==index,{scope.launch{if(reduced) pager.scrollToPage(index) else pager.animateScrollToPage(index)}},text={Text(title)},modifier=Modifier.heightIn(min=DuskDensity.touch).testTag(WanTestTags.TAB+section+"-"+index))
        }}
        HorizontalPager(pager,Modifier.weight(1f),key={tabs[it].second.taskKey}) {index ->
            val key=tabs[index].second
            LaunchedEffect(pager.currentPage) {if(pager.currentPage==index) onActive(key)}
            when(key.feed) {
                Feed.PROJECT_TREE->ProjectScreen(model,navigator,scrollTick,onActive)
                Feed.TREE,Feed.MAVEN->FilteredCatalog(model,key,navigator,scrollTick,catalogFiltering)
                else->FeedScreenV2(model,key,navigator,scrollTick=scrollTick)
            }
        }
    }
}

/** 推荐区独立请求轮播、置顶、热词与热门问答。 */
@Composable
fun HomeHeader(model: WanViewModel, navigator: WanNavigator) {
    val state by model.state.collectAsStateWithLifecycle()
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    val reduced=duskReducedMotion()
    LaunchedEffect(Unit) {model.homeExtras()}
    Column(verticalArrangement=Arrangement.spacedBy(20.dp)) {
        WanPageHeading("今天，读点好内容","从技术到灵感，把值得读的留给自己。")
        if(state.banners.isNotEmpty()) {
            val carousel=rememberCarouselState {state.banners.size}
            val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
            LaunchedEffect(carousel,lifecycle,reduced) {if(!reduced) while(true) {delay(4000);if(!carousel.isScrollInProgress && lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) carousel.animateScrollToItem((carousel.currentItem+1)%state.banners.size)}}
            HorizontalCenteredHeroCarousel(carousel,Modifier.fillMaxWidth().height(188.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).testTag("banner"),itemSpacing=12.dp) {index->
                val banner=state.banners[index]
                var failed by remember(banner.imagePath) {mutableStateOf(false)}
                var loaded by remember(banner.imagePath) {mutableStateOf(false)}
                var attempt by remember(banner.imagePath) {mutableIntStateOf(0)}
                var retryPending by remember(banner.imagePath) {mutableStateOf(false)}
                Card(onClick={navigator.article(ReaderDestination(banner.readerArticle()))},modifier=Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.large),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
                    Box(Modifier.fillMaxSize()) {
                        if(!settings.noImages && banner.imagePath.isNotBlank()) {
                            // 轮播同时显示多张图片，使用软件位图降低并行硬件分配的驻留峰值。
                            key(attempt) {
                                val context=LocalContext.current
                                // 显式重试跳过损坏响应的磁盘读取；请求结束后恢复普通加载语义。
                                val request=remember(context,banner.imagePath,reduced) {
                                    coil3.request.ImageRequest.Builder(context).data(banner.imagePath).crossfade(!reduced).allowHardware(false)
                                        .apply {if(retryPending) diskCachePolicy(CachePolicy.WRITE_ONLY)}.build()
                                }
                                AsyncImage(request,null,Modifier.fillMaxSize().testTag(if(loaded) "banner-image-loaded-"+banner.id else "banner-image-loading-"+banner.id),contentScale=ContentScale.Crop,
                                onSuccess={loaded=true;failed=false;retryPending=false;DuskLog.i("轮播图片加载成功："+banner.imagePath+"；来源："+it.result.dataSource)},
                                onError={failed=true;DuskLog.e("轮播图片加载失败："+banner.imagePath+"；原因："+it.result.throwable.javaClass.simpleName)})}
                            if(!loaded && !failed && index==carousel.currentItem) CircularWavyProgressIndicator(Modifier.align(androidx.compose.ui.Alignment.Center))
                            if(failed && index==carousel.currentItem) TextButton({retryPending=true;attempt++;failed=false},Modifier.align(androidx.compose.ui.Alignment.Center)){Text("图片未加载，点此重试")}
                        }
                        if(index==carousel.currentItem) {
                            val shade=MaterialTheme.colorScheme.inverseSurface
                            val title=remember(banner.title){plainText(banner.title)}
                            Box(Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(shade.copy(alpha=0f),shade.copy(alpha=0.96f)))).padding(start=16.dp,end=16.dp,top=28.dp,bottom=14.dp)) {Text(title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.inverseOnSurface,maxLines=2)}
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                state.banners.forEachIndexed {index,_->Box(Modifier.padding(3.dp).size(if(index==carousel.currentItem)8.dp else 6.dp).clip(MaterialTheme.shapes.extraLarge).background(if(index==carousel.currentItem)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))}
                Text("${carousel.currentItem+1} / ${state.banners.size}",Modifier.padding(start=8.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if(settings.showTop && state.top.isNotEmpty()) ExpandGroup("置顶 · "+state.top.size+" 篇") {state.top.forEach {article->ArticleCard(article,{navigator.article(ReaderDestination(article))},{model.favorite(article)},selected=model.isFavorite(article),noImages=settings.noImages,pinned=true)}}
    }
}

/** 推荐列表末尾保留发现入口，避免分组挤占首屏。 */
@Composable
fun HomeFooter(model: WanViewModel, navigator: WanNavigator) {
    val state by model.state.collectAsStateWithLifecycle()
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        ExpandGroup("热门板块") {
            val titles=remember(state.popular){state.popular.map{it to plainText(it.title)}}
            titles.forEach {(article,title)->TextButton({navigator.article(ReaderDestination(article))}){Text(title)}}
            ChipFlow(listOf("问答" to {navigator.feed(FeedDestination(PageKey(Feed.QA),"问答"))},"专栏" to {navigator.feed(FeedDestination(PageKey(Feed.COLUMNS),"专栏"))},"路线" to {navigator.feed(FeedDestination(PageKey(Feed.ROUTES),"路线"))}))
        }
        Text("探索",style=MaterialTheme.typography.titleMedium)
        ChipFlow(listOf("教程" to {navigator.feed(FeedDestination(PageKey(Feed.TUTORIALS),"教程"))},"鸿蒙" to {navigator.feed(FeedDestination(PageKey(Feed.HARMONY),"鸿蒙"))},"公众号" to {navigator.feed(FeedDestination(PageKey(Feed.WX_CHAPTERS),"公众号"))},"导航" to {navigator.feed(FeedDestination(PageKey(Feed.NAV),"导航"))}))
    }
}

/** 体系与构件包名使用本地过滤，不覆盖服务端分页查询。 */
@Composable
fun FilteredCatalog(model: WanViewModel, key: PageKey, navigator: WanNavigator, scrollTick: Int, expanded: Boolean = false) {
    var filter by rememberSaveable(key.taskKey) {mutableStateOf("")}
    val visible=key.feed!=Feed.TREE || expanded
    LaunchedEffect(visible){if(!visible)filter=""}
    val reduced=duskReducedMotion()
    Column {AnimatedVisibility(visible,enter=if(reduced) EnterTransition.None else fadeIn(),exit=if(reduced) ExitTransition.None else fadeOut()){DuskTextField(filter,{filter=it},label=if(key.feed==Feed.TREE) "筛选体系章节" else "筛选构件分组",singleLine=true,modifier=Modifier.fillMaxWidth().padding(horizontal=DuskDensity.page,vertical=12.dp).testTag("catalog-filter"))};FeedScreenV2(model,key,navigator,Modifier.weight(1f),scrollTick=scrollTick,filter=filter,onEmpty={filter=""})}
}

/** 项目分类直接切换文章列表，选中状态跨旋转保留。 */
@Composable
fun ProjectScreen(model: WanViewModel, navigator: WanNavigator, tick: Int, active: (PageKey)->Unit) {
    val key=PageKey(Feed.PROJECT_TREE)
    val state by model.state.collectAsStateWithLifecycle()
    val page=state.pages[key]?:FeedState(loading=true)
    var id by rememberSaveable {mutableIntStateOf(0)}
    LaunchedEffect(Unit){model.enter(key)}
    LaunchedEffect(key,state.session){if(model.state.value.pages[key]==null)model.enter(key)}
    val chapters = remember(page.items) { page.items.filterIsInstance<Chapter>() }
    if(chapters.isEmpty()) {FeedStatus(page,{model.refresh(key)},{model.cancel(key)},empty=emptyContent(Feed.PROJECT_TREE));return}
    val selected=id.takeIf {value->chapters.any{it.id==value}}?:chapters.first().id
    val categories=remember(page.items){chapters.map{it to plainText(it.name)}}
    Column {LazyRow(contentPadding=PaddingValues(horizontal=DuskDensity.page),horizontalArrangement=Arrangement.spacedBy(8.dp)) {items(categories){(row,title)->FilterChip(selected==row.id,{id=row.id},label={Text(title)},modifier=Modifier.heightIn(min=DuskDensity.touch))}};FeedScreenV2(model,PageKey(Feed.PROJECTS,id=selected),navigator,Modifier.weight(1f),scrollTick=tick,onActive=active)}
}

/** 全屏搜索保存历史，公众号内搜索使用该公众号自己的接口。 */
@Composable
fun SearchScreen(model: WanViewModel, navigator: WanNavigator, back: ()->Unit, wx: Int = 0) {
    var query by rememberSaveable {mutableStateOf("")}
    var submitted by rememberSaveable {mutableStateOf("")}
    var revision by remember {mutableIntStateOf(0)}
    val state by model.state.collectAsStateWithLifecycle()
    val keyboard=LocalSoftwareKeyboardController.current
    val focus=LocalFocusManager.current
    fun submit(value:String) {val text=value.trim();if(text.isNotEmpty()){query=text;submitted=text;model.storage.rememberSearch(text);revision++;model.refresh(PageKey(if(wx>0) Feed.WX else Feed.SEARCH,id=wx,query=text));focus.clearFocus();keyboard?.hide()}}
    LaunchedEffect(Unit){model.hotkeys()}
    Column(Modifier.fillMaxSize()) {
        SecondaryPage("搜索",back,actions={DuskIconButton(Icons.Rounded.Search,"搜索",{submit(query)},Modifier.testTag(WanTestTags.SEARCH_SUBMIT))}) {
        DuskSearchBar(query,{query=it},{submit(query)},Modifier.fillMaxWidth().padding(horizontal=DuskDensity.page,vertical=12.dp).testTag(WanTestTags.SEARCH_INPUT),placeholder=if(wx>0) "搜索当前公众号" else "搜索文章、作者与灵感",clearContentDescription="清空搜索",onClear={query=""})
        if(submitted.isNotEmpty()) FeedScreenV2(model,PageKey(if(wx>0) Feed.WX else Feed.SEARCH,id=wx,query=submitted),navigator,Modifier.weight(1f),onEmpty={submitted=""})
        else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(DuskDensity.page),verticalArrangement=Arrangement.spacedBy(20.dp)) {
            item {WanPageHeading("发现下一篇好文章","从一个关键词，开始新的探索。")}
            item {Text("热门搜索",style=MaterialTheme.typography.titleMedium);ChipFlow(state.hotkeys.map{it.name to {submit(it.name)}})}
            item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text("最近搜索",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);TextButton({model.storage.clearSearches();revision++}){Text("清空")}}}
            items(model.storage.searches().also{revision},key={it}) {text->Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){TextButton({submit(text)},Modifier.weight(1f)){Text(text,Modifier.fillMaxWidth())};IconButton({model.storage.removeSearch(text);revision++}){Icon(Icons.Rounded.Close,"删除搜索 $text")}}}
        }
        }
    }
}

/** 不同目录类型保留其真实操作，站外链接有复制与浏览器入口。 */
@Composable
fun CatalogRow(model: WanViewModel, key: PageKey, row: FeedRow, navigator: WanNavigator, modifier: Modifier = Modifier) {
    val context=LocalContext.current
    val settings by model.storage.settings.collectAsStateWithLifecycle()
    fun open(id: Int, name: String, order: Int = 0, cover: String = "") {
        navigator.feed(FeedDestination(PageKey(Feed.ARTICLES, id = id, order = order), name, cover))
    }
    when (row) {
        is Chapter if key.feed == Feed.TREE -> ExpandGroup(plainText(row.name), modifier) {
            ChipFlow(row.children.map { child ->
                val title = plainText(child.name)
                title to { open(child.id, title) }
            })
        }
        is Chapter -> {
            val cover = row.cover.orEmpty()
            val name = plainText(row.name)
            val description = plainText(row.desc.orEmpty().ifBlank { row.lisense.orEmpty() })
            Column(modifier) {
                if (cover.isNotBlank() && !settings.noImages) RouteCover(cover, Modifier.fillMaxWidth().height(144.dp))
                MenuRow(name, description, {
                    open(row.subChapterId.takeIf { it > 0 } ?: row.id, name, if (key.feed == Feed.TUTORIALS) 1 else 0, cover)
                })
            }
        }
        is NaviGroup -> ExpandGroup(plainText(row.name), modifier) {
            ChipFlow(row.articles.map { article -> plainText(article.title) to { navigator.article(ReaderDestination(article)) } })
        }
        is HarmonySection -> ExpandGroup(row.name, modifier) {
            val name = plainText(row.chapter.name.ifBlank { row.name })
            row.chapter.articleList.orEmpty().forEach { article ->
                MenuRow(plainText(article.title), "", { navigator.article(ReaderDestination(article)) })
            }
            TextButton({ open(row.chapter.id, name) }) { Text("更多$name") }
        }
        is Friend, is Tool -> {
            val site = when (row) {
                is Friend -> Tool(row.id, row.name, row.link, row.icon, row.desc.orEmpty().ifBlank { row.category })
                else -> row as Tool
            }
            Column(modifier) {
                MenuRow(plainText(site.name), plainText(site.desc.orEmpty()), { openBrowser(context, site.link, model) }, leading = {
                    if (!settings.noImages && !site.icon.isNullOrBlank()) AsyncImage(site.icon, null, Modifier.size(32.dp))
                    else Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                })
                TextButton({ copyText(context, site.link); model.notice("链接已复制") }) { Text("复制链接") }
            }
        }
        is MavenPackage -> MenuRow(row.name, "查看构件与版本", {
            navigator.feed(FeedDestination(PageKey(Feed.MAVEN_SEARCH, query = row.name), row.name))
        }, modifier)
        is WxChapter -> MenuRow(plainText(row.name), "查看公众号文章", {
            navigator.feed(FeedDestination(PageKey(Feed.WX, id = row.id), plainText(row.name)))
        }, modifier)
        is MavenVersion -> {
            val coordinate = listOf(row.group, row.artifact, row.version).joinToString(":")
            MenuRow(coordinate, "点击复制依赖坐标", { copyText(context, coordinate); model.notice("依赖坐标已复制") }, modifier)
        }
        is Comment -> Column(modifier.padding(12.dp)) {
            Text(row.userName.orEmpty(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(plainText(row.content.orEmpty()))
            row.replyComments.orEmpty().forEach { reply ->
                Text(reply.userName.orEmpty() + "：" + plainText(reply.content.orEmpty()), Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        is Article -> MenuRow(plainText(row.title), plainText(row.desc), { open(row.id, row.title) }, modifier)
        else -> Unit
    }
}

/** 路线列表和详情头图共享相同的过渡身份。 */
@Composable
fun RouteCover(cover: String, modifier: Modifier = Modifier) {
    val shared=LocalShared.current;val transition=LocalTransition.current
    val target=if(shared!=null && transition!=null) with(shared){modifier.sharedElement(rememberSharedContentState("route:$cover"),transition)}else modifier
    AsyncImage(cover,null,target.clip(MaterialTheme.shapes.large).testTag("route-cover"),contentScale=ContentScale.Crop)
}

/** 外部浏览器异常只反馈给用户，不使页面崩溃。 */
fun openBrowser(context: Context, link: String, model: WanViewModel) {
    if(!safeWebUrl(link)){model.notice("链接格式无效");return}
    runCatching {CustomTabsIntent.Builder().build().launchUrl(context,Uri.parse(link))}.onFailure {model.notice("当前没有可用的浏览器")}
}
