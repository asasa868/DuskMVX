# 2.5 界面组件与页面模板

> 本文记录 2.5.0 已发布的界面方案，保留历史说明与代码锚点。当前通用组件、默认中性主题与显式玻璃主题见 [dusk-ui 文档](ui/README.md)，2.10 迁移见 [2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)，暮光阅读示例见 [暮光阅读示范](showcase/wanandroid/README.md)。

[2.5.0](https://github.com/asasa868/DuskMVX/releases/tag/2.5.0) 已发布。主库提供页面状态、分页和恢复能力。可选的 `dusk-ui` 在这些能力上提供组件和页面布局。先看[升级指南](dusk-2.5-upgrade-from-2.4.zh-CN.md)选择依赖方式。

## 接入与第一个按钮

沿用 JitPack 仓库级坐标 `com.github.asasa868:DuskMVX` 的项目只改版本号，聚合入口会传递两个模块。只用主库时选 `com.github.asasa868.DuskMVX:dusk`。需要界面库时，在主库模块旁加一行 `implementation("com.github.asasa868.DuskMVX:ui:$duskVersion")`。两个模块都使用 `2.5.0`，界面库也可单独声明，它会引入同版主库。

<!-- snippet:begin id=consumer25.button source=scripts/fixtures/consumer-2.5/src/main/java/com/example/dusk/consumer25/UiSample.kt -->
```kotlin
/** UI 基础版入口示例：主题、间距令牌与按钮组件一起使用。 */
@Composable
fun DuskUiSample(modifier: Modifier = Modifier) {
    DuskTheme {
        DuskButton(
            text = "Dusk UI " + DuskUi.VERSION,
            onClick = {},
            modifier = modifier.padding(DuskSpacing.md),
        )
    }
}
```
<!-- snippet:end id=consumer25.button -->

## 六组组件

组件位于 `com.lzq.dusk.ui.component` 下。宿主传入状态、业务文案和操作回调，通过 `Modifier` 调整布局。

| 分组与子包 | 组件 | 使用要点 |
|---|---|---|
| 按钮 `button` | `DuskButton`、`DuskIconButton`、`DuskFloatingActionButton` | 主、次、文字和危险操作用 `variant` 区分。提交中用 `loading` 防止重复点击。 |
| 输入 `input` | `DuskTextField`、`DuskPasswordField`、`DuskSearchBar`、`DuskCheckbox`、`DuskSwitch`、`DuskRadioGroup`、`DuskDropdown`、`DuskSlider` | 把输入值和选择结果保存在宿主，提交时统一校验。 |
| 展示 `display` | `DuskCard`、`DuskListItem`、`DuskTag`、`DuskAvatar`、`DuskBadge`、`DuskDivider`、`DuskSectionHeader` | 用分组标题和条目组织设置页。徽标可传完整未读说明。 |
| 反馈 `feedback` | `DuskAlertDialog`、`DuskConfirmDialog`、`DuskBottomSheet`、`DuskLoading`、`DuskSkeleton`、`DuskEmptyState`、`DuskErrorState`、`DuskProgressBar` | 由宿主控制弹层显隐、取消与重试。 |
| 布局 `scaffold` | `DuskTopAppBar`、`DuskBottomBar`、`DuskTabRow`、`DuskPullRefresh` | 导航和刷新分别交给宿主回调。 |
| 页面态 `page` | `DuskPagedList` | 接收 `PageListController`，委托主库 `DuskPagedContent` 处理四态、刷新和加载更多。 |

## 把页面状态接到模板

主库 `com.lzq.dusk.compose.page` 中的 `DuskPageStateHost` 根据 `DuskPageState` 渲染。把视图模型的首次加载映射成 `Loading`，成功无数据映射成 `Empty`，失败映射成 `Error(message, retry)`，有数据时使用 `Content`。列表和搜索模板已包含这个容器。刷新已有内容时保留 `Content`，单独更新 `isRefreshing`。使用 `DuskPagedList` 时避免再包一层下拉刷新。

<!-- snippet:begin id=consumer25.list source=scripts/fixtures/consumer-2.5/src/main/java/com/example/dusk/consumer25/UiSample.kt -->
```kotlin
@Composable
fun ReadingList(state: DuskPageState, onBack: () -> Unit, rows: @Composable () -> Unit) {
    DuskListPageScaffold(
        title = "我的收藏",
        state = state,
        onBack = onBack,
        backContentDescription = "返回上一页",
        emptyText = "还没有收藏文章",
        retryText = "重新加载",
        content = rows,
    )
}
```
<!-- snippet:end id=consumer25.list -->

将导航返回操作传给 `onBack`。要在进程重建后恢复筛选条件或滚动位置，可调用主库 `rememberDuskPageState(key, savedStateHandle, saver, initial)`。每项使用独立键，保存器只输出可写入 `Bundle` 的值，列表位置可用 `LazyListState.Saver`。

## 七个页面模板

模板位于 `com.lzq.dusk.ui.page`。在暮光阅读的「我的 → 通用 → 组件画廊」可打开整页示例。

| 模板 | 由宿主提供 |
|---|---|
| 列表 `DuskListPageScaffold` | 标题、四态、可选刷新回调与条目内容 |
| 详情 `DuskDetailPageScaffold` | 正文和可选底栏 `bottomBar` |
| 表单 `DuskFormPageScaffold` | 输入区、提交文案、`submitEnabled`、`submitting` 和提交动作 |
| 设置 `DuskSettingsPageScaffold` | 分组标题、设置条目和保存逻辑 |
| 搜索 `DuskSearchPageScaffold` | 查询词、输入变更、搜索、清除和结果四态 |
| 登录 `DuskLoginPageScaffold` | 标志、说明、主次操作及加载状态 |
| 关于 `DuskAboutPageScaffold` | 应用名、版本、标志、说明、附加信息及页脚 |

## 主题、令牌与动态色

`DuskTheme` 默认跟随系统深色设置，可传 `darkTheme` 固定亮暗。已初始化主库的应用可在根组合用 `DuskUiTheme` 继承 `DuskAppTheme` 的语言、布局方向和主题模式。用 `resolveDuskDark(themeMode, systemDark)` 取得应用实际深色状态，避免强制亮色时仍跟随系统选深色。

间距用 `DuskSpacing`（如 `md` 为 12dp、`lg` 为 16dp），圆角用 `DuskShapes.material`，过渡用 `DuskMotion` 的 150、250、400 毫秒时长和缓动曲线。排版取 `MaterialTheme.typography`。品牌配色可复制 `DuskLightColorScheme` 或 `DuskDarkColorScheme`，在内部用 `MaterialTheme(colorScheme = …)` 覆盖。系统动态色由宿主选择开启，低于安卓 12 时保留品牌色。

<!-- snippet:begin id=consumer25.theme source=scripts/fixtures/consumer-2.5/src/main/java/com/example/dusk/consumer25/UiSample.kt -->
```kotlin
@Composable
fun ReadingTheme(dark: Boolean, dynamic: Boolean, content: @Composable () -> Unit) {
    DuskTheme(darkTheme = dark) {
        val context = LocalContext.current
        val colors = when {
            !dynamic || Build.VERSION.SDK_INT < 31 -> MaterialTheme.colorScheme
            dark -> dynamicDarkColorScheme(context)
            else -> dynamicLightColorScheme(context)
        }
        MaterialTheme(colorScheme = colors, content = content)
    }
}
```
<!-- snippet:end id=consumer25.theme -->

## 无障碍验收

- 保留组件的 `Role`。整行开关、复选和单选分别使用 `Role.Switch`、`Role.Checkbox` 和 `Role.RadioButton`，避免父子节点重复响应。为返回、清除等图标提供本地化 `contentDescription`，装饰图标传 `null`。
- 触控区域至少 48dp × 48dp。图形可以更小，外层布局要留足可点空间。用读屏检查选中、禁用、加载和错误提示。
- 清单启用 `android:supportsRtl`，用 `start` 和 `end` 定位。在阿拉伯语等 RTL 环境检查返回与前进箭头镜像，搜索和勾选保持原方向。
- 在 0.85–2.0 倍字号下检查长文案换行、按钮和表单。设置最小高度并允许内容增高，键盘弹出后保证焦点字段与提交按钮仍可滚动到达。
