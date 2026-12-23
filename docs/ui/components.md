# 组件与页面模板

`dusk-ui` 的公开组件按职责分布在 `com.lzq.dusk.ui.component`、`com.lzq.dusk.ui.form`、`com.lzq.dusk.ui.page`、`com.lzq.dusk.ui.icon`、`com.lzq.dusk.ui.widget`。所有组件由宿主提供状态、文案和回调，通过 `Modifier` 接入宿主布局，不内置阅读业务或业务数据模型。

## 2.11 开发中的主题接线

当前最新发布是 2.10.0；以下新增能力来自 2.11 工作树，未发布。旧组件函数、回调、状态和旧 data class 构造器保持；本次新增公开面集中在主题/令牌/导出/预览，没有新增业务组件或第三个制品。

- DuskSkin(id, light, dark, tokens) 可同时替换颜色、排版、5 个均匀圆角、8 个间距、6 个语义尺寸、动效与玻璃材质。按钮、卡片、内容行、输入、反馈、导航、选择器、媒体和页面模板中已接线的主题用途读取当前 duskThemeTokens()；私有几何/装饰细节不因此成为可定制 API。
- 新 DuskSkinTheme/DuskUiSkinTheme 负责皮肤作用域；DuskSkins.Neutral 与旧默认一致，DuskSkins.brand 复用品牌配色生成器。旧 DuskTheme/DuskUiTheme 继承最近显式皮肤令牌并按自身模式选亮暗；DuskBrandTheme 覆盖颜色且继承令牌，保留不消费动态色的行为。退出内层恢复外层，兄弟作用域隔离。
- 宿主自绘读取 com.lzq.dusk.ui.token.duskThemeTokens 和 duskThemeGlassColors；后者使用当前最终配色/玻璃参数/高对比策略。旧公开 DuskSpacing、DuskShapes、DuskDensity、DuskMotion 仍表示默认常量，不能用它们推断自定义皮肤值。
- 标准组件玻璃仍由 DuskGlassTheme 显式 opt-in；仅应用皮肤或普通主题不会自动打开玻璃。内层 enabled=false 只关闭本子树；实时模糊仍受平台、硬件、背景、滚动、高对比和减少动效约束。皮肤不能取消降级规则。
- 交互区域始终取不低于 48dp 的下限；默认输入 56dp、默认内容行 64dp 是默认令牌效果，自定义尺寸须按实际布局验收。高对比/减少动效只加强，减少动效让按压及反馈动画立即落定。普通主题高对比调整六项内容色，不承诺全部配对 7:1；玻璃可读性约束另见[玻璃主题](glass.md)。
- DuskThemePreview 提供固定环境画布，默认内部八页画廊含组件/表单/设置；画廊及 DuskThemePreviewer 不是公开 API。DuskThemeExport 生成同解析输入的双格式设计快照，均不内置业务数据或磁盘写入。

具体字段与优先级见[主题](theme.md)、[令牌](tokens.md)和[预览](preview.md)。实际消费示范见 [UiStudioTheme.kt](../../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioTheme.kt) 与 [UiStudioFixture.kt](../../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioFixture.kt)，门禁与验证限制见[验证文档](verification.md)。

## 组件索引

| 分类 | 公开入口 | 主要职责 |
| --- | --- | --- |
| 按钮 | `DuskButton`、`DuskIconButton`、`DuskFloatingActionButton`、`DuskButtonGroup` | 主/次/文字/危险操作、图标按钮、扩展 FAB、动作组 |
| 动作 | `DuskAction`、`DuskStepper`、`DuskRating`、`DuskDropdownMenu`、`DuskBottomActionBar` | 步骤、评分、菜单和底部操作栏 |
| 展示 | `DuskAvatar`、`DuskBadge`、`DuskCard`、`DuskDivider`、`DuskListItem`、`DuskSectionHeader`、`DuskTag` | 头像、徽标、卡片、分隔线、列表行与分组标题 |
| 反馈 | `DuskAlertDialog`、`DuskConfirmDialog`、`DuskBottomSheet`、`DuskLoading`、`DuskSkeleton`、`DuskEmptyState`、`DuskErrorState`、`DuskProgressBar`、`DuskAccordion`、`DuskTooltip`、`DuskBanner` | 弹层、加载、骨架、空态/错误态、进度与通知 |
| 输入 | `DuskTextField`、`DuskPasswordField`、`DuskSearchBar`、`DuskCheckbox`、`DuskSwitch`、`DuskRadioGroup`、`DuskDropdown`、`DuskSlider` | 文本、密码、搜索、单/多选、开关、下拉和滑块 |
| 导航骨架 | `DuskTopAppBar`、`DuskBottomBar`、`DuskTabRow`、`DuskPullRefresh` | 顶栏、底栏、标签和下拉刷新 |
| 选择器 | `DuskDatePicker`、`DuskTimePicker`、`DuskCascadePicker`、`DuskChoice` | 日期、24 小时时间、级联选择 |
| 媒体 | `DuskGallery`、`DuskImageViewer`、`DuskImageGrid`、`DuskUpload`、`DuskGalleryImage` | 画廊、单图查看、九宫格和上传入口 |
| 列表/分页 | `DuskPagedList`、`duskGroupedItems`、`DuskActionRow` | 四态分页列表、分组异构列表、移动/侧滑操作 |
| 表单 | `DuskFormController`、`DuskFormRule`、`DuskFormField` | 字段注册、规则校验、首错定位与语义错误 |
| 页面模板 | `DuskListPageScaffold`、`DuskListDetailPageScaffold`、`DuskDetailPageScaffold`、`DuskFormPageScaffold`、`DuskSettingsPageScaffold`、`DuskSearchPageScaffold`、`DuskLoginPageScaffold`、`DuskAboutPageScaffold` | 七套通用页面骨架与列表-详情自适应骨架 |
| 桌面 | `DuskLinkWidget`、`DuskWidgetLink` | Glance 快捷卡片、明确跳转目标和可选宿主颜色 |
| 图标与版本 | `DuskIcons`、`DuskUi.VERSION` | 少量内置线框图标与 UI 制品版本 |

