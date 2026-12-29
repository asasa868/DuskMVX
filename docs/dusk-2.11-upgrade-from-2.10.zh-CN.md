# 从 2.10 升级到 2.11

2.11.0 已于 2026-12-24 正式发布，当前公开版本为 2.11.5（2026-12-29 发布；2.11.4 汇总内部重构，2.11.5 收口会话与存储、相机与后台任务、推送与示例恢复等）。公开坐标 `com.github.asasa868:DuskMVX:2.11.5` 已核验，`examples/wanandroid` 默认公开坐标已切到 2.11.5。仓库内源码联调仍可使用复合构建（`-PduskPublicCoordinate=`）。

## 兼容性与范围

2.10 → 2.11 是兼容新增：旧调用、旧 data class 构造器、默认参数及既有默认行为保留，不因皮肤/导出需要向旧 DuskThemeOptions、DuskGlassPolicy 或 DuskGlassColors 构造器追加参数。旧顶层声明不搬文件，BCV 不新增例外；仍只发布 :dusk 与可选 :dusk-ui，没有新制品、不升大版本。SDUI 未列入 2.11 与 2.12.0 范围。

A 线新增主库[运行观测](dusk-2.11-runtime-observation.zh-CN.md)，不依赖 UI；B 线在既有 UI 制品新增整套皮肤、结构化令牌、[双格式导出](ui/tokens.md)和[固定环境预览](ui/preview.md)。旧 DuskDebugPanel 保留，旧主题组件可继续使用。2.9 的业务模块移除属于[2.10 历史迁移](dusk-2.10-upgrade-from-2.9.zh-CN.md)，不再次当作 2.11 变更。

## 新公开符号与 import

下表列源码 API；companion getter、默认参数桥、data class copy/componentN 及 Compose 生成类是派生 ABI，不是另外一套接入入口。请以 [主库 API](../dusk/api/dusk.api)和 [UI API](../dusk-ui/api/dusk-ui.api)审阅实际 JVM 签名。

| 包（import 前缀） | 新增源码符号 |
| --- | --- |
| com.lzq.dusk.ui.theme | DuskSkin、DuskSkins（Neutral、brand）、DuskSkinTheme、DuskUiSkinTheme |
| com.lzq.dusk.ui.token | DuskTokenSet、DuskShapeTokens、DuskSpacingTokens、DuskDensityTokens、DuskTypographyTokens、DuskTextToken、DuskFontToken.SystemDefault/Named |
| com.lzq.dusk.ui.token | DuskMotionTokens、DuskSpringToken、DuskBezierToken、DuskGlassTokens、DuskGlassMaterialTokens、DuskGlassBase（SURFACE/PRIMARY） |
| com.lzq.dusk.ui.token | duskThemeTokens、duskThemeGlassColors |
| com.lzq.dusk.ui.theme.export | DuskThemeExport（snapshot/toJson/toTokensStudioJson）、只读 DuskThemeSnapshot |
| com.lzq.dusk.ui.preview | DuskThemePreviewConfig、DuskThemePreview |
| com.lzq.dusk.debug.panel | DuskRuntimePanel |
| com.lzq.dusk.debug | 既有 DuskDebug 对象新增 registerRoomPreviewOrder |

实际 import 示例为 `import com.lzq.dusk.ui.theme.DuskSkin`、`import com.lzq.dusk.ui.preview.DuskThemePreview`、`import com.lzq.dusk.ui.preview.DuskThemePreviewConfig`；[UiStudioTheme.kt](../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioTheme.kt) 在带 Composable/Modifier/ColorScheme 的真实宿主函数中调用 `DuskThemePreview(skin, config, dynamicColorScheme, modifier, content)`。此为经过夹具消费的公开入口，不导入内部 gallery。

需要导出时，导入 `com.lzq.dusk.ui.theme.export.DuskThemeExport`，使用同一皮肤和相同 dark/highContrast/reducedMotion/glassEnabled 输入调用 snapshot，再调用 toJson 或 toTokensStudioJson；真实组合见 [UiStudioFixture.kt](../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioFixture.kt)。需要动态色时还须显式传相同 dynamicColor 与 dynamicColorScheme；预览与导出都不偷偷读取系统来补齐方案。

观测面板导入 `com.lzq.dusk.debug.panel.DuskRuntimePanel`，真实 `DuskRuntimePanel()` 调用在[独立主库宿主](../scripts/fixtures/consumer-runtime-observe/src/main/kotlin/com/lzq/dusk/runtimefixture/RuntimeObserveActivity.kt)。排序登记使用 `import com.lzq.dusk.debug.DuskDebug`，调用 `DuskDebug.registerRoomPreviewOrder(database, table, column)`。新调用以行内表达式和源码链接展示，不增加脱离夹具验证的 Kotlin 围栏或伪造 snippet 锚点。

DuskThemeTokenGallery 为 internal，DuskThemePreviewer 未公开；不要依赖生成单例类或内部 DTO。DuskThemeSnapshot 没有公开构造器或可变节点映射。

## 按需接入皮肤

旧 DuskTheme/DuskUiTheme/DuskBrandTheme 可以原样保留。要整套换肤，定义 DuskSkin(id, light, dark, tokens)，或先用 DuskSkins.Neutral / DuskSkins.brand(id, seed)。新 DuskTokenSet 是不可变结构，字段/默认值见[主题](ui/theme.md)和[完整令牌](ui/tokens.md)；不把旧默认对象当作当前皮肤值。

