# 1.3 页面状态与任务管理前置验证记录

日期：2026-12-04；基线：master@29d49fc03a790bdebf1431bcbe57cccb7c1406bf。范围为语义规范、旧入口真实页面与候选设计，不实现新公开接口。

## 一、执行摘要与范围

新增状态逻辑测试 11 项、真实页面控件测试 4 项，共 15 项通过；已有意图模型、回调取消与页面生命周期专项回归共 24 项通过。总计 39 项，失败 0、错误 0、跳过 0。公开接口校验与主示例调试安装包构建通过。

这些通过表示代码如实复现旧行为，**不表示旧接口已经解决搜索过期、刷新重复或区域加载问题**。未改发布模块的生产源码、接口快照、发布配置和版本号；未提交、未推送、未打标签、未发布、未触发远端流水线；不涉及其他项目。

## 二、改动与必要接线

| 文件 | 入口行 | 说明 |
|---|---:|---|
| docs/state-task-semantics.zh-CN.md | 1、7、32、46、54 | 现有语义、所有权、静态证据与真实缺口 |
| docs/state-effect-task-strategy-design.zh-CN.md | 1、22、109、147、156、179、208、281 | 候选签名、策略、调度与缓冲、生命周期、兼容、数据库与审阅决策 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/ScenarioRepository.kt | 12 | 本地确定性延迟数据源与自行取消入口 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/SearchScenario.kt | 13、33 | 旧意图请求和实际页面状态归约 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/RefreshScenario.kt | 8 | 旧回调流刷新，无默认去重 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/ParallelScenario.kt | 15 | 业务保留区域结果、错误，观察旧全局状态 |
| examples/modules/app/src/main/java/com/lzq/dusk/statetask/StateTaskScenariosActivity.kt | 20、46、77、85 | 三个场景的真实控件、模型与观察接线 |
| examples/modules/app/src/test/java/com/lzq/dusk/statetask/StateTaskLegacyBehaviorTest.kt | 35 | 11 项状态逻辑及旧语义断言 |
| examples/modules/app/src/test/java/com/lzq/dusk/statetask/StateTaskScenariosPageTest.kt | 31 | 4 项真实页面点击及文字断言 |
| examples/modules/app/build.gradle | 45、87 | 使用既有版本目录补测试依赖与虚拟机资源开关 |
| examples/modules/app/src/main/AndroidManifest.xml | 14 | 仅增加独立显式活动，不改原启动页 |
| scripts/verify_state_task_prework.py | 1 | 可执行产物与证据门禁 |

选择主示例是为了直接依赖当前 dawn 源码，避免独立渐进示例的默认公开 1.1.0 依赖与当前基线混淆。原模块没有测试依赖，因此添加既有版本目录中的单元测试框架、虚拟机环境及协程测试依赖是必要接线；没有改运行依赖与原页面默认逻辑。新活动没有启动器过滤器，显式入口为 com.lzq.dusk/.statetask.StateTaskScenariosActivity；场景只用本地延迟数据源，不依赖外部网络稳定性。

## 三、实际构建与测试命令

两次命令均通过原 bash gradlew 转发 Windows 构建机；独立快照位于同一指定根目录，均使用无常驻进程参数。以下命令在仓库根执行，未使用本机构建模式。

### 1. 新消费者与安装包

```bash
WBUILD_ROOT=C:/dev/DuskMVX-state-task-1.3 WBUILD_LOG=build/wbuild/state-task-1.3-cases.log bash gradlew :examples:modules:app:testDebugUnitTest --tests "com.lzq.dusk.statetask.*" :examples:modules:app:assembleDebug --no-daemon
```

结果：通过，退出码 0，构建任务记录为 121 项执行。开始 09:10:33，报告回传结束 09:12:46。报告根目录为 build/wbuild/20261204-091033-e9d4aac1/。

| 测试类 | 通过 | 失败／错误／跳过 |
|---|---:|---|
| com.lzq.dusk.statetask.StateTaskLegacyBehaviorTest | 11 | 0／0／0 |
| com.lzq.dusk.statetask.StateTaskScenariosPageTest | 4 | 0／0／0 |

原始结果：报告根目录的 examples/modules/app/build/test-results/testDebugUnitTest/TEST-com.lzq.dusk.statetask.StateTaskLegacyBehaviorTest.xml 及 TEST-com.lzq.dusk.statetask.StateTaskScenariosPageTest.xml；可视报告在 examples/modules/app/build/reports/tests/testDebugUnitTest/index.html。

安装包：同一报告根目录下 examples/modules/app/build/outputs/apk/debug/com.lzq.dusk1.1.0_debug.apk。文件名沿用原配置，不代表本轮发布了新版本。未安装到设备。

