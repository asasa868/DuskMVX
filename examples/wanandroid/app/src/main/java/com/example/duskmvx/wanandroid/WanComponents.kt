@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.telemetry.compose.duskExposure
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.token.DuskDensity
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.DuskMotion
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.duskGlassColors
import com.lzq.dusk.ui.token.duskReducedMotion

/** 标题与说明共享阅读节奏，并为读屏提供章节定位。 */
@Composable
internal fun WanPageHeading(title: String, description: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 导航玻璃只包裹操作栏，标题随字号和窄屏换行。 */
@Composable
internal fun WanNavigationBar(
    title: String,
    modifier: Modifier = Modifier,
    navigation: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = duskGlassColors(DuskGlassMaterial.FROSTED, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).duskGlass(),
        color = Color.Transparent,
        contentColor = colors.content,
    ) {
        BoxWithConstraints {
            val titleContent: @Composable RowScope.() -> Unit = {
                navigation()
                Text(title, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (maxWidth < 400.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = DuskDensity.row), verticalAlignment = Alignment.CenterVertically, content = titleContent)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            } else {
                Row(Modifier.heightIn(min = DuskDensity.row).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    titleContent()
                    actions()
                }
            }
        }
    }
}

/** 底部导航保留选中语义与徽标，标签换行时整行随内容增高。 */
@Composable
internal fun WanBottomNavigation(
    labels: List<String>,
    selected: Int,
    select: (Int) -> Unit,
    navigationIcon: @Composable (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val highContrast = LocalDuskGlassPolicy.current.highContrast
    val colors = duskGlassColors(DuskGlassMaterial.FROSTED, scheme, highContrast)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).duskGlass(elevated = true),
        color = Color.Transparent,
        contentColor = colors.content,
    ) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp, vertical = 8.dp)) {
            labels.forEachIndexed { index, label ->
                val active = selected == index
                val material = if (active) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
                val iconColors = duskGlassColors(material, scheme, highContrast)
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = DuskDensity.row)
                        .selectable(active, onClick = { select(index) }, role = Role.Tab)
                        .testTag(WanTestTags.NAV + index).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides iconColors.content) {
                        Box(
                            Modifier.duskGlass(material, MaterialTheme.shapes.extraLarge).padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { navigationIcon(index) }
                    }
                    Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

/** 文章列表和阅读页共享收藏材质，仍由原回调决定收藏状态。 */
@Composable
internal fun WanFavoriteToggle(selected: Boolean, change: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    val material = if (selected) DuskGlassMaterial.TINTED else DuskGlassMaterial.CLEAR
    val colors = duskGlassColors(material, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    val corner by animateDpAsState(if (selected) 20.dp else 28.dp, DuskMotion.press(duskReducedMotion()), label = "收藏形状")
    FilledIconToggleButton(
        checked = selected,
        onCheckedChange = change,
        shape = RoundedCornerShape(corner),
        modifier = modifier.sizeIn(minWidth = DuskDensity.touch, minHeight = DuskDensity.touch).duskGlass(material, RoundedCornerShape(corner)),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = Color.Transparent,
            contentColor = colors.content,
            checkedContainerColor = Color.Transparent,
            checkedContentColor = colors.content,
        ),
    ) {
        Icon(if (selected) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, description)
    }
}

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
    Card(modifier=modifier.fillMaxWidth().duskExposure("article-"+article.id, mapOf("feed" to "list")).testTag(WanTestTags.ARTICLE+article.id).combinedClickable(onClick=onOpen,onLongClick={quick=true}),
        shape=MaterialTheme.shapes.large, colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface), elevation=CardDefaults.cardElevation(defaultElevation=0.dp)) {
        if(!noImages && article.envelopePic.isNotBlank()) AsyncImage(model=article.envelopePic,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxWidth().aspectRatio(2.1f))
        Column(Modifier.padding(horizontal=DuskDensity.panel,vertical=12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(pinned) Surface(shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.tertiaryContainer,modifier=Modifier.padding(end=8.dp)){Text("置顶",Modifier.padding(horizontal=6.dp,vertical=3.dp),color=MaterialTheme.colorScheme.onTertiaryContainer,style=MaterialTheme.typography.labelSmall)}
                if(article.fresh) Text("新",Modifier.padding(end=8.dp),color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.labelMedium)
                TextButton(onClick=onCategory, contentPadding=PaddingValues(horizontal=0.dp),modifier=Modifier.weight(1f),enabled=article.chapterId>0) {
                    Text(category,Modifier.fillMaxWidth(),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                }
            }
            if(article.niceDate.isNotBlank()) Text(article.niceDate,Modifier.padding(bottom=8.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            if(article.desc.isNotBlank()) Text(description,Modifier.padding(top=12.dp,bottom=8.dp),style=MaterialTheme.typography.bodyMedium,maxLines=3,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=onAuthor,contentPadding=PaddingValues(0.dp),modifier=Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PersonOutline,null,Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    Text(article.author.ifBlank { article.shareUser }.ifBlank { "社区读者" },Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                }
                if(onComment!=null) DuskIconButton(Icons.Rounded.ChatBubbleOutline,"评论",onComment)
                if(onProject!=null) DuskIconButton(Icons.AutoMirrored.Rounded.OpenInNew,"项目主页",onProject)
                WanFavoriteToggle(selected,{ haptic.performHapticFeedback(HapticFeedbackType.ToggleOn); onFavorite() },if(selected) "取消收藏" else "收藏文章",Modifier.testTag(WanTestTags.FAVORITE+article.id))
            }
        }
    }
    if(quick) DuskBottomSheet(onDismissRequest={quick=false}) {Column(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
        Text(title,style=MaterialTheme.typography.titleLarge)
        TextButton({quick=false;onFavorite()}){Text(if(selected)"取消收藏" else "收藏文章")}
        TextButton({quick=false;copyText(context,article.link)}){Text("复制链接")}
        TextButton({quick=false;val _=runCatching{context.startActivity(shareTextIntent(title+"\n"+article.link))}}){Text("分享文章")}
    }}
}

/** 分组收起状态可在重建后恢复，箭头与内容同步变化。 */
@Composable
fun ExpandGroup(title: String, modifier: Modifier = Modifier, subtitle: String = "", initiallyExpanded: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val displayTitle=remember(title){plainText(title)}
    val reduced=duskReducedMotion()
    val rotation by animateFloatAsState(if(expanded) 180f else 0f,DuskMotion.travel(reduced),label="分组箭头")
    Column(modifier.fillMaxWidth()) {
        Surface(onClick={expanded=!expanded},color=MaterialTheme.colorScheme.surface,shape=MaterialTheme.shapes.large) {
            Row(Modifier.fillMaxWidth().heightIn(min=DuskDensity.row).padding(horizontal=DuskDensity.panel,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(displayTitle,style=MaterialTheme.typography.titleMedium); if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Icon(Icons.Rounded.KeyboardArrowDown,if(expanded) "收起" else "展开",Modifier.rotate(rotation))
            }
        }
        AnimatedVisibility(expanded,enter=if(reduced) EnterTransition.None else expandVertically()+fadeIn(),exit=if(reduced) ExitTransition.None else shrinkVertically()+fadeOut()) { Column(Modifier.padding(top=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content) }
    }
}

/** 列表状态切换保留轻微位移与淡入，错误始终提供恢复入口。 */
@Composable
fun FeedStatus(state: FeedState, retry: () -> Unit, cancel: () -> Unit, modifier: Modifier = Modifier, empty: EmptyContent = emptyContent(Feed.HOME), emptyAction: ()->Unit = retry) {
    DuskFeedStatus(state,retry,cancel,modifier,empty,emptyAction)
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
    Surface(onClick=onClick,shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface,modifier=modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min=DuskDensity.row).padding(DuskDensity.panel),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            leading(); Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) { Text(title,style=MaterialTheme.typography.titleMedium); if(subtitle.isNotBlank()) Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) }; Icon(Icons.AutoMirrored.Rounded.ArrowForward,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