## 按钮与动作

### `DuskButton`

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant

@Composable
fun ContinueButton() {
    DuskButton(
        text = "Continue",
        onClick = {},
        enabled = true,
        loading = false,
        variant = DuskButtonVariant.PRIMARY,
    )
}
```

`DuskButtonVariant` 包含 `PRIMARY`、`SECONDARY`、`TEXT`、`DANGER`。按钮最小高度为 48dp，暴露 `Role.Button`；`loading = true` 或 `enabled = false` 时不触发回调，加载态用进度语义暴露状态。默认玻璃关闭时使用中性实色/容器色；显式 `DuskGlassTheme` 时主按钮和次按钮选择不同玻璃材质。

### 动作与菜单

- `DuskAction(label, enabled, onClick)` 是按钮组、菜单和底部操作栏共享的动作模型。
- `DuskStepper(steps, current, onSelect)` 与 `DuskRating(value, onSelect, description, maximum)` 使用单选组语义和至少 48dp 的可选目标。
- `DuskDropdownMenu(label, actions)` 用锚定弹层展示菜单；内部 Foundation 弹出层处理返回键与点击外部关闭。
- `DuskBottomActionBar(actions)` 自动避开系统导航栏，窄屏时换行。

## 展示与内容行

- `DuskCard` 的 `variant` 为 `FILLED`、`OUTLINED`、`ELEVATED`；传入 `onClick` 时才可点击。卡片内容槽是 `ColumnScope`。
- `DuskListItem` 支持 `headline`、`supportingText`、`leadingIcon`、`trailingText`、`trailingIcon` 与 `onClick`。可点击行暴露 `Role.Button` 和读屏前/后图标描述，默认最小行高 64dp，自定义皮肤按当前 density.row 与触控下限解析。
- `DuskSectionHeader` 支持说明文字和右侧文字操作；标题节点带 `heading()` 语义。
- `DuskAvatar` 支持 32/40/56dp 与整块读屏描述；`DuskBadge` 支持小圆点或计数上限；`DuskTag` 支持中性、主色、强调和危险四种层级。

## 反馈与浮层

- `DuskAlertDialog`、`DuskConfirmDialog` 由 `onDismiss`/`onConfirm` 控制关闭与确认；`DuskConfirmDialog` 支持 `destructive`。
- `DuskBottomSheet` 按底部对齐，带拖动手柄和系统导航栏留白；内容槽是 `ColumnScope`。
- `DuskLoading`、`DuskProgressBar` 暴露进度语义；不确定进度在减少动效时切换为静态图形。
- `DuskEmptyState`、`DuskErrorState` 提供图标、说明和操作槽；错误消息使用礼貌 live region。
- `DuskAccordion` 暴露展开/折叠语义动作；`DuskBanner` 支持附加操作并礼貌播报；`DuskSkeleton` 的呼吸动画在减少动效时停止。

## 输入组件

所有输入组件都由宿主持有值；组件只调用回调，不内置业务校验或持久化。

- `DuskTextField` 基于 Foundation `BasicTextField`，支持标签、占位、辅助/错误文案、前/后图标、键盘类型与 IME 动作。默认最小触控高度 56dp，皮肤下仍不低于 48dp，错误状态通过语义暴露。
- `DuskPasswordField` 额外要求提供可见/隐藏图标描述，并可通过 `onVisibilityChange` 通知宿主。
- `DuskSearchBar` 将搜索提交、清空按钮和 `ImeAction.Search` 组合在一起；清空描述为空时不渲染清空按钮。
- `DuskCheckbox`、`DuskSwitch` 是整行可切换控件，分别暴露 `Role.Checkbox`/`Role.Switch`；`DuskRadioGroup` 暴露 `Role.RadioButton` 和单选组语义。
- `DuskDropdown<T>` 使用 `DuskDropdownOption<T>`，支持禁用选项和未选中占位；`DuskSlider` 支持区间、离散步数、键盘左右/上下调整和 `ProgressBarRangeInfo`，会把语义进度夹取到合法范围。

## 导航骨架、列表与页面模板

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.compose.page.DuskPageState
import com.lzq.dusk.ui.page.DuskListPageScaffold

@Composable
fun ItemsPage() {
    DuskListPageScaffold(
        title = "Items",
        state = DuskPageState.Content,
        emptyText = "No items",
        retryText = "Retry",
    ) {
        // LazyColumn 或任意可滚动内容
    }
}
```

