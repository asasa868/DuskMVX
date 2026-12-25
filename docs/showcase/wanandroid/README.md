# 暮光阅读示例（DuskMVX 2.11）

`examples/wanandroid` 是 DuskMVX 仓库内的示例应用与消费者工程，不是发布用的业务库。它演示如何把 `dusk-ui` 的通用组件、暮光品牌主题、显式玻璃组件主题、阅读业务内部模块和视觉回归宿主组合成一个可运行的 Android 应用。

> **版本口径**：示例的 `examples/wanandroid/gradle.properties` 默认公开坐标为 `com.github.asasa868:DuskMVX:2.11.3`（2026-12-25 已发布）。2.11.3 的 54 个示例接口均使用强类型 Retrofit 结果。2.11.2 清理了 2.11.1 的编译告警。2.11.1 为 2.11.0 的缺陷修复与行为收紧版本，公开 API 未变；2.11.0 对 2.10.0 为兼容新增（整套皮肤、令牌导出、固定预览与运行观测面板），示例 96 张视觉基线保持不变。联调当前工作树时在命令后加 `-PduskPublicCoordinate=`，复合构建会把依赖替换为仓库内 `:dusk` 和 `:dusk-ui`。

## 工程结构

| 目录 | 作用 |
| --- | --- |
| `app/` | 示例 Activity、页面、WebView 阅读器、设备测试与调试入口 |
| `core/` | 接口契约、网络、存储、设置模型、`WanTheme` 与 `WanTwilightTheme`、单元测试与工程配方 |
| `ui-modules/` | 从 `dusk-ui` 迁出的阅读业务页面、控制器、`RecordStore` 与 96 张视觉基线，不配置发布 |
| `benchmark/`、`hilt-demo/`、`recipes/` | Baseline Profile、基准与工程配方模块 |

示例的 `ui-modules` 只供仓库内示例复用；Starter 模板自带一份同源副本以便独立复制，两者都不发布坐标；业务源码位于 `examples/wanandroid/ui-modules/src/main/java/com/example/duskmvx/wanandroid/ui/modules/`，包根为 `com.example.duskmvx.wanandroid.ui.modules`。具体页面、类型和旧 2.7 包路径迁移映射见[阅读业务内部模块](modules.md)。

## 主题与显式玻璃

示例侧主题由三层组成：

1. [`WanTheme`](../../../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/ui/WanTheme.kt) 是应用根主题，读取 `WanSettings` 的 `darkMode`、`style`、`dynamic` 和时间段设置：
   - `darkMode` 支持 `system`、`light`、`dark`、`auto`；
   - `auto` 默认在 22:00–07:00 进入暗色，并监听系统时间变化；
   - `style` 支持 `twilight` 与 `coral`；
   - Android 12 及以上可开启动态取色，低版本回退到示例色板；
   - 使用 `MaterialExpressiveTheme` 和 `MotionScheme.expressive()`，同步状态栏/导航栏颜色，并通过示例内部 `WanGlassTheme` 在使用 2.10 及以后公开坐标或当前源码联调时显式包裹 `DuskGlassTheme`，使示例控件启用玻璃外观；消费已发布 2.9 坐标时沿用 2.9 组件默认玻璃，不引用 2.10 新 API。
2. [`WanTwilightTheme.kt`](../../../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/ui/WanTwilightTheme.kt) 保存示例专用的暮光绿色色板、亮暗方案和 `WanTwilightPalette` 种子生成器，提供 `WanTwilightTheme` 与 `WanTwilightBrandTheme`。这些品牌配色属于示例，不是 `dusk-ui` 默认主题。
3. `MainActivity` 在 `WanTheme` 内使用 `DuskUiTheme` 连接主库主题模式；动态色、珊瑚风格和默认暮光风格分别落到宿主页面。视觉测试专用 `WanVisualTwilightTheme` 冻结示例色板，作为 Roborazzi 基线输入。

