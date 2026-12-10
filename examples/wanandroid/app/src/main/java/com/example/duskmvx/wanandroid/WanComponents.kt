@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dawn.page.*

/** 原始文本只在渲染边界去除网页标签，数据层仍保留服务端原文。 */
fun plainText(text: String): String = android.text.Html.fromHtml(text, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim()

/** 表面卡统一标题层级、摘要和可访问触控区域。 */
@Composable
fun ArticleCard(article: Article, onOpen: () -> Unit, onFavorite: () -> Unit, modifier: Modifier = Modifier,
    selected: Boolean = article.collect, noImages: Boolean = false, onCategory: () -> Unit = {}, onAuthor: () -> Unit = {}, onComment: (() -> Unit)? = null, onProject: (() -> Unit)? = null, pinned: Boolean = false) {
    val haptic=LocalHapticFeedback.current
    val context=androidx.compose.ui.platform.LocalContext.current
    val title=remember(article.title){plainText(article.title)}
    val description=remember(article.desc){plainText(article.desc)}
    val category=remember(article.superChapterName,article.category){plainText(article.superChapterName.ifBlank { "精选阅读" }+if(article.category.isNotBlank()) " / "+article.category else "")}
    var quick by remember {mutableStateOf(false)}
    val corner by animateDpAsState(if(selected) 14.dp else 28.dp, spring(dampingRatio=0.7f), label="收藏形状")
    Card(modifier=modifier.fillMaxWidth().testTag(WanTestTags.ARTICLE+article.id).combinedClickable(onClick=onOpen,onLongClick={quick=true}),
        shape=MaterialTheme.shapes.large, colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow)) {
        if(!noImages && article.envelopePic.isNotBlank()) AsyncImage(model=article.envelopePic,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxWidth().aspectRatio(2.1f))
        Column(Modifier.padding(start=16.dp,end=12.dp,top=12.dp,bottom=6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(pinned) Surface(shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.tertiaryContainer,modifier=Modifier.padding(end=8.dp)){Text("置顶",Modifier.padding(horizontal=6.dp,vertical=3.dp),color=MaterialTheme.colorScheme.onTertiaryContainer,style=MaterialTheme.typography.labelSmall)}
                if(article.fresh) Text("新",Modifier.padding(end=8.dp),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.labelMedium)
                TextButton(onClick=onCategory, contentPadding=PaddingValues(horizontal=0.dp),modifier=Modifier.weight(1f),enabled=article.chapterId>0) {
                    Text(category,Modifier.fillMaxWidth(),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                }
                Text(article.niceDate,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
            if(article.desc.isNotBlank()) Text(description,Modifier.padding(top=6.dp),style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=onAuthor,contentPadding=PaddingValues(0.dp),modifier=Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PersonOutline,null,Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    Text(article.author.ifBlank { article.shareUser }.ifBlank { "社区读者" },Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                }
                if(onComment!=null) IconButton(onClick=onComment) { Icon(Icons.Rounded.ChatBubbleOutline,"评论") }
                if(onProject!=null) IconButton(onClick=onProject) { Icon(Icons.Rounded.OpenInNew,"项目主页") }
                FilledIconToggleButton(checked=selected,onCheckedChange={ haptic.performHapticFeedback(HapticFeedbackType.ToggleOn); onFavorite() },shape=RoundedCornerShape(corner),modifier=Modifier.testTag(WanTestTags.FAVORITE+article.id)) {
                    Icon(if(selected) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,if(selected) "取消收藏" else "收藏文章")
                }
            }
        }
    }
    if(quick) ModalBottomSheet({quick=false}) {Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(title,style=MaterialTheme.typography.titleLarge)
        TextButton({quick=false;onFavorite()}){Text(if(selected)"取消收藏" else "收藏文章")}
        TextButton({quick=false;com.lzq.dawn.util.clipboard.ClipboardUtils.copyText(article.link)}){Text("复制链接")}
        TextButton({quick=false;runCatching{context.startActivity(com.lzq.dawn.util.components.intent.IntentUtils.getShareTextIntent(title+"\n"+article.link))}}){Text("分享文章")}
    }}
}

/** 分组收起状态可在重建后恢复，箭头与内容同步变化。 */
@Composable
fun ExpandGroup(title: String, modifier: Modifier = Modifier, subtitle: String = "", initiallyExpanded: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val displayTitle=remember(title){plainText(title)}
    val rotation by animateFloatAsState(if(expanded) 180f else 0f,label="分组箭头")
    Column(modifier.fillMaxWidth()) {
        Surface(onClick={expanded=!expanded},color=MaterialTheme.colorScheme.surfaceContainer,shape=MaterialTheme.shapes.large) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(displayTitle,style=MaterialTheme.typography.titleMedium); if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Icon(Icons.Rounded.KeyboardArrowDown,if(expanded) "收起" else "展开",Modifier.rotate(rotation))
            }
        }
        AnimatedVisibility(expanded,enter=expandVertically()+fadeIn(),exit=shrinkVertically()+fadeOut()) { Column(Modifier.padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content) }
    }
}

