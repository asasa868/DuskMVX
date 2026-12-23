# 主题与令牌

`dusk-ui` 的主题入口位于 `com.lzq.dusk.ui.theme`，令牌位于 `com.lzq.dusk.ui.token`。2.10.0 默认采用中性系统色板和 Compose Foundation 自绘表面；默认没有玻璃、没有暮光品牌色。**2.11.0（开发中，未发布）**在此基础上增加结构化整套皮肤；本文新入口需要当前源码，已发布的默认依赖仍为 2.10.0。

## 默认主题

`DuskTheme(darkTheme = isSystemInDarkTheme())` 适合不依赖主库外观中心的页面。它提供一套中性亮色和暗色方案：

| 方案 | 主色 | 背景 | 表面 |
| --- | --- | --- | --- |
| `DuskLightColorScheme` | `#0B6FD2` | `#F2F2F7` | `#FFFFFF` |
| `DuskDarkColorScheme` | `#7CC0FF` | `#000000` | `#1C1C1E` |

完整方案包含 `primary`/`onPrimary`、容器、`surface`/`onSurface`、错误态、反色、轮廓和所有 `surfaceContainer*` 角色。默认方案经过对比度测试：文字与背景、容器与内容、错误态至少 4.5:1，轮廓与表面至少 3:1。

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun Page() {
    DuskTheme(darkTheme = false) {
        // 页面内容
    }
}
```

`DuskTheme` 默认跟随系统深浅色；需要固定主题时传入 `darkTheme = true/false`。它不绘制玻璃；标准组件使用不透明中性表面。

## 与主库外观中心集成

`DuskUiTheme` 将 `DuskAppTheme` 的主题模式、语言与布局方向与 `dusk-ui` 的中性配色连接起来。宿主通常在根组合只调用一次：

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.theme.DuskUiTheme

@Composable
fun App() {
    DuskUiTheme {
        // 页面内容
    }
}
```

`DuskUiTheme` 的 `themeMode` 和 `systemDark` 默认读取 `DuskContainer.current().appearanceController` 的状态；也可以显式传入 `DuskThemeMode` 与系统暗色布尔值。语言和 RTL 方向仍由 `DuskAppTheme` 负责。

## 动态色与高对比

通过 `LocalDuskThemeOptions` 在主题外层提供 `DuskThemeOptions(dynamicColor, highContrast)`：

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.lzq.dusk.ui.theme.DuskThemeOptions
import com.lzq.dusk.ui.theme.LocalDuskThemeOptions
import com.lzq.dusk.ui.theme.DuskUiTheme

@Composable
fun App(highContrast: Boolean) {
    CompositionLocalProvider(
        LocalDuskThemeOptions provides DuskThemeOptions(
            dynamicColor = true,
            highContrast = highContrast,
        ),
    ) {
        DuskUiTheme {
            // 页面内容
        }
    }
}
```

- `dynamicColor` 默认关闭；开启后仅在 Android 12（API 31）及以上使用系统动态亮色/暗色方案，低版本回退到当前皮肤亮暗色；没有显式皮肤时仍是中性默认方案。旧 `DuskBrandTheme` 不消费该选项。
- `highContrast` 默认关闭。主题还会监听系统 `high_text_contrast_enabled` 设置；显式选项、系统设置与 `LocalDuskGlassPolicy.current.highContrast` 取更严格的一侧。
- 普通主题高对比只调整 `onSurface`、`onBackground`、`onSurfaceVariant`、`onPrimary`、`onPrimaryContainer`、`onSecondaryContainer` 六个内容色，从黑白中选对比度更高者；不承诺任意色板全部达到 7:1。玻璃高对比另有不透明填充和 7:1 约束，见[玻璃文档](glass.md)。

## 自定义品牌种子主题

`DuskBrandTheme` 和 `DuskBrandPalette` 是通用种子生成器，位于 `com.lzq.dusk.ui.theme`：

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.ui.theme.DuskBrandTheme

@Composable
fun BrandPage() {
    DuskBrandTheme(seed = Color(0xFF0B6FD2), dark = false) {
        // 页面内容
    }
}
```

- `DuskBrandPalette(seed).light` / `.dark` 可复用两套方案；`seed` 必须已指定，生成时会按不透明色处理。
- 生成器基于中性 `DuskLightColorScheme` / `DuskDarkColorScheme`，逐步调整主色直到与表面和背景满足 4.5:1 对比度，并从黑/白中选择可读内容色。
- `duskContrast(a, b)` 计算两种不透明颜色的相对亮度对比度；传入透明色会抛出 `IllegalArgumentException`。
- 固定的暮光色板、时段/风格切换和示例品牌主题属于示例工程，不在 `dusk-ui` 默认主题中；示例见[暮光阅读示例](../showcase/wanandroid/README.md)。

