/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 20:10
 * @version 2.5.0
 * @description: dusk-ui 组件与页面模板画廊
 *
 * 只在示例内提供，用来肉眼与真机用例走查 dusk-ui 的全部组件、状态与七个页面模板；
 * 不属于发布制品，宿主应用按需引入组件即可。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.example.duskmvx.wanandroid.core.ui.WanTwilightTheme
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.compose.page.DuskPageStateHost
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskFloatingActionButton
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.display.DuskAvatar
import com.lzq.dusk.ui.component.display.DuskAvatarSize
import com.lzq.dusk.ui.component.display.DuskBadge
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskCardVariant
import com.lzq.dusk.ui.component.display.DuskDivider
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.display.DuskTag
import com.lzq.dusk.ui.component.display.DuskTagVariant
import com.lzq.dusk.ui.component.feedback.DuskAlertDialog
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.feedback.DuskConfirmDialog
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.component.feedback.DuskProgressBar
import com.lzq.dusk.ui.component.feedback.DuskSkeleton
import com.lzq.dusk.ui.component.input.DuskCheckbox
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import com.lzq.dusk.ui.component.input.DuskPasswordField
import com.lzq.dusk.ui.component.input.DuskRadioGroup
import com.lzq.dusk.ui.component.input.DuskRadioOption
import com.lzq.dusk.ui.component.input.DuskSearchBar
import com.lzq.dusk.ui.component.input.DuskSlider
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.page.DuskAboutPageScaffold
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.lzq.dusk.ui.page.DuskLoginPageScaffold
import com.lzq.dusk.ui.page.DuskSearchPageScaffold
import com.lzq.dusk.ui.page.DuskSettingsPageScaffold
import com.lzq.dusk.ui.component.scaffold.DuskBottomBar
import com.lzq.dusk.ui.component.scaffold.DuskBottomBarItem
import com.lzq.dusk.ui.component.scaffold.DuskPullRefresh
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.token.DuskSpacing
import com.lzq.dusk.ui.token.*
import com.lzq.dusk.ui.theme.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance

/** 画廊可打开的页面模板。 */
private enum class GalleryTemplate(val key: String, val label: String, val summary: String) {
    PLAN("plan", "阅读计划", "品牌主题、级联、提醒、评分和图片"),
    LIST("list", "列表页", "分组、分页、侧滑和排序"),
    DETAIL("detail", "详情页", "可滚动内容 + 底部操作栏"),
    FORM("form", "表单页", "滚动表单 + 提交态"),
    SETTINGS("settings", "设置页", "分组长列表"),
    SEARCH("search", "搜索页", "搜索框 + 结果四态"),
    LOGIN("login", "登录页", "品牌区 + 主次操作"),
    ABOUT("about", "关于页", "品牌 + 版本 + 页脚"),
}

/** 画廊入口：先展示组件清单，点模板卡片进入整页演示。 */
@Composable
fun GalleryScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val inheritedDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val inheritedRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dark by rememberSaveable { mutableStateOf(inheritedDark) }
    var rtl by rememberSaveable { mutableStateOf(inheritedRtl) }
    var large by rememberSaveable { mutableStateOf(false) }
    var reduced by rememberSaveable { mutableStateOf(false) }
    var contrast by rememberSaveable { mutableStateOf(false) }
    var effects by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val list = rememberLazyListState()
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, if (large) 1.6f else density.fontScale),
        LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        LocalDuskReducedMotion provides reduced,
        LocalDuskThemeOptions provides DuskThemeOptions(highContrast = contrast),
        LocalDuskGlassPolicy provides DuskGlassPolicy(effectsEnabled = effects, scrolling = list.isScrollInProgress, highContrast = contrast),
    ) {
        WanTwilightTheme(dark) {
            GalleryScreenContent(onBack, modifier, list) {
                GalleryDisplayOptions(dark, { dark = it }, rtl, { rtl = it }, large, { large = it }, reduced, { reduced = it }, contrast, { contrast = it }, effects, { effects = it })
            }
        }
    }
}

