# 1.3 页面状态与任务管理实现验证记录

日期：2026-12-04；代码基线：master@29d49fc03a790bdebf1431bcbe57cccb7c1406bf。用户在前置任务完成后明确要求进入开发，本页记录这个后续阶段；前置报告继续保留为历史证据。

## 一、当前结论

本轮订阅顺序阻塞修复后，框架单元测试全量 525 项、主示例消费者单元测试 41 项、构建机安卓模拟器设备测试 12 项，共 578 项实际通过，失败 0、错误 0、跳过 0。框架与示例单测快照完成公开接口检查、示例调试包和设备测试包构建；设备测试使用另一份相同源码摘要的修复后快照重跑。全部构建与测试运行于构建机，不是开发机本地构建。

第二至九节保留初始实现阶段的 577 项历史记录；本轮修复以第十节和 .claude/workflow/evidence/state-task-1.3-fix/ 下的证据为准。

新增入口组合到现有模型，不改旧请求、页面或状态类。初始实现新增 10 个公开类型，所有旧接口块保留；本轮修复的公开接口增量为零，320 个既有类文件逐项字节比较相同。不自动提交、推送、打标签、发包或改版本常量。

## 二、改动与入口行号

| 文件 | 入口行 | 内容 |
|---|---:|---|
| dawn/src/main/java/com/lzq/dawn/page/PageContracts.kt | 9、15、21、38、59、78 | 两个薄接口、三种策略、快照、任务上下文与句柄 |
| dawn/src/main/java/com/lzq/dawn/page/PageController.kt | 31 | 独立控制器、代次守卫、按身份清理、宿主寿命与取消 |
| dawn/src/main/java/com/lzq/dawn/page/TransientEffectFlow.kt | 15 | 零容量、无重放且可独立取消的内部广播 |
| dawn/src/test/java/com/lzq/dawn/page/PageControllerTest.kt | 45、145、466、488、516 | 38 项状态、策略、输出、取消、调用方超时及竞争断言 |
| dawn/src/test/java/com/lzq/dawn/page/PageControllerJavaTest.java | 22 | Java 真实构造与新接口调用 |
| dawn/api/dawn.api | 搜索 com/lzq/dawn/page | 由实际归档生成的 10 个新增类型，旧块不变 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/ManagedScenarios.kt | 24 | 组合旧回调模型的新搜索、刷新与区域并行 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/ManagedScenariosActivity.kt | 22 | 真控件、生命周期收集、恢复输入和新旧入口跳转 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/CachedBannersViewModel.kt | 30 | 缓存展示、事务替换、离线保留与不可变呈现 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/CachedBannersActivity.kt | 20 | 复用现有网络与数据库的可运行页面 |
| examples/modules/app/src/test/java/com/lzq/dusk/statetask/ManagedScenariosTest.kt | 42 | 11 项迁移、错误、生命周期及两套旧模型共存断言 |
| examples/modules/app/src/test/java/com/lzq/dusk/statetask/ManagedScenariosPageTest.kt | 32 | 5 项真实控件和重建断言 |
| examples/modules/app/src/test/java/com/lzq/dusk/statetask/CachedBannersIntegrationTest.kt | 39 | 10 项真实数据库、约束回滚、事务取消与离线断言 |
| examples/modules/app/src/androidTest/java/com/lzq/dusk/statetask/StateTaskEmulatorTest.kt | 24、25、39、51、64、78、91、107 | 9 项真实页面、新旧对照与重建断言 |
| examples/modules/app/src/androidTest/java/com/lzq/dusk/statetask/CachedBannersDeviceTest.kt | 21、35、55、69 | 3 项设备真实数据库缓存、离线与约束回滚断言 |
| examples/modules/app/build.gradle | 28、33、51、97 | 单元及设备测试接线和显式调试沙箱开关 |
| examples/modules/app/src/main/AndroidManifest.xml | 14 | 新活动注册；原启动器不变 |
| scripts/verify_state_task_1_3.py | 1 | 源码、测试、接口增量与旧字节码身份门禁 |
| docs/state-task-1.3-implementation.zh-CN.md | 1 | 使用方式、线程、缓冲、数据库与实际实现取舍 |