/** 列表状态切换保留轻微位移与淡入，错误始终提供恢复入口。 */
@Composable
fun FeedStatus(state: FeedState, retry: () -> Unit, cancel: () -> Unit, modifier: Modifier = Modifier, empty: EmptyContent = emptyContent(Feed.HOME), emptyAction: ()->Unit = retry) {
    val phase=when { state.loading -> "loading"; state.error!=null -> "error"; state.cancelled -> "cancelled"; else -> "empty" }
    AnimatedContent(phase,modifier.fillMaxWidth(),transitionSpec={ (fadeIn()+slideInVertically { it/12 }) togetherWith fadeOut() },label="页面四态") { value ->
        Column(Modifier.fillMaxWidth().padding(horizontal=28.dp,vertical=44.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(value=="loading") { CircularWavyProgressIndicator(); Text("正在寻找值得读的内容",style=MaterialTheme.typography.titleMedium); TextButton(cancel,modifier=Modifier.testTag(WanTestTags.CANCEL)) {Text("取消请求")} }
            else {
                Surface(shape=RoundedCornerShape(32.dp),color=MaterialTheme.colorScheme.secondaryContainer) { Icon(if(value=="error") Icons.Rounded.CloudOff else Icons.Rounded.AutoStories,null,Modifier.padding(24.dp).size(44.dp),tint=MaterialTheme.colorScheme.onSecondaryContainer) }
                Text(if(value=="error") "稍等一下，再试一次" else if(value=="cancelled")"请求已取消"else empty.title,style=MaterialTheme.typography.titleLarge)
                Text(if(value=="error") state.error?.message.orEmpty() else if(value=="cancelled")"下拉刷新或点击按钮重新加载"else empty.description,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(if(value=="error" || value=="cancelled")retry else emptyAction,modifier=Modifier.testTag(WanTestTags.RETRY)) {Text(if(value=="error" || value=="cancelled") "重新加载" else empty.action)}
            }
        }
    }
}

/** 从通用分页列表状态映射页面四态，复用于已迁移至分页控制器的列表页。 */
@Composable
fun FeedStatus(state: PageListState<*, *>, retry: () -> Unit, cancel: () -> Unit, modifier: Modifier = Modifier, empty: EmptyContent = emptyContent(Feed.HOME), emptyAction: () -> Unit = retry) {
    val rawError = (state.appendStatus as? PageLoadStatus.Error)?.cause ?: (state.refreshStatus as? PageLoadStatus.Error)?.cause
    val failure = when (rawError) {
        null -> null
        is WanFailure -> rawError
        else -> wanFailure(rawError)
    }
    val initialPending = !state.hasLoaded && state.items.isEmpty() && state.refreshStatus is PageLoadStatus.Idle && state.appendStatus is PageLoadStatus.Idle
    val mapped = FeedState(
        loading = state.isRefreshing || initialPending,
        error = failure,
        over = state.endReached,
        retryAppend = state.appendStatus is PageLoadStatus.Error,
        cancelled = state.refreshStatus is PageLoadStatus.Cancelled || state.appendStatus is PageLoadStatus.Cancelled,
    )
    FeedStatus(mapped, retry, cancel, modifier, empty, emptyAction)
}

/** 流式标签保留足够点击区域，窄屏自动换行。 */
@Composable
fun ChipFlow(items: List<Pair<String,()->Unit>>, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        items.forEach { (label,action) -> val text=remember(label){plainText(label)};SuggestionChip(action,label={ Text(text,maxLines=2,overflow=TextOverflow.Ellipsis) },modifier=Modifier.heightIn(min=48.dp)) }
    }
}

/** 个人入口与列表详情入口采用同一可访问行布局。 */
@Composable
fun MenuRow(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, leading: @Composable () -> Unit = {Icon(Icons.Rounded.AutoStories,null)}) {
    Surface(onClick=onClick,shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            leading(); Column(Modifier.weight(1f)) { Text(title,style=MaterialTheme.typography.titleMedium); if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }; Icon(Icons.AutoMirrored.Rounded.ArrowForward,null,Modifier.size(20.dp))
        }
    }
}
