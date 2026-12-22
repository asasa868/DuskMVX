<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/22 15:00
 @version 2.10.0
 @description: 从 2.9 升级到 2.10 的界面库迁移指南
-->

# 从 2.9 升级到 2.10

2.10.0 是 `dusk-ui` 的界面体系整理版本：阅读业务离开发布库，标准组件改为 Compose Foundation 自绘的 Apple/HIG 风格，默认主题改为中性系统色，玻璃组件主题改为显式 opt-in。主库 `:dusk` 的既有能力不在本指南的破坏性变更范围内。

> **发布状态**：2.10.0 已于 2026-12-22 正式发布（[GitHub Release](https://github.com/asasa868/DuskMVX/releases/tag/2.10.0)），标签 `2.10.0` 指向 `c016cbd`，公开坐标 `com.github.asasa868:DuskMVX:2.10.0` 已核验；`examples/wanandroid` 默认公开坐标已切到 2.10.0。仓库内源码联调仍可使用 `-PduskPublicCoordinate=` 走复合构建。

## 1. 依赖坐标与升级顺序

升级到 2.10.0 时模块坐标保持不变，只替换版本号：

| 现有写法 | 2.10.0 写法 | 行为 |
| --- | --- | --- |
| 聚合入口 `com.github.asasa868:DuskMVX:<version>` | `com.github.asasa868:DuskMVX:2.10.0` | 聚合 POM 同时带入同版 `dusk` 与 `ui` |
| 仅主库 `com.github.asasa868.DuskMVX:dusk:<version>` | `com.github.asasa868.DuskMVX:dusk:2.10.0` | 不自动引入 `dusk-ui` |
| 仅界面库 `com.github.asasa868.DuskMVX:ui:<version>` | `com.github.asasa868.DuskMVX:ui:2.10.0` | 传递引入同版主库 |

在当前工作树联调 2.10 源码时，使用 `-PduskPublicCoordinate=` 让示例切换到 `includeBuild("../..")`，或运行 `scripts/fixtures/consumer-ui-core` 的复合构建夹具；正式宿主直接使用公开的 2.10.0 坐标。

建议顺序：

1. 先编译现有宿主，处理 `com.lzq.dusk.ui.modules.*` 的 import 与业务迁移；
2. 检查默认主题与组件外观变化，按需显式启用 `DuskGlassTheme`；
3. 对使用 `DuskLinkWidget` 的宿主检查 `DuskWidgetLink` 显式颜色与 Glance 回退；
4. 更新或新增视觉基线，最后运行库、示例、设备与边界门禁。

## 2. `com.lzq.dusk.ui.modules.*` 移除

2.10.0 从 `dusk-ui` 移除了全部阅读业务 API，不提供把业务留在库内的兼容壳。原 2.9 API 基线中对应 **35 个非生成 API 类型/容器**、**10 个顶层函数**，以及 1 个 Composables 生成容器 `ComposableSingletons$SettingsKt`。

| 原包 `com.lzq.dusk.ui.modules.*` | 非生成 API 类型/容器（数量） | 原顶层函数 |
| --- | --- | --- |
| `account` | `Account`、`AccountGateway`、`AccountLabels`、`AccountPageKt`、`Accounts`、`GuestGateway`、`MemorySessions`、`SessionStore`、`Sessions`、`SignIn`、`SignInMode`（11） | `AccountPage` |
| `favorite` | `Favorites`、`FavoritesKt`（2） | `FavoritesPage` |
| `history` | `History`、`HistoryKt`（2） | `HistoryPage` |
| `message` | `Message`、`MessageLabels`、`MessagePageKt`、`MessageSource`、`Messages`（5） | `MessagePage` |
| `search` | `LocalSearch`、`Search`、`SearchKt`、`SearchLabels`、`SearchSource`（5） | `SearchPage` |
| `settings` | `FeedbackGateway`、`LocalFeedback`、`MemorySettings`、`Setting`、`SettingsKt`、`SettingsSource`（6） | `SettingsPage`、`AboutPage`、`AgreementPage`、`FeedbackPage` |
| `store` | `MemoryRecords`、`Record`、`RecordStore`、`RecordStoreKt`（4） | `preferenceRecords` |

示例实现已迁入 `examples/wanandroid/ui-modules`，只作为仓库内示例/模板源码使用：

- 模块路径：`examples/wanandroid/ui-modules`
- 新包根：`com.example.duskmvx.wanandroid.ui.modules`
- 子包：`account`、`message`、`favorite`、`history`、`search`、`settings`、`store`、`common`
- 不配置 `maven-publish`，不发布任何坐标
- 详细类型、`RecordStore` 和页面说明见[阅读业务内部模块](showcase/wanandroid/modules.md)

迁移改法：

```diff
- import com.lzq.dusk.ui.modules.account.Accounts
- import com.lzq.dusk.ui.modules.settings.SettingsPage
+ // 若复制示例模块到自己的应用，使用自己的包名；仓库内示例使用：
+ import com.example.duskmvx.wanandroid.ui.modules.account.Accounts
+ import com.example.duskmvx.wanandroid.ui.modules.settings.SettingsPage
```

旧宿主不应假设示例包名会成为新的公开库 API。需要保留阅读业务时，复制示例模块或在自己的应用/内部模块中实现，并把账号、消息、收藏、历史、搜索、设置和 `RecordStore` 的持久化、网络与生命周期交给宿主。`scripts/check_ui_boundaries.py` 会阻止 `dusk-ui` 重新依赖 `com.lzq.dusk.ui.modules`、`examples/*`、`com.example` 或 `ui-modules`。

## 3. 默认组件从 Material3 壳改为 Foundation 自绘

2.9 的多数标准组件以 Material3 控件作为外观壳；2.10 改为 Compose Foundation 自绘的 Apple/HIG 风格：

- 按钮、展示、反馈、输入、导航骨架、选择器、媒体和页面模板保留公开函数签名与宿主回调，但绘制、圆角、间距、焦点环、按压反馈和默认状态外观已经变化；
- 组件使用 Foundation 的文本、绘制、手势、焦点与语义原语；`dusk-ui/src/main` 不再使用 Material3 `Button`、`Text`、`TextField`、`Card`、`Checkbox`、`Switch`、`Slider`、`Dialog`、`DropdownMenu`、`NavigationBar`、`TabRow`、`TopAppBar`、`DatePicker`、`TimePicker` 等控件；
- Material3 只保留主题数据与互操作：`MaterialTheme`、`ColorScheme`、`LocalContentColor`、`Shapes`、`Typography`、`MotionScheme`、亮暗/动态色构造。`dusk-ui` 仍声明同版 Material3 数据依赖，但默认控件不依赖其默认视觉；
- 隐藏的尺寸、圆角、内容色与布局顺序变化属于这次视觉升级。宿主若自行锁死了像素基线、固定高度或断言旧 Material3 外观，需要按新组件体系重新审图。

公开 API 兼容边界：

- 除第 2 节移除了 `modules.*` 外，组件函数名、主要参数、回调、枚举和页面模板入口未删除或改名；
- `DuskBottomBar` 在 2.10 修复了受高度约束底栏槽内的扩张问题（子项改为最小 64dp 高度），这是布局修复，不改变公开签名；
- 触控目标仍至少 48dp，开关/复选/单选/标签页/按钮保留角色语义，输入仍使用 Foundation 文本能力并保留 IME、键盘动作、RTL 与字号缩放；
- 示例和夹具覆盖亮/暗、RTL、1.6 倍字号、键盘焦点、语义和文本不溢出检查。

## 4. 玻璃组件主题改为显式 opt-in

2.9 标准组件默认叠加玻璃外观；2.10 不再默认绘制玻璃。`DuskTheme`、`DuskUiTheme` 和 `DuskBrandTheme` 默认只提供中性色与令牌，不绘制玻璃、不包含暮光品牌。

要恢复玻璃组件外观，在主题外层显式包裹 `DuskGlassTheme`：

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun GlassPage() {
    DuskGlassTheme {
        DuskTheme {
            DuskButton(text = "Continue", onClick = {})
        }
    }
}
```

行为说明：

- `DuskGlassTheme(enabled = true)` 显式启用标准组件的玻璃材质与按压膨胀；
- `DuskGlassTheme(enabled = false)` 可嵌套关闭其内部组件，最内层优先；
- `DuskTheme`、`DuskUiTheme`、`DuskBrandTheme` 不会重置当前开关；
- 手动 `Modifier.duskGlass` 和 `Modifier.duskPressEffect` 不受开关影响；
- 四种材质 `CLEAR`、`FROSTED`、`TINTED`、`THICK` 继续保留，实时背景采样仍受 `DuskGlassPolicy`、`DuskGlassBackdrop`、硬件加速、API 31、滚动、减少动效和高对比条件约束。

完整的 API、默认透明度和降级规则见[玻璃组件主题](ui/glass.md)。仓库没有 `dusk-ui-skin`，也不允许新增皮肤发布模块。

## 5. `DuskLinkWidget` / `DuskWidgetLink` 颜色参数

2.9 的 `DuskWidgetLink` 卡片硬编码暮光背景色 `#14564D` 和白色文字。2.10 的行为是：

```kotlin
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.ui.widget.DuskWidgetLink

fun exampleLink(context: Context) = DuskWidgetLink(
    title = "Open",
    description = "Tap to continue",
    // 替换为宿主自己的页面组件。
    target = Intent(context, Activity::class.java),
    backgroundColor = Color(0xFF14564D), // 可省略
    contentColor = Color.White,            // 可省略
)
```

- 旧的 3 参数构造调用保持源码与二进制兼容；Kotlin 调用可继续只传 `title`、`description`、`target`。
- 新增可选参数 `backgroundColor: Color? = null` 和 `contentColor: Color? = null`，以及对应取值器。Kotlin 命名/默认参数在 JVM 侧生成合成重载。
- 省略颜色时分别回退 `GlanceTheme.colors.surface` 和 `GlanceTheme.colors.onSurface`，不再写死暮光颜色。
- 示例 `ReadingWidget` 仍可在宿主层显式传入暮光颜色，通用库不携带品牌色。

## 6. 主题与暮光品牌回到示例

`DuskTheme` / `DuskUiTheme` 的默认配色从 2.9 的暮光青绿改为中性系统色：亮色主色为 `#0B6FD2`、背景为 `#F2F2F7`，暗色主色为 `#7CC0FF`、背景为 `#000000`、表面为 `#1C1C1E`。默认不再包含暮光品牌、固定时段或固定玻璃。

仍然保留的核心主题 API：

- `DuskTheme(darkTheme, content)`
- `DuskUiTheme(themeMode, systemDark, content)`
- `DuskBrandTheme(seed, dark, content)`、`DuskBrandPalette(seed)`、`duskContrast(a, b)`
- `DuskThemeOptions`、`LocalDuskThemeOptions`（动态色、高对比）
- `DuskShapes`、`DuskDensity`、`DuskTypography`、`DuskSpacing`、`DuskMotion`、`LocalDuskReducedMotion`、`duskReducedMotion()`

暮光固定色板、`WanTheme` 的时段/风格/动态色分支、`WanTwilightTheme`/`WanTwilightBrandTheme` 和视觉专用 `WanVisualTwilightTheme` 已迁到示例 `examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/ui/` 或 `examples/wanandroid/ui-modules` 测试源集。宿主想保留自己的品牌时，使用 `DuskBrandTheme(seed)` 或复制所需配色，不要把 `Wan*` 当成 `dusk-ui` 发布 API。

## 7. 视觉测试宿主与新增消费夹具

2.9 中位于 `dusk-ui/src/test` 的 `DuskVisualTest` 与 96 张基线已迁走：

- 新宿主：`examples/wanandroid/ui-modules/src/test/java/com/example/duskmvx/wanandroid/ui/visual/`
- 新基线：`examples/wanandroid/ui-modules/src/test/screenshots/`，包含 24 场景 × 4 模式 = 96 张主图，以及 `linux/` 下 96 张平台副本
- 严格检查：`bash gradlew -p examples/wanandroid -PduskPublicCoordinate= :ui-modules:testDebugUnitTest --tests '*DuskVisualTest'`
- 录制候选：追加 `-PrecordDuskUi=true`，候选写入 `build/outputs/dusk-screenshots/`

2.10.0 已把 96 张示例主基线更新为 Apple/HIG 自绘 + 显式暮光玻璃风格，`linux/` 下 96 张平台副本已在 Linux runner 重录，并完成自动零差异回归。

另外新增独立的非阅读消费夹具 `scripts/fixtures/consumer-ui-core`：

- 只通过复合构建消费当前工作树 `:dusk-ui` 与传递 `:dusk`；
- 覆盖中性默认、显式玻璃、嵌套关闭、亮/暗、RTL + 1.6 倍字号、表单/设置模板；
- 8 张基线保存在夹具自身 `src/test/screenshots/`；
- 命令与边界说明见[验证与截图](ui/verification.md)。

## 8. API / BCV 变化摘要

以当前 `dusk-ui/api/dusk-ui.api` 相对 2.9.0 基线的差异为准：

- 删除 35 个阅读业务非生成 API 类型/容器、10 个顶层业务函数、`ComposableSingletons$SettingsKt`；
- 新增 `com/lzq/dusk/ui/theme/DuskGlassThemeKt.DuskGlassTheme(Z, Function2, Composer, I, I)V`；
- Compose 编译器生成单例随实现变化：移除 `ComposableSingletons$DuskSearchBarKt` 和 `DuskTopAppBarKt` 的一个旧 lambda，新增 `ComposableSingletons$DuskSliderKt`、`ComposableSingletons$DuskSwitchKt`；
- `DuskWidgetLink` 保留旧 3 参数构造器的 JVM 入口，新增 `Color?` 可选参数对应的合成构造器与 `getBackgroundColor`/`getContentColor` 取值器；
- 其余通用组件公开函数名和主要参数保持兼容；未新增 `dusk-ui-skin` 或其他 UI 发布模块。

`duskApiCheck` 是 ABI 门禁；`scripts/check_ui_boundaries.py` 是源码和发布边界门禁。两者都要在升级分支中通过，不能用更新基线掩盖未审变化。

## 9. 已知边界

- 主 `:dusk` 模块的 `DuskPlayerControls`、`DuskPageStateHost`、`DuskPagedContent`、`DuskOverlayHost`、扫描页及调试面板仍存在既有 Material3 控件；它们不属于 `dusk-ui`，本次 2.10 不改动。
- `DuskTextField`/`DuskPasswordField` 仍基于 `BasicTextField(value = ...)` 与 `PasswordVisualTransformation`，Compose 新版本会给出弃用提示；当前仍可用，后续版本可独立迁移到 `TextFieldState`/`BasicSecureTextField`。
- `consumer-ui-core` 当前在 Windows 构建机录制并由 `ui-core-windows` CI 严格验证；未生成其 `linux/` 平台副本。
- 2.10.0 已发布并完成公开消费复验（2.4、2.6、2.7 旧宿主）；2.7 旧模块符号移除边界由 `Modules27BoundaryTest` 核对，阅读业务实现与迁移见[阅读业务内部模块](showcase/wanandroid/modules.md)。

## 10. 升级验证

在仓库根执行：

```bash
python3 scripts/check_ui_boundaries.py
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
python3 scripts/doc_snippets.py --check
python3 scripts/check_translations.py

bash gradlew :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck

bash gradlew -p scripts/fixtures/consumer-ui-core \
  assembleDebug testDebugUnitTest verifyCurrentSourceDependency

bash gradlew -p examples/wanandroid -PduskPublicCoordinate= \
  :core:testDebugUnitTest :ui-modules:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease
```

所有 Gradle 操作按仓库约定转发 Windows 构建机；设备回归使用 `scripts/ci_device_tests.sh -PduskPublicCoordinate=`，不能用静态检查或单测冒充设备结果。
