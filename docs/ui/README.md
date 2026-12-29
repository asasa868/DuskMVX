# DuskMVX 界面库（dusk-ui）

`dusk-ui` 是 DuskMVX 的可选 Android Compose 界面库，提供默认主题与令牌、Compose Foundation 自绘的 Apple/HIG 风格通用组件、七个页面模板、通用数据输入与反馈组件、媒体展示组件，以及显式的玻璃组件主题。主库 `:dusk` 不依赖本制品；应用按需单独引入 `dusk-ui` 时会同时获得同版主库。

> **版本状态**：2.11.5 已于 2026-12-29 发布到 JitPack（[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.5)），Maven Central 渠道尚未核验。下文中的 `<version>` 使用 `2.11.5`。本目录说明整套皮肤、双格式令牌导出与固定环境预览等 2.11.0 引入的能力。2.11.4 汇总方案 A 内部重构，2.11.5 收口会话与存储、相机与后台任务、推送与示例恢复，并修正界面库 RTL 滑块与高对比皮肤；两版公开 API 均未变。2.11.1 至 2.11.3 的缺陷修复与告警清理记录保留在[发布手册](../release.md)。仓库内源码联调仍可使用复合构建。

> **2.10 发布记录**：2.10.0 已于 2026-12-22 发布到 JitPack（[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.10.0)）；升级见[2.9 → 2.10 迁移指南](../dusk-2.10-upgrade-from-2.9.zh-CN.md)。

## 2.11 新增入口

- B 线界面库：整套 DuskSkin 与结构化 DuskTokenSet、DuskSkinTheme/DuskUiSkinTheme、主题 helper、DuskThemeExport 和 DuskThemePreview；沿用现有 :dusk-ui，无新发布制品。
- A 线主库：[运行观测面板](../dusk-2.11-runtime-observation.zh-CN.md)在 :dusk 内独立提供，不要求引入界面库；旧 DuskDebugPanel 保留。
- [2.10 → 2.11 升级](../dusk-2.11-upgrade-from-2.10.zh-CN.md)、[2.11 操作与排障](../dusk-2.11-operations.zh-CN.md)说明兼容边界、Windows 命令与未验项。SDUI 未列入 2.11 与 2.12.0 范围。

## 定位与边界

- `dusk-ui` 只承载通用界面能力：主题、令牌、通用组件、页面骨架、表单控制器、选择器、媒体展示和桌面快捷卡片。
- 阅读业务、账号会话、消息、收藏、历史、搜索、设置和业务 `RecordStore` 不属于 `dusk-ui`。2.10.0 起旧 `com.lzq.dusk.ui.modules.*` 全部移除，示例实现迁到 [暮光阅读内部模块](../showcase/wanandroid/modules.md)。
- Material3 在 `dusk-ui` 中只作为数据与互操作层保留：`MaterialTheme`、`ColorScheme`、`LocalContentColor`、`Shapes`、`Typography`、`MotionScheme`、亮暗和动态色构造。标准组件不再使用 Material3 控件的默认外观。
- 2.10.0 默认主题是中性系统色，默认组件不绘制玻璃；`DuskGlassTheme` 是显式 opt-in。2.9 的暮光色板和固定玻璃外观不在通用库默认路径中。
- 仓库不存在 `dusk-ui-skin` 制品或发布模块；新增发布模块或把业务放回 `dusk-ui` 会被边界门禁阻断。

## 依赖接入

JitPack 模块坐标为：

```kotlin
dependencies {
    implementation("com.github.asasa868.DuskMVX:ui:<version>")
}
```

`ui` 坐标会传递引入同版 `com.github.asasa868.DuskMVX:dusk:<version>`。只使用主库时只声明 `dusk`；同时声明两个模块时，请使用同一个版本变量。2.11.5 已发布，普通宿主可直接使用该版本；仓库内源码联调方式见[验证文档](verification.md)。

## 最小主题用法

在页面根组合处包一层 `DuskTheme`；已初始化 Dusk 容器并希望继承主库主题模式、语言与布局方向时使用 `DuskUiTheme`。

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    DuskTheme(content = content)
}
```

需要显式启用玻璃组件外观时，再包一层 `DuskGlassTheme`：

```kotlin
import androidx.compose.runtime.Composable
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskTheme

@Composable
fun GlassActions() {
    DuskTheme {
        DuskGlassTheme {
            DuskButton(text = "Continue", onClick = {})
        }
    }
}
```

`DuskTheme`、`DuskUiTheme` 和 `DuskBrandTheme` 不会重置玻璃开关；嵌套的 `DuskGlassTheme(enabled = false)` 只关闭其内部的标准组件玻璃外观。

## 默认组件体系

2.10.0 的标准组件由 Compose Foundation 原语自绘：

- 使用系统字体、字号缩放、真实行高和 48dp 最小触控目标；
- 自绘表面、圆角、边框、按压反馈、焦点环、菜单、浮层、进度与加载图形；
- 保留公开函数签名、角色语义、禁用/加载/错误/选中状态和宿主回调；
- Material3 只提供主题数据与颜色互操作，不承担默认控件的绘制和交互。

完整的主题、玻璃、组件、页面模板和桌面组件说明见下列文档。

## 文档目录

| 文档 | 内容 |
| --- | --- |
| [主题与皮肤](theme.md) | 默认中性主题、`DuskTheme`/`DuskUiTheme`/`DuskBrandTheme`、动态色、高对比、减少动效与设计令牌 |
| [设计令牌与导出](tokens.md) | 完整字段、单位、自有 schema v1、Tokens Studio legacy、有损投影、确定性与 golden |
| [固定环境预览](preview.md) | 公开预览 API、内部画廊、studio 第二夹具、36 项测试和 16 张静态图 |
| [玻璃组件主题](glass.md) | `DuskGlassTheme`、四种材质、策略与降级、背景取样和手动玻璃修饰符 |
| [组件与模板](components.md) | 按钮、展示、反馈、输入、骨架、选择器、媒体、页面模板、表单和桌面小组件的索引与槽位约定 |
| [验证与截图](verification.md) | 非阅读消费夹具、边界门禁、截图命令、CI 接入和本地检查 |
| [暮光阅读示例](../showcase/wanandroid/README.md) | 示例侧主题、显式玻璃、阅读业务内部模块和 96 张视觉基线 |
| [2.9 → 2.10 迁移指南](../dusk-2.10-upgrade-from-2.9.zh-CN.md) | 移除业务 API、默认视觉变化、玻璃 opt-in、组件 Widget 与 API/BCV 变化 |

## 验证命令

在仓库根目录运行以下轻量检查：

```bash
python3 scripts/check_ui_boundaries.py
python3 scripts/doc_snippets.py --check
python3 scripts/check_translations.py
```

Gradle 验证统一经 Windows 构建机转发：

```bash
bash gradlew :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck

bash gradlew -p scripts/fixtures/consumer-ui-core \
  assembleDebug testDebugUnitTest verifyCurrentSourceDependency
```

消费夹具只通过复合构建消费当前工作树的 `:dusk-ui` 与传递 `:dusk`，不依赖 `examples/*`、`ui-modules` 或已发布 2.9 坐标。详细命令与证据口径见[验证与截图](verification.md)。

2.11 另有 scripts/fixtures/consumer-ui-studio：只直接依赖 UI 制品、经 api 传递主库，不 include 示例；独立皮肤两格式 golden 与 Windows 16 图的命令、双平台证据门禁及未验项见[验证与截图](verification.md)。core 全套 16 项、studio 全套 36 项已随 2.11.0 发布候选和双平台证据通过。