@Composable
private fun GalleryScreenContent(onBack: () -> Unit, modifier: Modifier, list: androidx.compose.foundation.lazy.LazyListState, options: @Composable () -> Unit) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("暮光") }
    var password by rememberSaveable { mutableStateOf("secret") }
    var query by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(true) }
    var switchOn by rememberSaveable { mutableStateOf(false) }
    var radio by rememberSaveable { mutableStateOf("light") }
    var dropdown by rememberSaveable { mutableStateOf("最新") }
    var slider by rememberSaveable { mutableStateOf(0.4f) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    val template = opened?.let { key -> GalleryTemplate.entries.firstOrNull { it.key == key } }
    if (template != null) {
        GalleryTemplateDemo(template, close = { opened = null })
        return
    }

    DuskSettingsPageScaffold(
        title = "组件画廊",
        onBack = onBack,
        backContentDescription = "返回",
        modifier = modifier,
    ) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag(WanTestTags.GALLERY),
            contentPadding = PaddingValues(DuskSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DuskSpacing.lg),
        ) {
            item { DuskSectionHeader("按钮", supportingText = "四种变体、禁用与加载") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        DuskButton("主要", {}, variant = DuskButtonVariant.PRIMARY)
                        DuskButton("次要", {}, variant = DuskButtonVariant.SECONDARY)
                        DuskButton("文字", {}, variant = DuskButtonVariant.TEXT)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        DuskButton("危险", {}, variant = DuskButtonVariant.DANGER)
                        DuskButton("禁用", {}, enabled = false)
                        DuskButton("加载", {}, loading = true)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        DuskIconButton(DuskIcons.Search, "搜索", {}, modifier = Modifier.testTag("gallery-icon-button"))
                        DuskIconButton(DuskIcons.Close, "关闭", {}, enabled = false)
                        DuskFloatingActionButton(DuskIcons.Check, "确认", {})
                        DuskFloatingActionButton(DuskIcons.ArrowForward, "继续", {}, extendedText = "继续")
                    }
                }
            }
            item("materials") { LiquidGlassShowcase() }
            item("display-options") { options() }
            item { DuskSectionHeader("输入", supportingText = "文本、密码、搜索、勾选、开关、单选、下拉、滑杆") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                    DuskTextField(text, { text = it }, label = "昵称", leadingIcon = DuskIcons.Search, leadingContentDescription = "搜索")
                    DuskTextField("", {}, label = "错误示例", errorText = "名称不能为空")
                    DuskPasswordField(password, { password = it }, visibleContentDescription = "显示密码", hiddenContentDescription = "隐藏密码", label = "密码")
                    DuskSearchBar(query, { query = it }, {}, placeholder = "搜索文章", clearContentDescription = "清空", onClear = { query = "" })
                    DuskCheckbox(checked, { checked = it }, label = "记住选择")
                    DuskCheckbox(false, null, label = "禁用勾选", enabled = false)
                    DuskSwitch(switchOn, { switchOn = it }, label = "夜间模式")
                    DuskSwitch(true, null, label = "禁用开关", enabled = false)
                    DuskRadioGroup(
                        options = listOf(
                            DuskRadioOption("light", "浅色"),
                            DuskRadioOption("dark", "深色"),
                            DuskRadioOption("auto", "跟随系统", enabled = false),
                        ),
                        selected = radio,
                        onSelect = { radio = it },
                    )
                    DuskDropdown(
                        options = listOf(DuskDropdownOption("最新", "最新"), DuskDropdownOption("最热", "最热"), DuskDropdownOption("收藏", "收藏", enabled = false)),
                        selected = dropdown,
                        onSelect = { dropdown = it },
                        placeholder = "排序方式",
                    )
                    DuskSlider(slider, { slider = it }, contentDescription = "缩放", valueRange = 0.5f..2f, steps = 2)
                }
            }
            item { DuskSectionHeader("展示", supportingText = "卡片、列表项、标签、头像、徽标、分隔线") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                    DuskCard(variant = DuskCardVariant.FILLED) { Text("填充卡片") }
                    DuskCard(variant = DuskCardVariant.ELEVATED) { Text("浮起卡片") }
                    DuskCard(variant = DuskCardVariant.OUTLINED, onClick = {}) { Text("描边卡片（可点击）") }
                    DuskListItem("列表项", supportingText = "支持主副标题与前后图标", leadingIcon = DuskIcons.Search, leadingContentDescription = "搜索", trailingIcon = DuskIcons.ArrowForward, trailingContentDescription = "进入", onClick = {})
                    DuskListItem("禁用列表项", supportingText = "不可点击", enabled = false)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        DuskTag("中性")
                        DuskTag("主色", variant = DuskTagVariant.PRIMARY)
                        DuskTag("强调", variant = DuskTagVariant.ACCENT)
                        DuskTag("危险", variant = DuskTagVariant.DANGER)
                        DuskBadge(count = 5, contentDescription = "5 条未读")
                        DuskBadge(count = 120, contentDescription = "超过 99 条未读")
                        DuskBadge(count = null, contentDescription = "有新内容")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        DuskAvatar("暮", size = DuskAvatarSize.SMALL, contentDescription = "小头像")
                        DuskAvatar("光", size = DuskAvatarSize.MEDIUM, contentDescription = "中头像")
                        DuskAvatar("阅", size = DuskAvatarSize.LARGE, contentDescription = "大头像")
                    }
                    DuskDivider()
                    DuskDivider(insetStart = 56.dp)
                }
            }
            item { DuskSectionHeader("反馈", supportingText = "加载、骨架、进度、空态、错误态与弹层") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                    DuskLoading(text = "正在加载")
                    DuskSkeleton(lines = 3, showAvatar = true)
                    DuskProgressBar(contentDescription = "无限进度")
                    DuskProgressBar(progress = 0.4f, contentDescription = "进度四成")
                    Box(Modifier.fillMaxWidth().height(220.dp)) {
                        DuskEmptyState("还没有内容", description = "下拉刷新试试", actionText = "刷新", onActionClick = {})
                    }
                    Box(Modifier.fillMaxWidth().height(220.dp)) {
                        DuskErrorState("加载失败", description = "检查网络后重试", retryText = "重试", onRetry = {})
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.sm), verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        DuskButton("弹窗", { dialog = "alert" }, variant = DuskButtonVariant.SECONDARY)
                        DuskButton("确认框", { dialog = "confirm" }, variant = DuskButtonVariant.SECONDARY)
                        DuskButton("底部弹层", { dialog = "sheet" }, variant = DuskButtonVariant.SECONDARY)
                    }
                }
            }
            item { DuskSectionHeader("脚手架", supportingText = "标签页、底栏、下拉刷新与四态宿主") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                    DuskTabRow(listOf("加载", "空", "错误", "内容"), tab, { tab = it })
                    Box(Modifier.fillMaxWidth().height(160.dp)) {
                        DuskPageStateHost(
                            state = when (tab) {
                                0 -> DuskPageState.Loading
                                1 -> DuskPageState.Empty
                                2 -> DuskPageState.Error("示例错误", {})
                                else -> DuskPageState.Content
                            },
                            emptyText = "空态示例",
                            errorText = null,
                            retryLabel = "重试",
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("内容态示例") }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(160.dp)) {
                        DuskPullRefresh(refreshing, { refreshing = true }) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(if (refreshing) "正在刷新" else "下拉或点击刷新")
                                DuskButton("刷新", { refreshing = false }, variant = DuskButtonVariant.TEXT)
                            }
                        }
                    }
                    DuskBottomBar(
                        listOf(
                            DuskBottomBarItem("首页", DuskIcons.Search, true, {}),
                            DuskBottomBarItem("收藏", DuskIcons.Check, false, {}),
                            DuskBottomBarItem("我的", DuskIcons.MoreVert, false, {}, contentDescription = "我的"),
                        ),
                    )
                }
            }
            item { DuskSectionHeader("页面模板", supportingText = "七个模板整页演示") }
            items(GalleryTemplate.entries.size) { index ->
                val item = GalleryTemplate.entries[index]
                DuskListItem(
                    headline = item.label,
                    supportingText = item.summary,
                    trailingIcon = DuskIcons.ArrowForward,
                    trailingContentDescription = "打开",
                    onClick = { opened = item.key },
                    modifier = Modifier.testTag(WanTestTags.GALLERY_TEMPLATE + item.key),
                )
            }
        }
    }

    when (dialog) {
        "alert" -> DuskAlertDialog(
            message = "这是提示弹窗",
            confirmText = "知道了",
            onConfirm = { dialog = "" },
            onDismiss = { dialog = "" },
            title = "提示",
        )
        "confirm" -> DuskConfirmDialog(
            message = "确认删除这条记录吗？",
            onConfirm = { dialog = "" },
            onDismiss = { dialog = "" },
            title = "删除确认",
            destructive = true,
        )
        "sheet" -> DuskBottomSheet(onDismissRequest = { dialog = "" }, title = "底部弹层") {
            Text("弹层内容区域")
            DuskButton("关闭", { dialog = "" })
        }
    }
}

