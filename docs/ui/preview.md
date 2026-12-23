# 固定主题预览与工作台夹具

**2.11.0（开发中，未发布）**。公开入口 `com.lzq.dusk.ui.preview.DuskThemePreview` 在有界画布内预览一个完整皮肤，不需要 DuskContainer，不调用 DuskUiTheme，不注册系统 ContentObserver，也不偷偷读取系统动态色。运行主题仍采用真实系统观察与严格策略，见[主题](theme.md)。

## 冻结配置与输入

`DuskThemePreviewConfig` 为 data class，构造器顺序与默认值冻结如下；后续不能通过追加参数破坏已有构造器、copy、componentN 和 JVM 默认参数桥。

| 字段 | 类型 | 默认值 | 语义 |
| --- | --- | --- | --- |
| dark | Boolean | false | 皮肤暗色模式 |
| dynamicColor | Boolean | false | 请求显式提供的动态色 |
| highContrast | Boolean | false | 固定高对比输入 |
| reducedMotion | Boolean | true | 默认立即落定 |
| glassEnabled | Boolean | false | 默认关闭组件玻璃 |
| rtl | Boolean | false | 仅画布方向 |
| fontScale | Float | 1f | 画布绝对字体倍率，正有限，允许 1.6/2.0 |

公开顺序为 `DuskThemePreview(skin, config = DuskThemePreviewConfig(), dynamicColorScheme: ColorScheme? = null, modifier = Modifier, content = { 内部画廊 })`。宿主须用 modifier 提供有界高度，默认内容含权重布局；密度的 density 沿用宿主，fontScale 覆盖为配置绝对值。方向和字体倍率只影响子树，离开恢复，兄弟不受污染。

固定环境隔离外层高对比、减少动效与玻璃状态，再显式应用 config；与生产使用同一 resolver。动态色请求 true 且提供方案时应用，true+null 回退当前 skin 并显示“动态色不可用，已回退皮肤”；false 忽略注入方案。显式方案校验 48 色，错误抛 IllegalArgumentException。预览不根据设备 API 自动取色。

`fontScale` 为 0、负数、NaN、Infinity 时构造/copy 失败；空/非法皮肤 id 由 DuskSkin 构造拒绝。**当前 API 直接接收 DuskSkin，不接收 skins/selectedSkinId；没有内置列表、重复 id 或未知选择项校验。** 这些是 P0 交互选择器提案中的条件，尚未实现，宿主若自己提供选择器，应明确拒绝空列表、重复 id 与未知选择，不应暗选第一项。当前第二夹具也不提供该列表选择器。

`DuskThemePreviewer` 未公开、未实现为库入口；不要导入提案签名。`DuskThemeTokenGallery` 是内部默认内容，不属于公开 API，宿主需要替换时传 content。

## 八页内部画廊

| 页 | 内容 |
| --- | --- |
| 颜色 | 全 48 角色及前景/背景语义配对 |
| 排版 | 全 30 角色、字号/行高/字重及样例 |
| 尺寸 | 五圆角、八间距、六语义尺寸 |
| 动效 | 三时长、四弹簧、两曲线及播放/立即落定对照 |
| 玻璃 | 四材质、解析参数和静态降级说明 |
| 组件 | Button、Card、错误/禁用输入、Switch、Checkbox、Slider、Tab 等 |
| 表单 | 中性表单模板 |
| 设置 | 中性设置模板 |

大内容以分页和 Lazy 列表限制工作量，控件与令牌读取同一环境。所有预览固定 effectsEnabled=false、scrolling=false，并显示“静态玻璃预览，实时背景采样已关闭”。夹具可在其子树单独提供 scrolling 输入做策略对照，但仍关闭实时采样。静态截图不证明 GPU 模糊质量、帧率或功耗，真机实时模糊未验。

## 源码示例

以下函数逐字取自 [UiStudioTheme.kt](../../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioTheme.kt) 已编译消费者；所需 imports 同源码。它不要求容器，宿主提供同名的皮肤、配置及有界 modifier 即可调用。此文不在 DEFAULT_MANAGED_DOCS 的强制绑定名单，源码没有 snippet region；保持脚本原有规则，不添加伪造锚点或 compile-fail 豁免。

```kotlin
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.preview.DuskThemePreview
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.theme.DuskSkin

/** 直接消费库的固定预览 API，预览画布由库负责隔离宿主。 */
@Composable
fun UiStudioTheme(skin: DuskSkin, config: DuskThemePreviewConfig, modifier: Modifier = Modifier,
    dynamicColorScheme: ColorScheme? = null, content: @Composable () -> Unit) {
    DuskThemePreview(skin, config, dynamicColorScheme, modifier, content)
}
```

若导出当前预览，调用 `DuskThemeExport.snapshot` 时完整传入同一个 skin、config.dark/highContrast/reducedMotion/glassEnabled/dynamicColor 与 dynamicColorScheme。snapshot 默认 reducedMotion=false，不能省略后声称与默认预览完全一致；rtl/fontScale 是画布环境，不是导出布局参数。两格式边界见[令牌文档](tokens.md)。库只返回文本，不申请存储权限、不写磁盘或创建分享入口。