- `DuskTopAppBar` 提供标题、可选返回图标和 `actions` 槽；`DuskBottomBar` 使用 `DuskBottomBarItem`，每项至少 48dp 且底栏有最小高度约束，放在页面骨架的 `bottomBar` 槽时不会扩张挤占正文。
- `DuskTabRow` 使用标签列表和选中索引，超过四项时横向滚动；`DuskPullRefresh` 使用嵌套滚动检测下拉阈值。
- `DuskListPageScaffold` 委托主库 `DuskPageStateHost` 与 `DuskPullRefresh`，宿主传入四态、刷新回调和列表内容。
- `DuskListDetailPageScaffold` 复用主库自适应列表-详情骨架；`DuskDetailPageScaffold` 提供顶栏、滚动内容与可选 `bottomBar`；`DuskFormPageScaffold` 提供可滚动表单和底部提交按钮；`DuskSettingsPageScaffold`、`DuskSearchPageScaffold`、`DuskLoginPageScaffold`、`DuskAboutPageScaffold` 分别提供对应槽位。
- 页面模板的 `actions`、`logo`、`footer`、`bottomBar`、`content` 都是宿主槽位，不读取业务状态；页面内滚动在有界容器中工作。

## 表单、选择器与媒体

`DuskFormController` 按注册顺序持有字段和规则：

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.lzq.dusk.ui.form.DuskFormController
import com.lzq.dusk.ui.form.DuskFormField
import com.lzq.dusk.ui.form.DuskFormRule

@Composable
fun TitleForm() {
    val form = remember {
        DuskFormController().apply {
            register("title", "", DuskFormRule.required("Title is required"))
            register("body", "", DuskFormRule.matches(Regex(".{2,40}"), "Use 2 to 40 characters"))
        }
    }

    DuskFormField(form, "title", "Title")
}
```

- `register` 拒绝空键和重复键；`update` 只校验当前字段；`submit` 重新校验全部字段，只在全部通过时传入独立快照并返回 `true`；`firstInvalid` 按注册顺序返回首个错误键。
- `DuskFormField` 将错误同时写入辅助文案与 `error` 语义，设置遍历索引和礼貌 live region。
- `DuskDatePicker`/`DuskTimePicker` 分别接收 `LocalDate`/`LocalTime` 并提供确认/取消；`DuskCascadePicker` 用 `DuskChoice.children` 表达下级，回调返回路径键。
- `DuskGallery` 接收 `DuskGalleryImage` 与 `DuskImageSource`；`DuskImageViewer` 复用同一查看器。`DuskUpload` 在来源为空或传输中禁用，传输异常交给 `onError`，取消异常继续传播。`DuskImageGrid` 只展示最多九项并保持三列等宽。

## 桌面小组件

`DuskLinkWidget` 是 `GlanceAppWidget` 基类，宿主实现 `load` 与 `preview`：

```kotlin
import android.app.Activity
import android.content.Context
import android.content.Intent
import com.lzq.dusk.ui.widget.DuskLinkWidget
import com.lzq.dusk.ui.widget.DuskWidgetLink

class ShortcutWidget : DuskLinkWidget() {
    override suspend fun load(context: Context) = preview(context)

    override fun preview(context: Context) = DuskWidgetLink(
        title = "Open",
        description = "Tap to continue",
        // 替换为宿主自己的页面组件。
        target = Intent(context, Activity::class.java),
        backgroundColor = null,
        contentColor = null,
    )
}
```

`DuskWidgetLink` 要求标题和说明非空、`target.component` 非空；`backgroundColor`/`contentColor` 为空时分别回退 `GlanceTheme.colors.surface` 与 `GlanceTheme.colors.onSurface`。2.10.0 不再硬编码暮光背景 `#14564D` 或白色内容色；宿主可显式传色，也可让 Glance 主题决定。

## 无障碍与适配约定

- 交互目标至少 48dp；视觉图形可以小于触控区域，但外层布局保留足够空间。
- 可点击行、按钮、开关、复选、单选、标签页和底栏分别保留 `Role`、选中/禁用/加载/错误语义；图标描述由宿主提供，装饰图标传 `null`。
- 输入框使用 Foundation 文本输入能力，保留 IME、光标、选区、密码掩码和键盘动作；焦点环由组件绘制，不压缩布局。
- 使用 `start`/`end` 与 `LocalLayoutDirection` 处理 RTL；列表移动、侧滑、滑块方向随之反转。
- 文字高度随系统字号增长；验收覆盖 1.6 倍字号、长文案、多行输入和至少 48dp 触控。高对比模式下使用主题提升的黑白内容色与不透明玻璃填充。