/** 模板整页演示；返回入口在模板自己的顶栏上（登录页没有顶栏时用内容区按钮）。 */
@Composable
private fun GalleryTemplateDemo(template: GalleryTemplate, close: () -> Unit) {
    val tag = Modifier.testTag(WanTestTags.GALLERY_DEMO + template.key)
    var query by rememberSaveable { mutableStateOf("") }
    var settingOn by rememberSaveable { mutableStateOf(true) }
    when (template) {
        GalleryTemplate.PLAN -> ReadingPlan(tag, close)
        GalleryTemplate.LIST -> ReadingListGallery(tag, close)
        GalleryTemplate.DETAIL -> DuskDetailPageScaffold(
            title = "详情页",
            modifier = tag,
            onBack = close,
            backContentDescription = "返回",
            bottomBar = {
                DuskButton("收藏", {}, modifier = Modifier.fillMaxWidth().padding(DuskSpacing.lg))
            },
        ) {
            repeat(6) { index ->
                Text("详情页第 ${index + 1} 段内容，用来验证长内容滚动与底部操作栏互不遮挡。")
            }
        }
        GalleryTemplate.FORM -> NoteForm(tag, close)
        GalleryTemplate.SETTINGS -> DuskSettingsPageScaffold(
            title = "设置页",
            modifier = tag,
            onBack = close,
            backContentDescription = "返回",
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DuskSpacing.lg), verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                DuskSectionHeader("阅读")
                DuskSwitch(settingOn, { settingOn = it }, label = "显示图片")
                DuskListItem("缓存", supportingText = "清理本地缓存")
                DuskDivider()
                DuskSectionHeader("关于")
                DuskListItem("版本", trailingText = com.lzq.dusk.ui.DuskUi.VERSION)
            }
        }
        GalleryTemplate.SEARCH -> DuskSearchPageScaffold(
            title = "搜索页",
            query = query,
            onQueryChange = { query = it },
            onSearch = {},
            modifier = tag,
            onBack = close,
            backContentDescription = "返回",
            placeholder = "搜索文章",
            clearContentDescription = "清空",
            onClear = { query = "" },
            state = if (query.isBlank()) DuskPageState.Empty else DuskPageState.Content,
            emptyText = "输入关键词开始搜索",
            content = {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(DuskSpacing.lg)) {
                    items(3) { index -> DuskListItem("与「$query」相关的第 ${index + 1} 条", supportingText = "搜索结果示例") }
                }
            },
        )
        GalleryTemplate.LOGIN -> DuskLoginPageScaffold(
            title = "欢迎回来",
            primaryText = "登录",
            onPrimaryClick = {},
            modifier = tag,
            subtitle = "暮光阅读示例账号",
            logo = { DuskAvatar("暮", size = DuskAvatarSize.LARGE, contentDescription = "应用图标") },
            secondaryText = "游客浏览",
            onSecondaryClick = { close() },
            content = {
                DuskTextField("", {}, label = "账号")
                DuskPasswordField("", {}, visibleContentDescription = "显示密码", hiddenContentDescription = "隐藏密码", label = "密码")
            },
        )
        GalleryTemplate.ABOUT -> DuskAboutPageScaffold(
            title = "关于页",
            appName = "暮光阅读",
            version = com.lzq.dusk.ui.DuskUi.VERSION,
            modifier = tag,
            onBack = close,
            backContentDescription = "返回",
            logo = { DuskAvatar("暮", size = DuskAvatarSize.LARGE, contentDescription = "应用图标") },
            description = "DuskMVX 示例应用",
            footer = { Text("开源许可：AndroidX 与 Compose 遵循 Apache 2.0") },
        ) {
            DuskListItem("用户协议", supportingText = "示例条目")
            DuskListItem("隐私政策", supportingText = "示例条目")
        }
    }
}