## 第二非阅读消费夹具

[scripts/fixtures/consumer-ui-studio](../../scripts/fixtures/consumer-ui-studio/) 是独立 Gradle 工程，rootProject.name=DuskConsumerUiStudio。唯一直接生产 Dusk 请求为 `io.github.asasa868:Dusk-ui`，settings 的 includeBuild 将其替换为当前 :dusk-ui，主库通过 `api(project(":dusk"))` 传递。它不 include 示例，不引入阅读业务，不新增发布模块或坐标。Compact/Spacious 两套结构化皮肤显式更换全部类别，不只换主色。

五个测试类共 36 项：UiStudioThemeContractTest 7、UiStudioPreviewTest 3、UiStudioInteractionTest 4、UiStudioTokenExportTest 6、UiStudioVisualTest 16。导出有两格式独立 golden，覆盖两皮肤两模式；持久文件为 Compact/light。core 保留原八图并增加作用域/可访问性验证，总 16 项。

`verifyCurrentSourceDependency` 分别核对 debugCompileClasspath/debugRuntimeClasspath：直接 Dusk 请求只有 UI，项目集合恰为根/:dusk-ui/:dusk，UI→dusk 边来自同一 included build，publishedDusk 为空。`verifyDependencyContract` 记录正例 passed，并拒绝六例：direct-dusk、published-ui、example-project、one-classpath-only、missing-ui-edge、wrong-build。证据为各自 build/reports 下依赖报告与 dependency-contract-negatives.txt。

## 十六张精确截图

Windows、API34、en-US、UTC、mdpi、390×760；完整文件名均位于夹具 src/test/screenshots。静态场景 reducedMotion=true；两张动效图在主时钟 80ms 取帧并另断言继续运动/立即落定。宽松布局允许纵向滚动，首屏截图不代表所有滚动内容同时可见。

| 文件 | 场景或策略 |
| --- | --- |
| preview-neutral-light.png | Neutral 亮色 |
| preview-neutral-dark.png | Neutral 暗色 |
| preview-custom-light.png | Compact 亮色 |
| preview-custom-dark.png | Compact 暗色 |
| preview-custom-glass-light.png | 自定义静态玻璃亮色 |
| preview-custom-glass-dark.png | 自定义静态玻璃暗色 |
| preview-custom-nested-off.png | 嵌套关闭玻璃 |
| preview-custom-rtl-large.png | RTL、大字号 |
| preview-custom-density-compact.png | 紧凑尺寸 |
| preview-custom-density-regular.png | 宽松尺寸 |
| preview-custom-motion-enabled.png | 动效开启，80ms |
| preview-custom-motion-reduced.png | 减少动效，80ms |
| preview-custom-glass-effects-off.png | effects-off |
| preview-custom-glass-no-backdrop.png | no-backdrop 输入 |
| preview-custom-glass-scrolling.png | scrolling 输入 |
| preview-custom-glass-high-contrast.png | high-contrast 输入 |

预览实际 usesBackdrop=false，主原因 preview-forces-effects-off；各具体降级条件另由独立决策矩阵测试验证。若多张静态图摘要相同，不能据此声称逐张分别跑过真实 backdrop 分支。

## Windows 录制、verify 与审图

在仓库根设置本会话唯一 WBUILD_OWNER，Gradle 经 bash gradlew 转发。`recordUiStudio` 是属性，不是任务；录制只生成候选，绝不自动覆盖 src golden：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-studio -PrecordUiStudio=true \
  testDebugUnitTest --tests '*UiStudioVisualTest' --no-daemon --stacktrace
```

候选在 `build/outputs/ui-studio-screenshots/`。逐张审查文本截断、方向、颜色/状态、密度、底栏与动效帧，再显式审核复制到 src/test/screenshots；基线变动后执行不带录制属性的 verify：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-studio \
  assembleDebug verifyCurrentSourceDependency testDebugUnitTest --no-daemon --stacktrace
```

严格要求 16 图精确集合、Roborazzi unchanged、每条日志 pixelDifferences=0/changed:false。逐图模式/环境/测试身份/基线摘要在 `build/reports/ui-studio-visual/*.json`；Roborazzi actual/diff 与 results 在 `build/test-results/roborazzi/`，原始候选路径应以对应快照报告为准。转发证据从 `build/wbuild/<snapshot>/scripts/fixtures/consumer-ui-studio/build/` 读取。Linux 仅跑非视觉 20 项，不能把 Windows 基线当 Linux 零差异基线。

P3b 已记录 Windows studio 36 项、16 图及 core 16 项/8 图通过；P4b 本次仅核对文档与轻量 Python，不重跑 Gradle/截图。合流后全量验证由 P4c 承担，远端 CI/release 工作流未实际运行。完整门禁、产物与未验范围见[验证与截图](verification.md)。
