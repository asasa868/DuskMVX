# 2.11 操作与排障

2.11.0 已于 2026-12-24 发布，当前公开版本为 2.11.5（2026-12-29 发布；2.11.4 与 2.11.5 均已发布并完成 JitPack 核验，公开 API 未变，详见[发布记录](release.md#2115--2026-12-29)）。本文用于 2.11 的令牌、视觉与运行观测验证，不修改历史 [2.7 线上排障](dusk-2.7-operations.zh-CN.md)或 [2.10 发布记录](release.md)。新 API 见[升级指南](dusk-2.11-upgrade-from-2.10.zh-CN.md)，详细测试集合见[UI 验证](ui/verification.md)。

## 执行环境与证据绑定

Gradle/Kotlin/Robolectric/ABI/Lint/打包均从仓库根用 `bash gradlew` 转发 Windows，不在 Mac 本机执行；独立夹具也用同一入口及 -p。为本会话设置唯一且全程不变的 WBUILD_OWNER，不覆盖他人设备/目录；正常不设 WBUILD_ROOT/WBUILD_LOCAL。命令、输出、退出状态记入 `~/.wbuild/session.log`。示意：

```bash
export WBUILD_OWNER=dusk-211-ops-session-unique
bash gradlew :dusk-ui:exportDesignTokens :dusk-ui:checkDesignTokens --no-daemon --stacktrace
```

将 owner 替换为本会话唯一标识。不要为导出新增名字含 token 的 -P/-D 参数，不放宽凭据过滤；exportDesignTokens 是任务名，不是属性。远端快照由包装器隔离，结果从 `build/wbuild/<snapshot>/` 读取，核对 source-manifest.json、完整提交及未提交文件摘要，不误用本地旧 build/outputs。远端快照默认保留 7 天：未设置 `WBUILD_SNAPSHOT_KEEP_DAYS` 时，包装器在构建成功后把整棵树闲置超过 7 天的历史快照送入构建机的系统回收站；设置正整数 `WBUILD_SNAPSHOT_KEEP_DAYS=<天数>` 覆盖保留天数，设为 `0`、`off`、`false` 或 `no` 关闭回收（非法值提示后跳过，不删除快照）。回收只处理 `<远端根>/snapshots/` 下符合 `日期-时间-随机串` 命名、不含本次快照、非重解析点且整棵树没有保留期内文件的目录，逐个打印核对过的路径，任一步出错即停止并保留剩余快照；回收失败只提示，不改变构建退出码。需要长期留存的验收证据请在回收前回传本地 `build/wbuild/`。文档里的命令是操作方法，不是本次执行记录。

## 令牌生成与 golden 检查

```bash
bash gradlew :dusk-ui:exportDesignTokens :dusk-ui:checkDesignTokens --no-daemon --stacktrace
bash gradlew :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck --no-daemon --stacktrace
```

输出为 Neutral 亮/暗 × normal/high-contrast 的通用 JSON 与 Tokens Studio legacy，8 JSON + manifest；单份默认 158 叶子，单位/格式见[令牌](ui/tokens.md)。两次独立导出逐字节比较，文件不得含时间、绝对路径或随机值。checkDesignTokens 单独执行不生成修复输出，正常 export/check 都不覆写 src golden。

| 内容 | 工程内路径（回传时前置 build/wbuild/<snapshot>/） |
| --- | --- |
| 库当前双格式输出 | dusk-ui/build/outputs/design-tokens/ |
| 库检查报告 | dusk-ui/build/reports/design-tokens/ |
| 库审核基线 | dusk-ui/src/test/resources/design-tokens/（源码基线） |
| studio 独立输出 | scripts/fixtures/consumer-ui-studio/build/outputs/ui-studio-tokens/ |
| studio 导出结论 | scripts/fixtures/consumer-ui-studio/build/reports/consumer-ui-studio-token-export.json |
| studio 独立基线 | scripts/fixtures/consumer-ui-studio/src/test/resources/{skin-generic,skin-tokens-studio}.json |

不要把生成目录改成手工来源。出现漂移先定位 Kotlin 皮肤/解析/量化输入差异，再审候选；仅在明确授权且逐项审阅后人工更新相应 golden，不以同步 golden 代替发现缺陷。Tokens Studio 的实际插件导入尚未验证，JSON 结构/投影通过不代表插件或 Figma 字体可用。

## 视觉录制、审图与 verify

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core \
  assembleDebug verifyCurrentSourceDependency testDebugUnitTest --no-daemon --stacktrace
bash gradlew -p scripts/fixtures/consumer-ui-studio \
  assembleDebug verifyCurrentSourceDependency testDebugUnitTest --no-daemon --stacktrace
```

全套 core 16 项/8 图，studio 36 项/16 图。严格视觉只接受 Windows；Linux 跑对应非视觉类，不能把 Windows 图当 Linux 像素基线。要建立候选时：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core -PrecordUiCore=true \
  testDebugUnitTest --tests '*UiCoreVisualTest' --no-daemon --stacktrace
bash gradlew -p scripts/fixtures/consumer-ui-studio -PrecordUiStudio=true \
  testDebugUnitTest --tests '*UiStudioVisualTest' --no-daemon --stacktrace
```

recordUiCore/recordUiStudio 是属性，不是任务。候选分别在 build/outputs/ui-core-screenshots/、ui-studio-screenshots/；它们不自动覆盖各夹具 src/test/screenshots/。检查全部图的文本截断/方向/大字号/状态/触控/对比度、玻璃降级说明与动效指定帧，审阅后人工替换，再去掉录制属性执行对应 VisualTest verify。studio 固定 390×760、API34、en-US、UTC；精确 16 文件名见[验证集合](ui/verification.md)。

必须查看 JUnit/HTML、build/test-results/roborazzi/results/ 与 build/reports/ui-studio-visual/。每图 JSON unchanged、XML pixelDifferences=0/changed:false、逐图模式 verify/Windows/源基线摘要及参数匹配才可通过。录制模式 passed 不代表比对通过；不能自动接受新图或提高像素阈值。静态玻璃预览 effectsEnabled=false，不能据此宣布真机 GPU 实时模糊通过。

## 边界、Python 与候选门禁

可在 Mac 做下列轻量只读检查：

```bash
python3 scripts/check_ui_boundaries.py
python3 scripts/doc_snippets.py --check
python3 scripts/check_translations.py
git diff --check
```

脚本单测的临时目录统一经 `scripts/recycle.py` 送入系统回收站（macOS 用 `trash`，Linux 用 `gio trash`，Windows 用系统文件操作强制送入回收站；类 Unix 缺少回收工具时移入回收站目录），不再永久删除，可直接运行，无需外部包装：

```bash
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
```

上方命令不触发 Gradle。Gradle 侧 `clean` 与候选仓库清空同样走 `buildSrc` 的 `BuildRecycle`：回收不可用时任务失败并保留目录，不降级为永久删除。Windows 不使用 `SendToRecycleBin`：它在 SSH、服务等非交互会话里会被系统静默降级为永久删除（2026-12-24 在构建机实测，原路径消失而回收站无对应条目）。脚本与构建任务统一经 `IFileOperation` 的 `FOFX_RECYCLEONDELETE` 强制送入回收站，回收不可用时操作失败、目录保留（同日在构建机实测，条目进入回收站）。

与 CI 相同的 Linux 非视觉选择如下；只能在对应 Linux runner 产 linux 平台证据，Windows 本地通过不能改名冒充：

```bash
bash gradlew -p scripts/fixtures/consumer-ui-core assembleDebug verifyCurrentSourceDependency testDebugUnitTest \
  --tests '*UiCoreContractTest' --tests '*UiCoreInteractionTest' --tests '*UiCoreScopeAccessibilityTest' --no-daemon --stacktrace
bash gradlew -p scripts/fixtures/consumer-ui-studio assembleDebug verifyCurrentSourceDependency testDebugUnitTest \
  --tests '*UiStudioThemeContractTest' --tests '*UiStudioPreviewTest' \
  --tests '*UiStudioInteractionTest' --tests '*UiStudioTokenExportTest' --no-daemon --stacktrace
```

`scripts/ui_fixture_evidence.py` 为两平台收集/复验共用入口；带 --module 收集，不带验证现有目录。例如 Linux studio 先只运行四个非视觉类，随后：

```bash
python3 scripts/ui_fixture_evidence.py --fixture studio --platform linux \
  --commit "$GITHUB_SHA" --module scripts/fixtures/consumer-ui-studio \
  --output candidate-evidence/reports/consumer-ui-studio/linux
python3 scripts/ui_fixture_evidence.py --fixture studio --platform linux \
  --commit "$GITHUB_SHA" --output candidate-evidence/reports/consumer-ui-studio/linux
```

Windows 只收对应 VisualTest 精确集合。完整候选由受控 workflow 产生，目录如下：

- reports/consumer-ui-core/{linux,windows}/ 与 reports/consumer-ui-studio/{linux,windows}/：各平台 evidence.json、依赖正反例、JUnit/HTML；Windows 含基线/Roborazzi/逐图记录；studio Linux 含双格式令牌及结论。
- reports/runtime-observe/：主库独立宿主 Debug/Release APK、两变体依赖和精确 80/2 项单测；不是 UI 夹具传递主库的替代证据。面板格式化、布局、分区与反馈用例属于主库常规单测，不在此子集内。
- reports/consumer/：原双制品归档消费与 R8 证据，不能用源码夹具替换。
- repository/：原两个制品；manifest.json 为 release_gate schema 3（含 performance 证据），不新增发布制品。

候选需要同一完整提交、同一次 workflow 的 Linux/Windows 证据；release_gate record/verify/authorize-tag 均核 uiConsumers/runtime/performance、文件集合、摘要、精确测试集合、零失败/错误/跳过及视觉/令牌语义。旧 schema（schema=1/2）、缺证、错平台、非 verify、其它 run/SHA 或下载后篡改均拒绝。不得手填 passed 绕过原始报告。实际 release 仍需原人工审批与标签授权；本文不授权提交、推送或发布。

下载同一 run 的完整候选后，可只读复验发布清单。candidate_version 须预先设为已核对的候选版本，并与根 PUBLISH_VERSION 一致。当前二者均为 2.11.5。

```bash
python3 scripts/release_gate.py verify --root candidate-evidence \
  --manifest candidate-evidence/manifest.json --commit "$GITHUB_SHA" --version "$candidate_version"
```

performance_gate.py 的完整 CLI 同时要求双 AAR、示例 Release APK/Baseline Profile 和两组原始启动采样，不能只有 AAR 就宣称完整性能门禁通过。准备好实际回传目录后，以 library_snapshot/example_snapshot 指向对应根目录、benchmark_reports 指向基准报告目录：

```bash
python3 scripts/performance_gate.py --library-root "$library_snapshot" \
  --example-root "$example_snapshot" --reports "$benchmark_reports"
```

复验本文命令不默认执行上述产物门禁，也不运行 verifyCandidate/publish；库的候选任务有清理副作用，执行前须另核获准入口与回收约束。

## 运行面板自扰与零激活排查

在同一设备/构建/合成数据/操作序列下，分别测隐藏面板、打开性能区、暂停采样三组；固定预热、时长、帧路径和后台负载，保存时间窗与原始数值。不把含面板开销的数据直接与不同业务路径对比。切区/后台/退出应清空性能窗口与显露状态，恢复不补录暂停帧。实际长时功耗与帧开销尚未验，不能凭窗口存在推出预算达标。

Release 检查顺序：先核依赖确为 Release 主库与正确源码；再检查 DEBUG_TOOLS=false，DuskDebug.enabled/captureActive=false、面板无节点、存储/网络创建数 0、文件集和 dusk 命名线程不增；最后运行 performance_gate 的真实 Release AAR 字节码/体积检查，确认空入口存在且真实 observe 模型/采集类未进入 AAR。ABI 存在和零激活是两项要求，不能删除公开符号来“修复”。具体主库命令：

```bash
bash gradlew :dusk:testDebugUnitTest :dusk:testReleaseUnitTest :dusk:lintDebug \
  :dusk:assembleRelease :dusk:verifyPackageBoundaries :dusk:duskApiCheck --no-daemon --stacktrace
bash gradlew -p scripts/fixtures/consumer-runtime-observe assembleDebug assembleRelease --no-daemon --stacktrace
```

真机/模拟器交互按现有设备租约与 ARTEMIS 流程执行；不占用他人设备。读 IO 两秒是预算，不能强杀单个系统调用；API26–29 复制 fd 无 CLOEXEC、部分目录竞态和取消交错未穷尽，详见[运行观测](dusk-2.11-runtime-observation.zh-CN.md)。

## 故障分类与敏感数据

| 现象 | 优先核对 |
| --- | --- |
| 设备/runner 不可用 | 租约、串口、API、窗口/字体/时区、工具链与真实退出状态；不要重录图掩盖环境差异 |
| 令牌 golden 漂移 | 源码输入、两格式/profile、schema/coverage、规范字节与两次导出；先看报告再审基线 |
| 截图失败 | 是否 Windows/verify、精确图集合、源摘要、文字/布局及 _compare/_actual 原图；不改阈值 |
| Release 出现观测或资源创建 | 变体/依赖解析、常量与空实现、真实 AAR 门禁；不是开关默认值问题 |
| 依赖门禁拒绝 | 唯一直接 UI 请求、同一 included build、UI→主库传递边、两 configuration、6 负例报告 |
| 候选证据缺失/摘要不符 | 本次 run/SHA、两平台 producer 成功、artifact 下载、schema 3、performance 证据、原始 XML 与文件集合 |

日志、截图、诊断只能使用合成数据；默认遮罩仍露库表/键名，不视为匿名化。不要把真实原始值、请求头/正文、凭据写进日志、截图、命令参数或提交；新面板显隐只会话内存，退出/后台/停用恢复，不提供复制导出。既有 2.7 导出能力按历史文档单独审阅，不能外推为新面板功能。

2.11.0 与 2.11.1 已随发布候选完成合流后 Gradle、设备回归与远端 CI/release 验证。[2.11.2](release.md#2112--2026-12-25) 和 [2.11.3](release.md#2113--2026-12-25) 的设备回归与发布工作流均已通过；2.11.4 与 2.11.5 的发布记录见[发布记录](release.md#2115--2026-12-29)。Tokens Studio 插件导入、真机 GPU、长时功耗仍属未验，结果须由后续实际证据补齐。
