# 验证与截图

本页保留 2.10 基础流程并补充 2.11 的新增门禁。2.11.0 已发布（2026-12-24），当前公开版本为 2.11.5（2026-12-29 发布，2.11.4 汇总内部重构）。所有 Gradle/Kotlin/Lint/截图操作都必须经仓库根 `gradlew` 或 `scripts/wbuild.py` 转发 Windows 构建机，不在 Mac 本机启动高消耗 Gradle 构建；Windows 直接命令写入 `~/.wbuild/session.log`，转发快照和报告保存在 `build/wbuild/`。

## 库侧门禁

在仓库根目录执行：

```bash
bash gradlew :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck --no-daemon --stacktrace
```

- `testDebugUnitTest`：主题、令牌、组件语义、RTL/大字号、交互与边界测试；
- `lintDebug`：Android Lint；
- `verifyPackageBoundaries`：UI 制品不得反向依赖主库的重型能力、示例或测试设施，包根只保留 `DuskUi`；
- `duskApiCheck`：公开 JVM ABI 与 `dusk-ui/api/dusk-ui.api` 比对。

主库 `:dusk` 的门禁仍按 `ci.yml` 的 `library` 作业执行，包括 `:dusk:testDebugUnitTest`、`:dusk:lintDebug`、`:dusk:assembleRelease`、`:dusk:verifyPackageBoundaries`、`:dusk:duskApiCheck` 与 `:buildSrc:test`。

## 非阅读 UI 消费夹具

夹具位于 `scripts/fixtures/consumer-ui-core`，是独立 Gradle 工程。它通过 `settings.gradle.kts` 的 `includeBuild("../../..")` 只把 `io.github.asasa868:Dusk-ui` 替换为当前工作树的 `project(":dusk-ui")`，主库经 `dusk-ui` 的 `api(project(":dusk"))` 传递；不解析 JitPack 上的 2.9 坐标，也不引用 `examples/*`、`ui-modules`、`com.example` 或阅读业务。

完整验证命令：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core \
  assembleDebug testDebugUnitTest verifyCurrentSourceDependency \
  --no-daemon --stacktrace
```

夹具全套共 16 项：契约 2、交互 4、作用域/无障碍 2、视觉 8。UiCoreScopeAccessibilityTest 新增外部消费的嵌套玻璃恢复、RTL 与 1.6/2.0 字号、48dp 触控；其余覆盖：

- `UiCoreContractTest`：中性默认色板、无暮光品牌、对比度、默认不透明表面、显式玻璃切换/嵌套关闭；
- `UiCoreInteractionTest`：普通与玻璃按钮键盘焦点激活、语义角色、48dp 触控、滑块夹取、页面模板正文不被底栏遮挡、RTL + 1.6 倍字号和文本不溢出；
- `UiCoreVisualTest`：8 张 390 × 760 基线，覆盖中性/玻璃亮暗、嵌套关闭、RTL 大字号、表单模板和设置模板；
- `verifyCurrentSourceDependency`：确认依赖解析为当前 `project :dusk-ui` 与传递 `project :dusk`，记录 `build/reports/consumer-ui-core-dependencies.txt`。

## 截图录制与零差异验证

截图基线存放在 `scripts/fixtures/consumer-ui-core/src/test/screenshots/`：

| 文件 | 场景 |
| --- | --- |
| `neutral-light.png` | 中性亮色 + 详情模板与通用组件 |
| `neutral-dark.png` | 中性暗色 + 同一场景 |
| `glass-light.png` | 显式 `DuskGlassTheme` 亮色 + 同一场景 |
| `glass-dark.png` | 显式 `DuskGlassTheme` 暗色 + 同一场景 |
| `glass-nested-off.png` | 外层玻璃与内层 `DuskGlassTheme(enabled = false)` |
| `glass-rtl-large.png` | 玻璃暗色 + RTL + 1.6 倍字号 + 设置模板 |
| `form-neutral-light.png` | 中性亮色 + 表单模板 |
| `settings-neutral-dark.png` | 中性暗色 + 设置模板 |

录制候选图（只写入 `build/outputs/ui-core-screenshots/`，不自动覆盖基线）：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core \
  -PrecordUiCore=true :testDebugUnitTest --tests '*UiCoreVisualTest' --no-daemon --stacktrace
```