如果示例之外单独使用 `WanTwilightTheme`，需要自行显式启用玻璃主题：

```kotlin
import androidx.compose.runtime.Composable
import com.example.duskmvx.wanandroid.core.ui.WanTwilightTheme
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun TwilightPage(content: @Composable () -> Unit) {
    DuskTheme {
        DuskGlassTheme {
            WanTwilightTheme(dark = false, content = content)
        }
    }
}
```

通用玻璃材质、策略、降级和手动修饰符见[玻璃组件主题](../../ui/glass.md)。示例默认启用玻璃是为了保持暮光视觉，不是 `dusk-ui` 的默认行为。

## 运行与测试

从仓库根目录执行，当前工作树联调必须清空公开坐标：

```bash
bash gradlew -p examples/wanandroid -PduskPublicCoordinate= \
  :core:testDebugUnitTest :ui-modules:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease --no-daemon --stacktrace
```

使用默认 2.11.3 公开坐标时去掉 `-PduskPublicCoordinate=`，并先运行：

```bash
bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate --no-daemon --stacktrace
```

设备回归由 CI/发布工作流使用 `scripts/ci_device_tests.sh` 执行。该脚本排除需要仓外真实账号的 `LiveNetworkDeviceTest`，要求剩余用例在 Android 设备或模拟器上真实执行且零失败、零错误、零跳过：

```bash
bash scripts/ci_device_tests.sh -PduskPublicCoordinate=
```

本地安装调试包时，先构建 `:app:assembleDebug`，再通过设备工具安装并在示例中打开“我的 → 组件画廊”查看通用组件、七个模板、玻璃材质和阅读业务入口。Starter 内置同源 `ui-modules` 副本，可用 `bash gradlew -p examples/starter :app:starterCheck` 验证模板。

设置页的调试入口打开后默认展示「运行观测」页签，可切换到「调试面板」页签查看旧面板；两个面板只挂载当前选中的那个，调试未启用时入口隐藏。

## 96 张视觉基线

视觉宿主位于 [`DuskVisualTest.kt`](../../../examples/wanandroid/ui-modules/src/test/java/com/example/duskmvx/wanandroid/ui/visual/DuskVisualTest.kt)，固定 SDK 34、美国英语、中密度、390 × 760 画面、UTC 和关闭动效，覆盖 24 个场景（15 个通用/示例场景 + 9 个阅读业务场景）与 4 种模式（亮色、暗色、RTL、1.6 倍字号），共 96 张主基线。基线保存在 `examples/wanandroid/ui-modules/src/test/screenshots/`，`linux/` 下保留同名平台副本。

严格验证：

```bash
bash gradlew -p examples/wanandroid -PduskPublicCoordinate= \
  :ui-modules:testDebugUnitTest --tests '*DuskVisualTest' --no-daemon --stacktrace
```

录制候选图（写入 `build/outputs/dusk-screenshots/`，不自动覆盖基线）：

```bash
bash gradlew -p examples/wanandroid -PduskPublicCoordinate= \
  -PrecordDuskUi=true :ui-modules:testDebugUnitTest \
  --tests '*DuskVisualTest' --no-daemon --stacktrace
```

2.10.0 已把 96 张主基线更新为中性默认 + 示例暮光玻璃的新风格，并在 Linux runner 重录 96 张 `linux/` 平台副本，两套基线均完成零差异自动回归。原生文字与矢量栅格在 Linux/Windows 间有平台色阶差异，Linux 优先读取 `linux/` 下同名图，缺失时回退共享图。

## 相关文档

- [阅读业务内部模块与 2.7 迁移映射](modules.md)
- [DuskMVX 界面库文档](../../ui/README.md)
- [从 2.10 升级到 2.11](../../dusk-2.11-upgrade-from-2.10.zh-CN.md)
- [从 2.9 升级到 2.10](../../dusk-2.10-upgrade-from-2.9.zh-CN.md)
- [示例工程原始 README](../../../examples/wanandroid/README.md)