旧对照五个主文件与两个测试文件原样保留，前置设计继续作为唯一 E1 契约。设计文档更新了开发授权状态和终态清理同步边界，不另定义第二套接口。

## 三、实际执行命令与结果

全部构建使用 bash gradlew 转发 Windows，WBUILD_ROOT=C:/dev/DuskMVX-page-1.3，每轮独立快照，均带无常驻构建进程参数；没有本机构建或远端流水线。

### 最终全量命令

```bash
WBUILD_ROOT=C:/dev/DuskMVX-page-1.3 WBUILD_WIN=/Users/macbook/LZQ/private_project/DuskMVX/build/wbuild/state-task-1.3-win-emulator WBUILD_LOG=build/wbuild/state-task-1.3-emulator-operations.log bash gradlew :dawn:testDebugUnitTest :examples:modules:app:testDebugUnitTest :examples:modules:app:assembleDebug :dawn:dawnApiCheck :examples:modules:app:connectedDebugAndroidTest -PstateTaskSandbox=true -Pandroid.injected.device.serial=emulator-5556 -Pandroid.testInstrumentationRunnerArguments.class=com.lzq.dusk.statetask.StateTaskEmulatorTest,com.lzq.dusk.statetask.CachedBannersDeviceTest --no-daemon
```

结果：通过，退出码 0，207 项任务实际执行，构建用时 3 分 2 秒。远端执行时间为 2026-12-04T03:57:00.9624658Z 至 2026-12-04T04:00:04.0024327Z；报告回传结束为构建机时区的 12:00:11。报告根目录：build/wbuild/20261204-115608-989348d3/。

本轮专用转发入口只在调用既有 ~/.wbuild/win 时给该次远端进程设置 ANDROID_SERIAL=emulator-5556；同时用构建参数限定设备，原转发脚本不变。日志与原始设备报告均核对为 xz_api34_2、emulator-5556，没有在既有 emulator-5554 上执行本轮测试。

| 测试集合 | 通过 | 失败／错误／跳过 |
|---|---:|---|
| PageControllerTest | 38 | 0／0／0 |
| PageControllerJavaTest | 1 | 0／0／0 |
| 其余框架单元测试，包含旧意图、回调取消及生命周期回归 | 485 | 0／0／0 |
| StateTaskLegacyBehaviorTest | 11 | 0／0／0 |
| StateTaskScenariosPageTest | 4 | 0／0／0 |
| ManagedScenariosTest | 11 | 0／0／0 |
| ManagedScenariosPageTest | 5 | 0／0／0 |
| CachedBannersIntegrationTest | 10 | 0／0／0 |
| StateTaskEmulatorTest，真实安卓页面 | 9 | 0／0／0 |
| CachedBannersDeviceTest，真实安卓数据库 | 3 | 0／0／0 |

框架共 48 份原始测试类报告，位于报告根目录的 dawn/build/test-results/testDebugUnitTest/；消费者共 5 份，位于 examples/modules/app/build/test-results/testDebugUnitTest/。各自可视报告在相邻 reports/tests/testDebugUnitTest/index.html。

设备原始报告位于 examples/modules/app/build/outputs/androidTest-results/connected/debug/TEST-xz_api34_2(AVD) - 14.xml；根计数为 12，两个测试类的设备属性均为 emulator-5556。可视报告位于 examples/modules/app/build/reports/androidTests/connected/debug/index.html。

主示例安装包在 examples/modules/app/build/outputs/apk/debug/com.lzq.dusk1.1.0_debug.apk。文件名沿用原版本配置；本轮显式开关使其实际包名为 com.lzq.dusk.statetask13，仅用于调试隔离，不代表已发版。

### 门禁命令

```bash
python3 scripts/verify_state_task_1_3.py --framework-report build/wbuild/20261204-115608-989348d3 --consumer-report build/wbuild/20261204-115608-989348d3 --baseline-report build/wbuild/20261204-091542-115cb1bb --device-report build/wbuild/20261204-115608-989348d3 --device-screenshots build/wbuild/state-task-1.3-emulator-final-evidence/screenshots-final --output .claude/workflow/evidence/state-task-1.3-implementation/gate.json
git diff --check
```