## 设计令牌

### 形状 `DuskShapes`

| 令牌 | 默认值 | 用途 |
| --- | --- | --- |
| `extraSmall` | 8dp | 小徽标、紧凑标签 |
| `small` | 12dp | 小按钮、标签 |
| `medium` | 20dp | 输入框与列表项 |
| `large` | 24dp | 卡片、页面容器与弹层 |
| `extraLarge` | 32dp | 底部弹层与大面板 |

`DuskShapes.material` 将上述值映射为 `Shapes`，仅用于主题数据互操作；2.10.0 的组件外观由自绘表面和玻璃修饰符决定。

### 密度 `DuskDensity`

| 令牌 | 默认值 | 说明 |
| --- | --- | --- |
| `compact` | 32dp | 紧凑视觉高度 |
| `regular` | 40dp | 常规视觉高度 |
| `touch` | 48dp | 最小触控区 |
| `row` | 64dp | 带辅助信息的列表行 |
| `page` | 24dp | 页面与表单水平留白 |
| `panel` | 20dp | 卡片内边距 |

视觉高度与触控面积分离；可交互控件始终保留至少 48dp 的触控目标，文字和行高随系统字号增长。

### 间距 `DuskSpacing`

`DuskSpacing` 提供 4dp 基准刻度：`none = 0dp`、`xs = 4dp`、`sm = 8dp`、`md = 12dp`、`lg = 16dp`、`xl = 24dp`、`xxl = 32dp`、`xxxl = 48dp`。

### 排版 `DuskTypography`

`DuskTypography.material` 使用系统字体与真实行高，提供：

- 标题 `displaySmall` 36sp、`headlineLarge` 32sp、`headlineMedium` 28sp、`headlineSmall` 24sp；
- 内容标题 `titleLarge` 22sp、`titleMedium` 17sp、`titleSmall` 15sp；
- 正文 `bodyLarge` 16sp、`bodyMedium` 14sp、`bodySmall` 12sp；
- 标签 `labelLarge` 14sp、`labelMedium` 12sp、`labelSmall` 11sp。

行高是最小值，系统字体放大后允许增长；组件不会用固定高度裁切文字。

### 动效与减少动效

`DuskMotion` 提供 `press`、`travel`、`grow`、`settle` 四组弹簧规格，以及 `SHORT = 150ms`、`MEDIUM = 250ms`、`LONG = 400ms` 和标准/强调缓动曲线。传入 `reduced = true` 时各弹簧规格使用 `snap()` 立即落定。

`LocalDuskReducedMotion` 允许宿主显式关闭动效；`duskReducedMotion()` 读取它或系统动画时长倍率。默认组件在减少动效时不执行按压膨胀、无限旋转、骨架呼吸和分页动画，而是保持静态可读状态。

## 默认无玻璃

`DuskTheme`、`DuskUiTheme` 和 `DuskBrandTheme` 只提供颜色与令牌，不会自动开启玻璃。标准组件只有在外层显式包裹 `DuskGlassTheme` 时才追加玻璃填充、高光、阴影和按压膨胀；需要玻璃主题时见[玻璃组件主题](glass.md)。

## 2.11 整套皮肤（开发中）

`DuskSkin(id, light, dark, tokens = DuskTokenSet.Default)` 保存稳定标识、完整亮暗 `ColorScheme` 与令牌。`id` 匹配 `[a-z][a-z0-9]*(?:-[a-z0-9]+)*`，不能用中文展示名或路径替代。构造时校验 48 个颜色角色及全部玻璃材质的普通/高对比可读性。`DuskSkins.Neutral` 与旧中性方案和默认令牌同源；`DuskSkins.brand(id, seed)` 复用 `DuskBrandPalette` 生成颜色，保留 Neutral 令牌。

