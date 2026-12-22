# 主题与令牌

`dusk-ui` 的主题入口位于 `com.lzq.dusk.ui.theme`，令牌位于 `com.lzq.dusk.ui.token`。2.10.0 默认采用中性系统色板和 Compose Foundation 自绘表面；默认没有玻璃、没有暮光品牌色。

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

- `dynamicColor` 默认关闭；开启后仅在 Android 12（API 31）及以上使用系统动态亮色/暗色方案，低版本回退到中性默认方案。
- `highContrast` 默认关闭。主题还会监听系统 `high_text_contrast_enabled` 设置；显式选项、系统设置与 `LocalDuskGlassPolicy.current.highContrast` 取更严格的一侧。
- 高对比模式会把主要表面、背景、主色容器和次要容器上的内容色提升到黑白高对比，并让玻璃颜色使用不透明填充。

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