门禁核对：真实非空集合、零失败错误跳过、全部新旧消费者和设备类名及计数、设备标识、源码与执行快照摘要一致、旧消费者源文件摘要不变、旧生产源码和既有测试不变、版本与转发配置不变、无暂存、旧接口块未改、新类型仅落在新包内、旧类文件字节相同，以及安装包、设备测试包、九张最终截图和文档存在。标准输出和机器可读结果保留为同目录 gate.log 与 gate.json；首次门禁 gate-first.json 仅是截图同步修正前的历史结果。

## 四、关键行为的真实断言

| 目标 | 真实证据 |
|---|---|
| 最新搜索 | ManagedScenariosTest.searchLatestCancelsSlowAAndKeepsFastB：旧句柄取消，结果保持 B；旧对照仍断言最终被 A 覆盖 |
| 忽略重复 | refreshDuplicateStartsExactlyOneCollectionAndCanRunAgainAfterFinish：实际收集数一、忽略句柄未接受且不能取消原请求；旧对照仍为二 |
| 独立并行计数 | parallelFastRegionDoesNotEndOtherRegionsLoadingAndCancellationIsIndependent：快区完成后左区仍计数一，取消只影响左句柄 |
| 区域错误 | parallelRegionErrorSurvivesOtherRegionsSuccessWithoutCorruptingLoading：右区错误保留，左区成功独立更新 |
| 不合作旧任务 | PageControllerTest.latestRejectsUncooperativeOldCommitAndCountsItsPhysicalLifetime：旧更新返回假、旧效果不发、物理退出前仍计数 |
| 挂起输出取消 | latestReplacementCancelsAnEmitterWaitingForASlowSubscriber：旧任务取消，后续输出可完成，观察到一、三而没有二 |
| 屏蔽取消的业务 | cancelledTaskInterruptsEffectEvenInsideUncooperativeBusinessContext：挂起输出仍绑定真实任务，不被业务屏蔽取消永久挂住 |
| 调用方超时 | callerTimeoutInterruptsEffectAndCanRecoverWithoutCancellingWholeTask：调用方超时结束挂起投递，真实任务仍可继续完成后续工作 |
| 订阅者异常与退出 | throwingEffectSubscriberDoesNotBecomePublisherBusinessFailure、leavingEffectSubscriberDoesNotCancelThePublisherOrOtherSubscribers：发布者及其他订阅者继续 |
| 生命周期 | clearingActualViewModelStoreClosesControllerAndCancelsItsTasks、restoringInputDoesNotRestartACompletedSearch：宿主释放清理，重建不重发 |
| 先缓存后网络 | CachedBannersIntegrationTest.cachedRowsAreVisibleBeforeNetworkAndCommittedReplacementIsThenPublished：网络未返回先展示旧缓存，提交后与数据库一致 |
| 真实约束回滚 | realConstraintFailureRollsBackDeletionAndAllPartialInserts：重复主键导致事务失败，旧行和页面旧数据仍在 |
| 真实事务中取消 | cancellationInsideRealTransactionRollsBackAndIsNotBusinessFailure：查询回调有界同步点上取消，删除与插入整体回滚且不显示业务错误 |
| 离线与借用资源 | offlineErrorRetainsCacheAndDoesNotAdvanceLastSuccessTime、hostReleaseCancelsPendingNetworkButKeepsBorrowedDatabaseOpen：保留旧数据、时间和借用数据库 |

## 五、接口与旧实现身份

接口清单由 dawnApiDump 从本轮实际发布归档生成，核对旧类块没有删除或修改后原样同步至 dawn/api/dawn.api，最终 dawnApiCheck 再次通过。新增类型为两个薄接口、控制器、归约器、任务块、失败映射、上下文、句柄、策略与快照，共 10 个；不是修改旧虚拟机方法描述符。

旧对照归档为 build/wbuild/20261204-091542-115cb1bb/dawn/build/abi/dawn-classes.jar。最终归档同路径位于本轮最终报告内；门禁逐个比较原有 320 个类文件内容，不仅比较名称或公开签名。模块元数据与新增包会变化，不能把旧类相同扩张为整个归档相同。

## 六、失败历史与修复