### 2. 旧模型专项回归与接口检查

```bash
WBUILD_ROOT=C:/dev/DuskMVX-state-task-1.3 WBUILD_LOG=build/wbuild/state-task-1.3-regression-api.log bash gradlew :dawn:testDebugUnitTest --tests com.lzq.dawn.mvi.view.v.BaseMviViewModelTest --tests com.lzq.dawn.mvvm.vm.MvvmCancellationTest --tests com.lzq.dawn.lifecycle.PageLifecycleTest :dawn:dawnApiCheck --no-daemon
```

结果：通过，退出码 0，77 项任务执行。开始 09:15:42，报告回传结束 09:17:34。报告根目录为 build/wbuild/20261204-091542-115cb1bb/。

| 测试类 | 通过 | 失败／错误／跳过 |
|---|---:|---|
| com.lzq.dawn.mvi.view.v.BaseMviViewModelTest | 11 | 0／0／0 |
| com.lzq.dawn.mvvm.vm.MvvmCancellationTest | 4 | 0／0／0 |
| com.lzq.dawn.lifecycle.PageLifecycleTest | 9 | 0／0／0 |

原始结果：该报告根目录的 dawn/build/test-results/testDebugUnitTest/TEST-各完整测试类名.xml；可视报告在 dawn/build/reports/tests/testDebugUnitTest/index.html。实际生成接口为 dawn/build/abi/generated/dawn.api，dawnApiCheck 已比较并通过；本轮未运行接口更新任务，没有改写基线快照。

构建中的平台弃用与构建工具弃用警告仍存在，未当作失败，也未借机改无关配置。本轮没有构建或测试失败，不存在失败后削弱断言的记录。

### 3. 产物门禁

```bash
python3 scripts/verify_state_task_prework.py --case-report build/wbuild/20261204-091033-e9d4aac1 --regression-report build/wbuild/20261204-091542-115cb1bb --output .claude/workflow/evidence/state-task-1.3/gate.json
git diff --check
```

门禁检查真实非空测试集合、零失败错误跳过、缺口测试名、安装包存在、源码与实跑快照摘要一致、接口生成结果一致、指定基线未移动、发布模块及配置无改动、无暂存，以及三份文档和场景文件存在。运行结果与文件摘要保存在 .claude/workflow/evidence/state-task-1.3/gate.json，标准输出保存在同目录 gate.log；不是只在文档里约定的门禁。

## 四、三个消费者的实际缺口证据

以下均为实跑通过的**现状断言**，用例保留旧入口作为后续新策略迁移对照。

| 场景 | 测试及源码行 | 实际断言 |
|---|---|---|
| 搜索 | StateTaskLegacyBehaviorTest.kt:49 | searchSlowAOverwritesFastBWhileInputStillB：B 先完成时显示 B；A 后完成时输入仍为 B、显示结果查询却为 A；请求列表确为 [A,B] |
| 搜索页面 | StateTaskScenariosPageTest.kt:47 | searchControlsDisplayStaleAAfterFastB：真实控件先显示 B，最终文字同时包含当前输入 B 与显示结果 A |
| 重订阅 | StateTaskLegacyBehaviorTest.kt:110 | searchNewPageDoesNotReplayPreviouslyDisplayedResult：同一模型旧页面有结果、新页面结果为空、重放缓存为空 |
| 刷新 | StateTaskLegacyBehaviorTest.kt:133 | refreshRepeatedClickStartsTwoRealCollections：运行中重复调用后实际数据源收集计数=2，未完成请求数=2；第二个先完成、第一后完成仍覆盖结果 |
| 刷新页面 | StateTaskScenariosPageTest.kt:62 | refreshControlsRenderSecondRealRequestAfterDoubleClick：双击后真实页面显示第 2 次刷新完成 |
| 并行总加载 | StateTaskLegacyBehaviorTest.kt:188 | parallelFirstSuccessEndsGlobalLoadingWhileOtherRegionStillPending：基础状态已 Success，右区请求仍未完成 |
| 并行区域错误 | StateTaskLegacyBehaviorTest.kt:208 | parallelRegionErrorIsBusinessOwnedAndGlobalErrorCanBeOverwritten：右区失败后总状态 Error，左区后成功将其改为 Success，但业务保存的右区错误仍存在 |
| 并行独立取消 | StateTaskLegacyBehaviorTest.kt:227 | parallelSourceCancellationIsNeutralButResetsGlobalLoadingWithSiblingRunning：数据源左区已取消、右区仍未完成，总状态已 Default，左右业务错误均为空 |
| 并行页面 | StateTaskScenariosPageTest.kt:74、91 | 总状态先成功且左区未呈现；取消左区后回空闲；右区错误能独立呈现，而后左区成功覆盖总状态 |