逐张检查文本截断、方向、状态和对比度，确认后替换 `src/test/screenshots/` 对应文件。严格验证不带 `-PrecordUiCore=true`：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core \
  :testDebugUnitTest --tests '*UiCoreVisualTest' --no-daemon --stacktrace
```

Roborazzi 应输出每张图 `pixelDifferences=0, changed:false`。原生文字与矢量栅格在 Linux 和 Windows 存在平台色阶差异；当前夹具基线由 Windows 构建机录制，CI 的 `ui-core-windows` 作业在 Windows 上严格校验，不把 Windows 基线当作 Linux 零差异基线。仓库既有 `examples/wanandroid/ui-modules` 仍按 96 张主基线加 `linux/` 副本维护。

## 通用边界门禁

```bash
python3 scripts/check_ui_boundaries.py
python3 -m unittest scripts.tests.test_ui_boundaries -v
```

检查脚本默认扫描当前仓库，并在以下情况返回非 0：

- `dusk-ui/src/main` 或 `dusk-ui/src/test` 出现 `com.lzq.dusk.ui.modules`、阅读业务包/类型、`com.example` 或 `examples` import/dependency；
- `dusk-ui/build.gradle.kts` 依赖 `ui-modules`、`examples/` 或 `com.example`；
- 根 `settings.gradle.kts` 不是只包含 `:dusk` 与 `:dusk-ui`；
- `examples/wanandroid/ui-modules` 配置 `maven-publish`/发布坐标，或配置文件出现 `dusk-ui-skin`；
- `dusk-ui/src/main` 重新引入 Material3 控件或不在 10 项互操作白名单中的 Material3 API。

当前允许的 Material3 import 只有：`ColorScheme`、`LocalContentColor`、`MaterialTheme`、`MotionScheme`、`Shapes`、`Typography`、`darkColorScheme`、`dynamicDarkColorScheme`、`dynamicLightColorScheme`、`lightColorScheme`。边界脚本已接入 `.github/workflows/ci.yml` 的 `library` 和 `.github/workflows/release.yml` 的脚本校验。

## 文档与脚本检查

```bash
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
python3 scripts/doc_snippets.py --check
python3 scripts/check_translations.py
```

脚本单测的临时目录统一经 `scripts/recycle.py` 送入系统回收站（macOS 用 `trash`，Linux 用 `gio trash`，Windows 用系统文件操作强制送入回收站），不依赖外部安全包装；回收不可用时用例失败并保留目录。Windows 不使用 `SendToRecycleBin`，因为它在 SSH 等非交互会话里会被系统静默降级为永久删除。

文档同源脚本同时扫描 `README.md` 和 `docs/**/*.md` 的相对链接与已登记的 snippet 锚点；受管 Kotlin/Java 围栏须绑定源码锚点或真实反例豁免，所有显式 snippet 均校验。含 Kotlin/Java 围栏的文档必须在 `DEFAULT_MANAGED_DOCS` 或附理由的 `EXEMPT_DOCS` 中登记，未登记即校验失败；新 API 通过源码/夹具链接和行内调用核对，不伪造锚点。翻译校验同时检查 `dusk/src/main/res` 与 `dusk-ui/src/main/res`。脚本单测不依赖外部网络。

## CI 基础职责

- `library`（Ubuntu）：库侧单测/Lint/ABI/包边界、两夹具编译与全部非视觉单测、当前源码依赖身份、脚本单测、边界脚本、文档同源和翻译校验。
- `ui-core-windows`（Windows）：依次运行 core 8 图和 studio 16 图，核验精确名称与零像素差异，并上传视觉报告。
- `examples` / `starter`：验证仓库内示例、阅读业务内部模块和 Starter 的编译与测试。
- `release`：在候选周期中执行双制品、示例、设备回归和外部消费验证；边界脚本也在发布前置步骤中执行。

## 2.11 设计令牌、ABI 与边界

以下命令须在当前候选执行：

```bash
bash gradlew :dusk-ui:exportDesignTokens :dusk-ui:checkDesignTokens \
  :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck \
  :dusk:verifyPackageBoundaries :dusk:duskApiCheck --no-daemon --stacktrace