| 日志／快照 | 实际结果 | 处理 |
|---|---|---|
| state-task-1.3-controller-first.log；20261204-093324-48923c5a | 首批核心 34 项通过 | 后续补充更严格输出竞争用例 |
| state-task-1.3-consumers-first.log；20261204-094329-8228f23f | 39 项中 1 项失败 | 关闭数据库会取消其查询作用域，不是普通读取异常；保留取消中性断言，另用真实缺表查询验证普通异常 |
| state-task-1.3-consumers-green.log；20261204-094805-cf6540f1 | 41 项通过，构建及接口生成通过 | 保留完整结果 |
| state-task-1.3-final.log；20261204-095216-46f426a7 | 框架 520 项中 1 项失败 | 新补用例发现取消挂起发送后，最新输出未完成 |
| state-task-1.3-effect-sandbox.log；20261204-095935-7246b212 | 有界等待仍超时 | 确认真实挂起，不能靠延长等待或删除断言解决 |
| state-task-1.3-broadcast-fix.log；20261204-100336-6e0c97df | 核心 37 项及消费者 41 项通过，接口检查通过 | 内部改为零容量通道广播，补订阅者退出和异常覆盖 |
| state-task-1.3-final-green.log；20261204-100718-4f5f238e | 框架 523、消费者 41 项全部通过 | 追加真实任务寿命绑定，再完整重跑 |
| state-task-1.3-release-candidate-validation.log；20261204-103736-37d3df2e | 框架 524、消费者 41 项全部通过 | 调用方超时新增断言实际通过 |
| state-task-1.3-emulator-operations.log；20261204-114356-babf728c | 单元测试 565、设备测试 12 项通过 | 后续视觉复核发现截图可能早于绘制帧；保留报告，修正测试截图同步 |
| state-task-1.3-emulator-screenshot-replay.log | 页面截图补采失败，出现 UiAutomationService 已注册及进程崩溃 | 观察工具占有独占连接；诊断后仅停止本轮模拟器上的观察进程，保留失败日志 |
| state-task-1.3-emulator-screenshot-replay-green.log | 页面 9 项重跑通过并取回截图 | 其中旧搜索图片仍呈现前一帧 B，不能作为终态 A 的图片证据；旧图片保留为采集问题记录 |
| state-task-1.3-emulator-operations.log；20261204-115608-989348d3 | 单元测试 565、设备测试 12 项最终通过 | 截图改为等待绘制帧后复制应用窗口，不再占用独占自动化连接 |

所有失败原始报告和日志保留，没有删除既有断言或降低验收。构建中的平台与工具弃用警告仍如实保留，没有借机改无关配置。

## 七、构建机模拟器与截图证据

用户追加要求使用构建机虚拟机后，本轮在空闲 xz_api34_2 上启动独立实例 emulator-5556，系统为安卓 14，主处理器架构为 x86_64，分辨率 1080×2400，密度 420。使用交互式计划任务启动无窗口实例；不改变已运行的 emulator-5554。执行环境与安装包摘要保留在 build/wbuild/state-task-1.3-emulator-final-evidence/final-execution-identity.json。

九项页面设备测试直接点击真实控件并读取页面呈现，包含六项新入口和三项旧入口。断言顺序如下：

| 设备用例 | 断言 |
|---|---|
| managedSearchKeepsBWhenSlowAWouldHaveCompleted | 结果 B、计数零，持续跨过旧 A 完成时间仍为 B |
| managedRepeatedRefreshStartsOneRequestAndCanRefreshAgain | 运行中连续两次点击只得到第 1 次结果，结束后再次点击得到第 2 次 |
| managedFastRegionKeepsLoadingUntilSlowRegionCompletes | 右区成功而左区无数据时活动计数一；左区完成后为零 |
| managedCancellingLeftDoesNotCancelRightOrReportBusinessFailure | 只取消左句柄，右区成功、左区无业务错误、活动计数零 |
| managedRightErrorSurvivesLeftSuccess | 右区错误后左区继续加载并成功，右区错误仍保留 |
| recreationKeepsStateAndDoesNotReplayEffect | 重建后保留 B 和刷新内容，活动计数零，最近一次输出恢复为空 |
| legacySearchReallyOverwritesBWithSlowAOnDevice | 先出现 B，随后显示 A，而当前输入仍为 B |
| legacyRepeatedRefreshReallyStartsTwoRequestsOnDevice | 连续两次点击实际得到第 2 次请求结果 |
| legacyFastRegionReallyEndsGlobalLoadingTooEarlyOnDevice | 右区完成且左区尚无数据时，全局状态已经成功 |