测试文件完整目录为 examples/modules/app/src/test/java/com/lzq/dusk/statetask/。取消左区使用数据源自行维护的取消能力，**并非旧框架入口能返回单任务句柄**；此区别已在代码、页面文案和语义规范中明确。受控数据源只替代外部请求及完成时序，所有断言仍经过真实公开旧入口和页面归约器。

其他正常与异常路径：单次搜索、失败后手动重试、单次刷新、离线保留缓存、宿主释放时两个区域收集结束，均有实际断言。没有把注释、缺少接口或单纯编译当作缺口的动态证据。

## 五、静态核对清单

| 核对项 | 结论与证据 |
|---|---|
| 意图默认并发 | 每次请求独立启动协程；BaseMviViewModel.kt:75–80 |
| 意图输出与背压 | 零重放、零容量通道、等待消费确认、全局锁；AcknowledgedIntentFlow.kt:33–42、63–79 与 BaseMviViewModel.kt:116–123 |
| 意图加载 | 已有内部状态流和活动请求计数，不将提前结束问题错误归给它；BaseMviViewModel.kt:32–37、109–112 |
| 回调全局状态 | 单一可变基础状态，无任务计数；BaseMvvmViewModel.kt:32–36、38–87 |
| 取消回报 | 意图取消无成功错误，回调取消写默认并继续抛出；BaseMviViewModel.kt:97–98、BaseMvvmViewModel.kt:53–55、79–81 |
| 生命周期 | 页面收集与绑定归页面或视图，模型寿命由实际存储宿主决定；具体完整路径见语义文档 |
| 响应式流释放 | 订阅释放句柄未保存、未返回，未静态发现自动清理路径；BaseMvvmViewModel.kt:89–145，仅静态结论 |
| 数据库事务 | 现有同步事务封装不能直接容纳挂起访问器；DawnRoomDatabase.kt:24–27 与 BaseDao.kt:18–33，当前横幅查询为 Dao.kt:20–30 |
| 发布边界 | dawn 生产源码与接口、构建版本配置零差异；实际接口检查通过 |

框架缩写文件的完整路径、行号和能力边界集中在 [语义规范](state-task-semantics.zh-CN.md)，没有把静态推导标作设备实跑。源码图工具先于精确读取执行；三个场景脚本已经执行，场景解析没有找到本项目映射，版本检查一致。全局记忆扫描报告其他项目的一条 129 天旧记忆 duola-server-storage-budget.md，因不属于本任务没有修改或删除。

## 六、资源收尾与证据保留

构建只创建一个 Orca 实时终端，句柄及关闭回执见 .claude/workflow/evidence/state-task-1.3/terminal-cleanup.json，已确认关闭并终止终端进程。未启动设备、应用运行进程、日志跟随循环或临时服务。

两个远端快照完成报告回传后，先打印并核对 C:/dev/DuskMVX-state-task-1.3 的真实路径及精确快照列表，再检查匹配隔离路径的活动构建进程为 0，最后通过系统回收站回收整个本轮隔离根目录，确认原路径不存在。命令、原始输出与退出码均保存在 build/wbuild/state-task-1.3-cleanup.log；没有使用永久删除命令。

本地两个报告根目录、源码归档及摘要、测试原始结果、安装包与门禁输出作为审阅证据保留；不把它们当无人维护的后台资源。本轮项目工作流清单在 .claude/workflow/state-task-1.3-E2-实现清单.md。

## 七、未运行与剩余风险

- 未运行真机或模拟器安装、界面布局截图、系统返回栈和旋转交互；页面证据来自本地虚拟机测试，不能代表设备视觉验收。
- 未运行框架全量测试、独立渐进消费者全集、发布构建、发布任务、远端流水线和旧二进制不重编译运行。当前框架代码零修改并通过相关专项回归与接口检查，但不把未运行的集合记通过。
- 新 State/Effect 与任务策略只有文档签名，未编译、未实现、未执行新入口的并发、线程、关闭及 Java 桥接验证；D1–D10 仍待独立审阅。
- 数据库协作只设计，缓存到网络到事务到状态的完整新链路、事务回滚与取消均未实跑。
- 没有生产网络、性能压力或长期内存证明；可重复本地数据源只证明旧入口的实际交错行为。业务可自行加上游过滤和协调器，本轮缺口不等同于这些能力完全不可实现。

已完成【大哥】