```

2.11.0 发布候选 [51383614172](https://github.com/asasa868/DuskMVX/actions/runs/51383614172) 中 dusk-ui 单测 154 项零失败/错误/跳过，主库 Debug 789、Release 684 项零失败/错误（7 项跳过为 Windows 上 POSIX FileProvider 路径用例），export/check、Lint、双模块 ABI 与包边界均通过；清单总数 1910 项，不与夹具数重复相加。2.11.1 发布候选 [51569179521](https://github.com/asasa868/DuskMVX/actions/runs/51569179521) 中 dusk-ui 单测 154 项零失败/错误/跳过，主库 Debug 1027、Release 865 项零失败/错误，双平台 UI 夹具 core 16/studio 36 项、设备回归 120 项与运行观测宿主 82 项均通过；清单总数 2335 项。

2.11.2 发布候选 [51705656964](https://github.com/asasa868/DuskMVX/actions/runs/51705656964) 共 2335 项测试，零失败、零错误、零跳过。其中 dusk-ui 154 项，双平台 UI 夹具 core 16 项（Linux 8、Windows 8）、studio 36 项（Linux 20、Windows 16），Android 17 示例设备回归 120 项，运行观测宿主 82 项。

2.11.3 发布候选 [51778467424](https://github.com/asasa868/DuskMVX/actions/runs/51778467424) 共 2423 项测试，零失败、零错误、零跳过。其中 dusk-ui 156 项，双平台 UI 夹具 core 16 项（Linux 8、Windows 8）、studio 36 项（Linux 20、Windows 16），Android 17 示例设备回归 120 项，运行观测宿主 82 项。

2.11.4 受控发布工作流 52158509984 attempt 3 全部作业通过（含 136 条设备门禁），JitPack 校验与发布记录见[发布记录](../release.md#2114--2026-12-28)。2.11.5 受控发布工作流 52432172145 的候选清单记录 2827 项测试，设备门禁按 136 条清单执行；性能与体积门禁均通过（主库 AAR 1,829,726 / 1,900,000、UI AAR 873,403 / 950,000、Release APK 7,040,375 / 7,500,000 字节，startupJitOnly 2216.29 / 3400 ms、startupWithBaselineProfile 2410.78 / 3200 ms，峰值匿名 RSS 74,136 / 98,304 KB），详见 [2.11.5 发布记录](../release.md#2115--2026-12-29)。

export 调编译后的 DuskThemeExport；四个 Neutral profile × 两格式为 8 JSON 加 manifest 共 9 文件。check 只读核验集合/schema/coverage/规范字节/运行重建/golden，不覆写 golden；单独 check 不先生成来修复损坏输出。两次独立导出须逐字节一致，见[令牌](tokens.md)。

| 证据 | 路径 |
| --- | --- |
| 当前输出 | dusk-ui/build/outputs/design-tokens/ |
| 库 golden | dusk-ui/src/test/resources/design-tokens/ |
| 任务报告 | dusk-ui/build/reports/design-tokens/export.txt、check.txt |
| Windows 回传 | build/wbuild/<snapshot>/ 下相同模块路径及 source-manifest.json |
| ABI 基线 | dusk/api/dusk.api、dusk-ui/api/dusk-ui.api |

Python 边界还检查双 UI 夹具，不允许阅读业务回流或新增发布模块。每夹具仅直接请求 Dusk-ui，同一 included build 的 :dusk-ui → :dusk 传递；debugCompileClasspath/debugRuntimeClasspath 分别核验。verifyCurrentSourceDependency 依赖 verifyDependencyContract；6 种负例须 rejected：direct-dusk、published-ui、example-project、one-classpath-only、missing-ui-edge、wrong-build。实际标识以[夹具构建文件](../../scripts/fixtures/consumer-ui-studio/build.gradle.kts)为准。

## 第二个非阅读夹具 studio

[consumer-ui-studio](../../scripts/fixtures/consumer-ui-studio/) 是独立复合构建，只直接消费 Dusk-ui，经 api 传递主库，不 include 示例、不新增发布模块。Compact/Spacious 完整皮肤真实改变组件；预览/导出共享皮肤输入，独立两格式 golden 位于该夹具 src/test/resources/skin-generic.json 与 skin-tokens-studio.json。

```bash
bash gradlew -p scripts/fixtures/consumer-ui-studio \
  assembleDebug verifyCurrentSourceDependency testDebugUnitTest --no-daemon --stacktrace
