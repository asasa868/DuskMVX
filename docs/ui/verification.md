# 验证与截图

本页列出 `dusk-ui` 在 2.10 开发线中的本地与持续集成验证方式。所有 Gradle/Kotlin/Lint/截图操作都必须经仓库根 `gradlew` 或 `scripts/wbuild.py` 转发 Windows 构建机，不在 Mac 本机启动高消耗 Gradle 构建；Windows 直接命令写入 `~/.wbuild/session.log`，转发快照和报告保存在 `build/wbuild/`。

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

夹具覆盖：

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

文档同源脚本同时扫描 `README.md` 和 `docs/**/*.md` 的相对链接与已登记的 snippet 锚点；新增受管代码块时必须在 `scripts/doc_snippets.py` 的 `DEFAULT_MANAGED_DOCS` 登记。翻译校验检查 `dusk/src/main/res` 的 4 套资源。脚本单测不依赖外部网络。

## CI 位置

- `library`（Ubuntu）：库侧单测/Lint/ABI/包边界、夹具编译与契约/交互单测、当前源码依赖身份、脚本单测、边界脚本、文档同源和翻译校验。
- `ui-core-windows`（Windows）：运行夹具 `UiCoreVisualTest`，校验 8 张截图的文件名和零像素差异，并上传视觉报告。
- `examples` / `starter`：验证仓库内示例、阅读业务内部模块和 Starter 的编译与测试。
- `release`：在候选周期中执行双制品、示例、设备回归和外部消费验证；边界脚本也在发布前置步骤中执行。