三个数据库设备用例还核对：网络未返回先展示真实缓存，成功事务后的页面与数据库行一致；离线保留旧行和旧页面数据；重复主键触发真实约束错误，删除和部分插入整体回滚。设备数据库为本轮独立内存配置，不修改应用已有数据库或调用生产网络。

运行器结束后会卸载测试应用，因此最终使用同一快照的应用包和测试包单独重跑九项页面用例，确认 OK (9 tests) 后立即取回图片；该重复执行不另计入 577 项。命令和输出位于 build/wbuild/state-task-1.3-emulator-screenshot-final.log，最终图片位于 build/wbuild/state-task-1.3-emulator-final-evidence/screenshots-final/，以 gate.json 中的摘要为准。旧目录 state-task-1.3-emulator-evidence/screenshots/ 不是最终截图证据。

实时运行日志为 build/wbuild/state-task-1.3-emulator-runtime.log。另通过 ARTEMIS 观察工具取得初始整屏并实际查看，保留为 build/wbuild/state-task-1.3-emulator-initial.jpg；窗口终态截图与控件断言分开记录。测试点击使用 performClick，不等同于验证触摸坐标、系统键盘或全部无障碍路径。

前轮实体手机上的 Flash 任务 a8b1805f-3294-401e-9947-3428bd566323 遇到服务月度额度耗尽，HTTP 429，已取消且未执行交互动作。原始 stdout.log 与 status.json 位于 /Users/macbook/tools/artemis/traces/ 下的同名任务目录；本轮没有恢复该任务、修改服务配置或声称手机完整走查通过。原 com.lzq.dusk 签名冲突后没有被卸载，沙箱仅隔离测试包。

## 八、未运行与审阅边界

- 已执行上述 12 项设备仪器测试，未执行独立渐进消费者全集、全部历史设备用例、多系统版本矩阵和长期压力验证。
- 未运行旧客户端二进制不重编译后的真实加载；已完成公开接口比较、旧类文件逐字节比较、Java 实跑和旧模型全量单测，明确区分这些证据。
- 未验证数据库页面的生产网络连通性、设备事务中取消及跨进程恢复；事务中取消已有单元集成测试，跨进程恢复原本就是非目标。
- 独立审阅尚未完成，本次实现自检不能冒充独立审阅。未改版本、未提交、未推送、未打标签、未发布。

## 九、资源收尾

收尾已完成，机器可读回执为 .claude/workflow/evidence/state-task-1.3-implementation/cleanup.json。两个本轮实时终端均返回进程已终止，当前工作区终端列表为空；运行日志连接已关闭，远端日志进程也已单独核对并结束。

本轮 emulator-5556 已正常关闭，专用计划任务与临时 15557 端口转发已移除，本地设备连接已断开。原 emulator-5554 与其他任务后续启动的 emulator-5562 保持运行；现有虚拟设备配置及测试安装产物保留，不把关闭实例扩大为删除虚拟设备。实体手机仅停止早前测试沙箱进程，保留其安装产物和原应用。常驻设备服务未停止。

远端 C:/dev/DuskMVX-page-1.3 的十个快照先核对完整路径和无活动构建后送入回收站。首次回收因模拟器日志句柄尚未释放而部分失败；再次核对无遗留进程后，剩余目录也已送入回收站，并确认原路径不存在。完整命令、失败及成功回执均保留在 build/wbuild/state-task-1.3-implementation-cleanup.log，不以永久删除绕过文件占用。

本地报告、源码归档、安装包、日志、操作脚本、初始整屏与九张最终窗口截图作为审阅证据保留；观察工具临时生成的整屏副本已送入本机回收站。最终未改版本、未暂存、未提交、未推送或发布。

## 十、独立审阅重要项修复：消除订阅顺序阻塞