```

| 测试类 | 项数 | 覆盖 |
| --- | ---: | --- |
| UiStudioThemeContractTest | 7 | 真组件像素/布局/字形、皮肤、旧入口、恢复、玻璃策略 |
| UiStudioPreviewTest | 3 | 切换、宿主隔离、非法输入、动态方案/回退 |
| UiStudioInteractionTest | 4 | Tab/Enter、读屏/选中、48dp、错误恢复、大字号 |
| UiStudioTokenExportTest | 6 | 两皮肤/两模式、双格式、独立 golden |
| UiStudioVisualTest | 16 | 精确静态图、策略元数据、指定帧动效对照 |

合计 36 项，Linux 跑前四类 20 项，Windows 视觉 16 项。core Linux 为 3 类 8 项，Windows 视觉 8 项，全套 16 项。每平台证据须 tests>0 且 failures/errors/skipped 全零，并匹配精确 suite/testcase。

studio 精确图名集合如下（均 .png）：

```text
preview-neutral-light
preview-neutral-dark
preview-custom-light
preview-custom-dark
preview-custom-glass-light
preview-custom-glass-dark
preview-custom-nested-off
preview-custom-rtl-large
preview-custom-density-compact
preview-custom-density-regular
preview-custom-motion-enabled
preview-custom-motion-reduced
preview-custom-glass-effects-off
preview-custom-glass-no-backdrop
preview-custom-glass-scrolling
preview-custom-glass-high-contrast
```

录制/verify 均经 Windows：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-studio \
  -PrecordUiStudio=true testDebugUnitTest --tests '*UiStudioVisualTest' --no-daemon --stacktrace
bash gradlew -p scripts/fixtures/consumer-ui-studio \
  testDebugUnitTest --tests '*UiStudioVisualTest' --no-daemon --stacktrace
```

recordUiStudio 是属性，不是任务；候选写 build/outputs/ui-studio-screenshots/，不自动覆盖 src/test/screenshots/。逐张审文本、方向、字号、状态和对比后人工更新，再无录制参数 verify。画布 390×760、API34、en-US、UTC、mdpi；静态玻璃强制 effectsEnabled=false，不证明真机 GPU 模糊。大内容允许滚动，首屏不代表全内容同时显示。

Windows 要求精确图名、Roborazzi JSON 全部 unchanged，XML 比对日志恰好覆盖集合且 pixelDifferences=0、changed:false；额外失败日志也拒绝。studio 的 build/reports/ui-studio-visual/ 另绑定 verify/Windows/API/locale/timezone/尺寸/测试方法/基线摘要。Windows 基线不当作 Linux 零差异图。