在纯 Compose 根使用 DuskSkinTheme(skin, darkTheme, content)；需要主库容器的模式、语言和方向整合时用 DuskUiSkinTheme(skin, themeMode, systemDark, content)。宿主自绘导入 `com.lzq.dusk.ui.token.duskThemeTokens`、`com.lzq.dusk.ui.token.duskThemeGlassColors`，读取当前解析值；旧 DuskSpacing/DuskShapes/DuskDensity/DuskMotion 继续提供默认常量。

组合优先级保持：

1. 最近显式 skin 决定令牌。旧 DuskTheme/DuskUiTheme 在已有皮肤内继承令牌并自行选亮暗；没有皮肤时仍中性默认。
2. 旧 DuskBrandTheme 显式 seed 覆盖颜色、继承外层 tokens，保持不消费 dynamicColor；不是新的动态色入口。
3. 新 skin 入口在 dynamicColor=true 且 API31+ 可取得系统方案时覆盖颜色，保留形状/排版等。API26–30 回退皮肤，applied=false；静态导出/预览只有显式方案非空才 applied=true，请求为 false 忽略方案。
4. 高对比、减少动效与系统要求按 OR 加强；不能靠皮肤取消无障碍策略。普通主题高对比只调整六项内容色，不承诺全部 48 角色或所有组合都 7:1。玻璃另执行固定可读性约束。
5. 标准组件玻璃仍显式 DuskGlassTheme opt-in；内层 enabled=false 只关子树，离开后恢复外层，兄弟隔离。高对比使玻璃不透明，减少动效关闭缩放；API/硬件/背景/滚动不满足时静态降级。触控始终至少 48dp。

完整交互皮肤见 [StudioSkinFixture.kt](../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/StudioSkinFixture.kt)；私有装饰几何不自动成为公共令牌，不能宣称任意视觉参数均可换肤。

## 预览与导出区别

DuskThemePreviewConfig 冻结顺序为 dark=false、dynamicColor=false、highContrast=false、reducedMotion=true、glassEnabled=false、rtl=false、fontScale=1f。fontScale 必须正有限，允许 1.6/2.0。DuskThemeExport.snapshot 的 reducedMotion 默认 false；导出当前预览应显式传相同配置，避免误用两个不同默认值。

预览无容器、无系统观察者，只影响画布子树；字体缩放为画布绝对值。动态色请求无方案时明确提示回退，实时采样强制关闭。导出无 Context/IO，返回确定性文本；通用 dusk.design-tokens v1 保留 dp/sp/ms，Tokens Studio 为 legacy 单 dusk set 的有损设计投影，不是 DTCG，也不是运行时反向输入。实际插件导入未验，不能承诺 Figma 全变量映射。

## 最近行与 Release 零激活

registerRoomPreviewOrder(database, table, column) 只在调试启用时登记进程内元数据。数据库须已登记并打开，表/列通过真实元数据校验，固定列 DESC 加主键次序。未登记或不支持时只显示前 N 行并注明“不保证最近”，不会自动猜时间列；NULL 保留，BLOB 仅长度。

DuskRuntimePanel 的启用层级是 Debug 变体、Core.debug、DebugConfig.enabled；enabled 默认 null 跟随 Core.debug，显式 true 也越不过关闭的 Core。Release DEBUG_TOOLS=false，即使配置强开也不激活；公开函数 ABI 和调用能力保留，运行入口为空，不生成节点、不启动采集。新面板只读+刷新/暂停/显隐，旧 DuskDebugPanel 动作与门面保持原样。

显隐只当前会话内存，后台/退出/停用恢复遮罩，不写日志、剪贴板或导出。仅读已有网络/WorkManager/Room/DataStore，不为面板初始化；性能复用已有出口。资源/两秒预算/状态枚举和旧系统 fd 限制见[运行观测](dusk-2.11-runtime-observation.zh-CN.md)。

## 升级验证与限制

在同一候选检查双库测试/Lint/ABI/边界、双格式导出/golden、core 16 项、studio 36 项/16 图、独立主库宿主及 Release 零激活；精确命令与双平台证据见[验证](ui/verification.md)和[操作](dusk-2.11-operations.zh-CN.md)。发布时已把示例默认坐标切换为 2.11.0，2.11.1 回填时切到 2.11.1，不用 ABI 基线更新掩盖旧签名变化。

2.11.0 已随发布候选 51383614172 完成合流后库测试、Lint、ABI、包边界、双平台 UI 证据、示例设备回归与启动基准验证，并完成真实远端 CI/release 发布。未做旧 AAR 预编译消费者替换运行；Tokens Studio 插件导入、真机 GPU 模糊、长时功耗、部分目录竞态/取消/异常专项未验。schema 3 会拒绝旧 schema/缺证候选，必须当前 run/SHA 重产双平台与 performance 证据。2.11.1 已随发布候选 51569179521 与受控发布工作流完成同范围验证并发布，公开 API 与 `dusk/api/dusk.api` 未变。

2.11.2 已通过受控发布工作流 51705656964，公开 API 与 `dusk/api/dusk.api` 未变。[该次发布回填](release.md#2112--2026-12-25)将暮光阅读示例切换到 2.11.2 聚合坐标。

[2.11.3 受控发布工作流 51778467424](release.md#2113--2026-12-25) 已通过。暮光阅读默认使用 2.11.3 聚合坐标，网络接口可直接返回 [`DuskHttpResult<T>`](integration.md#retrofit-返回-duskhttpresultt)。原有 Retrofit 写法仍可使用，公开 API 与 `dusk/api/dusk.api` 未变。

2.11.4 已通过受控发布工作流 52158509984 attempt 3，2.11.5 候选 52432172145 通过并在修正 JitPack POM 归一化后完成发布，公开 API 与 `dusk/api/dusk.api` 未变，详见[发布记录](release.md#2115--2026-12-29)。