本轮沿用项目已有 E1 契约，完成 E2 实现与 E3 验证。独立审阅报告为 .claude/workflow/evidence/state-task-1.3-review/design-review.zh-CN.md，原报告唯一重要项已按结构化并发交接方案修复；原始实现和原始验证证据保持可追溯。

### 改动清单与语义

| 文件 | 入口行 | 本轮改动 |
|---|---:|---|
| dawn/src/main/java/com/lzq/dawn/page/TransientEffectFlow.kt | 17、46 | 内部发送在结构化作用域内为每个订阅者启动独立子协程；保留关闭与取消后的活动状态检查 |
| dawn/src/main/java/com/lzq/dawn/page/PageContracts.kt | 14 | 接口注释明确零重放、零缓冲、并发交接、发送方背压与取消语义 |
| dawn/src/test/java/com/lzq/dawn/page/PageControllerTest.kt | 446 | 新增慢订阅者先注册的确定性用例，既有 38 项和跨语言用例均保留 |
| docs/state-task-1.3-implementation.zh-CN.md | 55 | 同步效果交接与背压实现说明 |
| docs/state-task-1.3-implementation-verification.zh-CN.md | 5、168 | 同步当前计数、命令、快照和本轮证据 |

修复前，同一事件按注册顺序逐个等待交接，先注册的慢订阅者会阻挡后注册的快订阅者。修复后，各订阅者对本条事件的接收互不依赖注册顺序，发送方的结构化作用域仍等待全部仍活跃订阅者完成交接；同一发送协程的后续事件仍须等待本次交接完成。无订阅者丢弃、零重放、零缓冲、完成交接不等于业务处理完成、订阅退出仅释放自身交接及发送方取消继续传播均保留。没有扩大公开接口，也没有引入新的实验接口。

新增用例为 PageControllerTest.effectBroadcastReachesFastSubscriberWhenSlowSubscriberRegisteredFirst。测试通过完成信号与可控调度固定注册顺序，第一条交接完成后使慢订阅者停在门闩；第二条发送时断言快订阅者已收到、慢订阅者仍未恢复、发送任务仍未结束且第三条尚未投递；释放门闩后断言双方收到完整序列且发送任务结束，不使用休眠碰运气。原有订阅退出、订阅抛错、发送取消、最新任务替换及调用方超时用例提供异常与取消分支回归。

### 实际命令与计数

以下命令均在本工作区执行，转发到 WBUILD_ROOT=C:/dev/DuskMVX-page-1.3-fix，未触发远端持续集成。

```bash
WBUILD_ROOT=C:/dev/DuskMVX-page-1.3-fix WBUILD_GC=0 WBUILD_LOG=.claude/workflow/evidence/state-task-1.3-fix/red-operations.log bash gradlew :dawn:testDebugUnitTest --tests com.lzq.dawn.page.PageControllerTest.effectBroadcastReachesFastSubscriberWhenSlowSubscriberRegisteredFirst --no-daemon

WBUILD_ROOT=C:/dev/DuskMVX-page-1.3-fix WBUILD_GC=0 WBUILD_LOG=.claude/workflow/evidence/state-task-1.3-fix/green-operations.log bash gradlew :dawn:testDebugUnitTest :examples:modules:app:testDebugUnitTest :dawn:dawnApiCheck :examples:modules:app:assembleDebug :examples:modules:app:assembleDebugAndroidTest -PstateTaskSandbox=true --no-daemon

WBUILD_ROOT=C:/dev/DuskMVX-page-1.3-fix WBUILD_GC=0 WBUILD_WIN=/Users/macbook/LZQ/private_project/DuskMVX/build/wbuild/state-task-1.3-fix-win-emulator WBUILD_LOG=.claude/workflow/evidence/state-task-1.3-fix/device-build-operations.log bash gradlew :examples:modules:app:connectedDebugAndroidTest -PstateTaskSandbox=true -Pandroid.injected.device.serial=emulator-5556 -Pandroid.testInstrumentationRunnerArguments.class=com.lzq.dusk.statetask.StateTaskEmulatorTest,com.lzq.dusk.statetask.CachedBannersDeviceTest --no-daemon
```