## ui-fixture-evidence 与 release_gate schema 3

共用收集器为 [scripts/ui_fixture_evidence.py](../../scripts/ui_fixture_evidence.py)，没有同名 Gradle 任务。两 workflow 均收集/复验完整 commit 证据：

```bash
python3 scripts/ui_fixture_evidence.py --fixture studio --platform linux \
  --commit "$GITHUB_SHA" --module scripts/fixtures/consumer-ui-studio \
  --output candidate-evidence/reports/consumer-ui-studio/linux
python3 scripts/ui_fixture_evidence.py --fixture studio --platform linux \
  --commit "$GITHUB_SHA" --output candidate-evidence/reports/consumer-ui-studio/linux
```

带 module 收集，不带则验证已有目录。全套 36 项 XML 不能冒充单平台精确集合，core/Windows 按对应 fixture/platform 产证。

candidate-evidence/reports/consumer-ui-{core,studio}/{linux,windows}/ 含 evidence.json、dependencies.txt、dependency-contract-negatives.txt、test-results/、html/。Windows 加 baselines/ 与 Roborazzi 结果；studio Windows 加 visual/，studio Linux 加 tokens/ 两格式及 token-export.json。绑定文件摘要、当前源基线、依赖、平台、verify 模式、完整提交；拒绝符号链接、缺证、额外/重复套件、跳过或篡改。

reports/runtime-observe/ 包含 Debug/Release APK、两变体依赖及测试，2.11.2 与 2.11.3 发布候选均实测 Debug 80、Release 2 项，含 RuntimeReleaseIsolationTest/TelemetryAlertsTest。APK 是验证证据，不是新发布制品。归档消费/R8 仍在 reports/consumer/，源码夹具不可替代；双制品在 repository/。

[release_gate.py](../../scripts/release_gate.py) 的 manifest schema=3，checks 精确为 build、tests、lint、candidate、consumer、ui-linux、ui-windows、runtime 且均 passed；manifest 另行绑定 `performance` 证据（双 AAR、Release APK、Baseline Profile 与两组启动采样预算），以及 `uiConsumers`/`runtime` 语义校验。record、verify、authorize-tag 都重核文件集合与摘要。旧 schema（含 schema=1/2）候选须重新产证，不从其它 run/SHA 拼接。

[ci.yml](../../.github/workflows/ci.yml) 的 library 上传 ui-consumers-linux-<sha>，ui-core-windows 上传 ui-core-windows-visual；[release.yml](../../.github/workflows/release.yml) 由 candidate-linux 与 ui-consumers-windows 产证，成功后 candidate 汇总 release-candidate-<sha>。两平台 always 诊断上传不代表通过。release 仍依赖 candidate、release 环境审批与原标签/凭据策略。

## 当前未验项

2.11.0 已随发布候选 51383614172 与受控发布工作流完成合流后的库测试、Lint、ABI、包边界、双平台 UI 证据、示例设备回归与启动基准验证。2.11.1 已随发布候选 51569179521 与受控发布工作流完成同范围验证并发布，公开 API 未变。

2.11.2 受控发布工作流 51705656964 重跑失败作业后通过，测试、启动基准和 JitPack 核验结果见[发布记录](../release.md#2112--2026-12-25)。

2.11.3 受控发布工作流 51778467424 重跑失败作业后通过，详见[测试、启动基准和 JitPack 核验记录](../release.md#2113--2026-12-25)。2.11.4 与 2.11.5 均已发布并完成 JitPack 核验，详见[发布记录](../release.md#2115--2026-12-29)。

Tokens Studio 插件实际导入/版本、真机 GPU 实时模糊、长时功耗/帧开销未验。观测目录竞态、API26–29 复制 fd 无 CLOEXEC、取消交错/异常专项见[运行观测](../dusk-2.11-runtime-observation.zh-CN.md)。不放宽断言、名单、像素阈值或摘要校验。