| 入口或字段 | 用法与边界 |
| --- | --- |
| `DuskSkinTheme(skin, darkTheme = isSystemInDarkTheme(), content)` | 无主库外观中心依赖的皮肤主题；生产环境仍观察系统高对比/减少动效 |
| `DuskUiSkinTheme(skin, themeMode, systemDark, content)` | 集成 `DuskAppTheme`；省略模式参数时读取 `DuskContainer.current().appearanceController`，语言和方向仍由主库处理 |
| `DuskTokenSet.shapes` | `DuskShapeTokens`，五个固定均匀圆角；不接受任意 `Shape` |
| `spacing` / `density` | 八个间距、六个语义尺寸；交互目标使用 `max(48.dp, touch)`，缩小视觉尺寸不能降低触控底线 |
| `typography` | `DuskTypographyTokens` 完整 30 角色，基础十五项及对应强调十五项；具体值和继承来源见[字段目录](tokens.md) |
| 字体 | `DuskFontToken.SystemDefault` 或 `Named(id, designFamily, runtime)`；同一字体标识必须复用同一声明对象 |
| `motion` | 三档毫秒时长、四组 `DuskSpringToken`、两条 `DuskBezierToken` |
| `glass` | 四种 `DuskGlassMaterialTokens` 和十项配置；解析后得到每材质的五项颜色/高度输出，生成器和 renderer 共用参数 |

`DuskTheme`、`DuskUiTheme`、`DuskBrandTheme`、`DuskGlassTheme`、`DuskThemeOptions`、`DuskGlassPolicy`、`LocalDuskReducedMotion` 均保留旧入口、默认值与 JVM 描述符。2.x 冻结已有 data class 构造器、`copy`、`componentN` 和默认参数桥；扩展用新增类型/入口，不往旧构造器追加字段。旧 `DuskShapes` / `DuskSpacing` / `DuskDensity` / `DuskTypography` / `DuskMotion` 继续表示默认常量。

在皮肤作用域内，自绘内容用 `duskThemeTokens()` 获取当前结构，用 `duskThemeGlassColors(material = DuskGlassMaterial.FROSTED)` 获取与 renderer 一致的颜色。两个 helper 均位于 `com.lzq.dusk.ui.token`，后者没有额外的 `highContrast` 参数，策略来自当前作用域。旧 `duskGlassColors(material, scheme, highContrast)` 仍是使用默认玻璃参数的纯函数；旧默认对象也不会随皮肤就地变化。

### 组合解析顺序

1. 最近显式 `DuskSkinTheme` / `DuskUiSkinTheme` 选择皮肤。嵌套旧 `DuskTheme` / `DuskUiTheme` 继承它的 tokens，并用自身亮暗模式选颜色；无显式皮肤时用 Neutral。
2. 旧 `DuskBrandTheme(seed, dark)` 显式覆盖颜色，继承最近皮肤 tokens，不消费 `dynamicColor`。新皮肤主题和旧普通主题在请求动态色且 API 31+ 时用系统动态方案覆盖颜色，仍保留皮肤令牌；低 API 使用皮肤颜色，实际应用状态为 `applied=false`。快照中的公开名称是 `dynamicColorApplied`。
3. 高对比为显式选项、系统设置、玻璃策略及继承解析态的逻辑或；减少动效为显式 local、系统动画关闭及继承态的逻辑或。子皮肤不能把已经加强的策略调低，减少动效压过弹簧/曲线并关闭按压膨胀。
4. 最内层 `DuskGlassTheme(enabled)` 独立决定标准组件玻璃 opt-in；新皮肤主题也不会自动打开玻璃。实时背景采样继续受 API、硬件、backdrop、滚动、高对比和减少动效约束，失败使用静态材质。
5. 离开嵌套主题后恢复外层；兄弟子树不继承前一兄弟的皮肤、字体缩放或玻璃开关。生产主题的系统观察者随组合释放；[固定预览](preview.md)显式隔离这些系统输入。

### 源码用例与接入

宿主只换配色时可直接使用 `DuskSkins.brand("brand-a", seed)`；换整套参数则构造 `DuskSkin`。完整可执行消费者是 [StudioSkinFixture](../../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/StudioSkinFixture.kt)：`Compact` / `Spacious` 同时声明亮暗色、全排版角色、尺寸、动效和玻璃，不依赖阅读示例。`Compact.tokens.density.touch` 故意设为 40dp，组件仍保持 48dp 触控目标。

应用主题时导入 `com.lzq.dusk.ui.theme.DuskSkinTheme`，在现有可组合函数内调用 `DuskSkinTheme(skin = skin, darkTheme = false, content = content)`；整套主题的真实预览封装与 imports 见[预览源码示例](preview.md#源码示例)。导出同一皮肤使用[令牌快照](tokens.md)，升级与兼容边界见[2.10 → 2.11](../dusk-2.11-upgrade-from-2.10.zh-CN.md)。