设备入口是本轮临时脚本，仅在调用既有 ~/.wbuild/win 时设置 ANDROID_SERIAL=emulator-5556，没有修改仓库转发配置；脚本副本保留在本轮证据目录，临时执行副本在收尾时回收。

| 轮次与集合 | 通过 | 失败 | 错误 | 跳过 | 未运行 |
|---|---:|---:|---:|---:|---:|
| 修复前新增用例，预期复现 | 0 | 1 | 0 | 0 | 0 |
| 修复后框架全集 | 525 | 0 | 0 | 0 | 0 |
| 其中控制器测试 | 39 | 0 | 0 | 0 | 0 |
| 其中跨语言测试 | 1 | 0 | 0 | 0 | 0 |
| 示例消费者单测 | 41 | 0 | 0 | 0 | 0 |
| 设备页面 StateTaskEmulatorTest | 9 | 0 | 0 | 0 | 0 |
| 设备数据库 CachedBannersDeviceTest | 3 | 0 | 0 | 0 | 0 |

修复前快照 20261204-134630-07d542db 退出码 1，在第 477 行“快订阅者收到第二条”的断言准确失败。修复后单测与构建快照 20261204-134916-9f220057 退出码 0，206 项任务实际执行、用时 2 分 32 秒，接口检查和两个调试包构建通过。设备快照 20261204-135417-0ac8f1c2 退出码 0，142 项任务实际执行、用时 1 分 54 秒，原始设备报告确认 xz_api34_2(AVD)、Android 14、emulator-5556；设备运行日志结束于 12 tests, 0 failed, 0 ignored。本轮指定的检查没有未运行项。

### 门禁与证据

```bash
PYTHONDONTWRITEBYTECODE=1 python3 .claude/workflow/evidence/state-task-1.3-fix/verify_fix.py --red build/wbuild/20261204-134630-07d542db --green build/wbuild/20261204-134916-9f220057 --device build/wbuild/20261204-135417-0ac8f1c2 --previous build/wbuild/20261204-115608-989348d3 --baseline build/wbuild/20261204-091542-115cb1bb
git diff --check
```

本轮专用门禁复用原门禁的原始测试报告解析，不修改旧阶段固定 38 项的历史门禁脚本；同时检查旧 524 个框架用例完整保留、仅新增指定用例、39 项控制器及 1 项跨语言测试、41 项消费者与指定 12 项设备集合、修复后两个快照与当前源码摘要一致、实际构建命令与设备限定、两个安装包存在、320 个旧类字节身份和未改发布配置。

本轮公开接口快照新增／删除条目均为 0；修复前快照、当前 dawn.api 与实际生成结果的摘要均为 bb2194d372074305f2c4c5f006b36f7f8f852907165d10352974f9afcad4a9c3。相对于提交基线原有的 10 个新增类型仍属于初始实现，本轮没有改动其快照。

证据根目录为 .claude/workflow/evidence/state-task-1.3-fix/：red-build.log 与 red/ 保存预期失败；green-build.log、green/ 和 dawn-generated.api 保存全量单测与接口证据；device-build.log、device/、device-operations.log 与 runtime.log 保存本轮设备执行；gate.json 与 gate.log 保存机器可读门禁结果及输出；cleanup.json 与 cleanup.log 保存资源收尾回执。完整源码归档、构建报告和安装包在对应 build/wbuild/ 快照目录中保留。

### 本轮验证边界与收尾

本轮未新增人工视觉走查、截图采集、其他系统版本、多设备矩阵、长期压力测试或旧客户端免重编译加载测试；没有把历史截图作为本轮证据。设备页面与数据库行为由本轮实际执行的仪器测试断言验证；全部要求执行的测试均已重跑。

本轮修改保持未暂存、未提交、未推送；没有打标签、发包、改变版本或发布配置，也未涉及 DuskKMP。本轮两个最终实时终端、日志连接、模拟器实例与专用计划任务均已关闭，确认活动自有进程为零；原 emulator-5554 仍在线，既有虚拟设备配置保留。隔离目录经回收站接口清理，首次调用曾报告文件短暂占用，随后复核原路径已不存在；失败与最终状态均保留在 cleanup.log 和 cleanup.json 中。本地临时设备入口已送入废纸篓，验收证据继续保留。
