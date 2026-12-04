# 旧页面状态与任务语义规范

日期：2026-12-04。代码基线：master@29d49fc03a790bdebf1431bcbe57cccb7c1406bf。本文规范现有行为，不宣称已实现 1.3 接口；本轮不修改框架源码及公开接口。

证据等级：**静态**表示直接核对源码；**实跑**只指验证记录中列出的测试及原始报告。未运行的设备行为、跨进程恢复与压力表现不能从静态结论推导为通过。旧项目说明中关于丢弃最新输出、缺少测试和标准包装脚本的描述已落后于本基线，以下以当前源码为准。

## 一、现有意图模型

| 主题 | 静态结论 | 代码证据 |
|---|---|---|
| 输入与任务启动 | 输入直接同步调用子类处理方法；每次流请求另外启动视图模型协程。默认允许并发，不存在按关键词去重、替换或串行请求队列 | dawn/src/main/java/com/lzq/dawn/mvi/view/v/BaseMviViewModel.kt:61、75、80 |
| 输出入口 | 挂起回调和只读共享流都消费同一条输出；输出不是可读取的最新页面快照 | 同上:46、68 |
| 请求顺序 | 每次请求依次输出加载、每个值的结果、正常结束的成功；流异常输出错误，取消不输出错误或成功 | 同上:83–108 |
| 结果载荷 | 意图的状态可变，结果状态是全局单例且载荷为可变任意类型；必须在消费回调内复制业务值，不能把该对象当不可变快照长期保存 | 同上:86–93；dawn/src/main/java/com/lzq/dawn/mvi/view/i/BaseMviIntent.kt:12；dawn/src/main/java/com/lzq/dawn/base/state/BaseViewState.kt:45–47 |
| 背压 | 每个活动订阅者使用零容量通道，发送还等待每个回调消费确认。慢消费者会阻塞生产者；全局输出互斥锁还会背压其他视图模型。这是现有能力及代价，不是 1.3 新增的丢弃策略 | dawn/src/main/java/com/lzq/dawn/mvi/view/v/AcknowledgedIntentFlow.kt:33–37、63–79；BaseMviViewModel.kt:116–123 |
| 无订阅者与重放 | 发送时取活动订阅者快照；没有订阅者时不保留事件。重放缓存始终为空；重订阅不会补发结果、错误或成功 | AcknowledgedIntentFlow.kt:42、65、78 |
| 内部加载状态 | 单独持有可恢复布尔状态及活动请求计数；请求最后退出时才归为空闲。该属性是模块内部属性，消费者不能把它当现有公开页面状态接口 | BaseMviViewModel.kt:32–37、81–82、109–112 |
| 错误映射 | 视图状态异常映射到 -2，其他普通异常映射到 -1；消息取原异常消息。没有业务错误码透传或自动重试 | BaseMviViewModel.kt:97–108；BaseViewState.kt:30–34 |
| 取消与句柄 | 重新抛出取消异常，并在结束清理中回收加载计数；请求函数返回空值，未返回单请求任务句柄。调用方可自己在上游引入取消，但这不是框架入口返回的能力 | BaseMviViewModel.kt:75–80、97–98、109–114 |
| 宿主释放 | 请求是视图模型作用域的子任务；页面输出收集单独归页面生命周期。销毁视图取消输出收集不等价于清空视图模型 | BaseMviViewModel.kt:3–4、80；BaseMviActivity.kt:40–74；BaseMviFragment.kt:46–90 |

上表中缩写文件名均位于 dawn/src/main/java/com/lzq/dawn/mvi/view/v/，状态文件另有完整路径。

### 页面基类的实际边界

**静态**：活动在根内容准备时先装载绑定并建立输出收集，回调先执行业务呈现、后处理默认加载或错误提示；片段在当前视图创建后订阅，并在视图销毁时取消输出任务、清除绑定。默认目标为创建态，直接收集直至销毁；明确选择启动态才走重复生命周期收集。证据：dawn/src/main/java/com/lzq/dawn/mvi/view/v/BaseMviActivity.kt:40–85；BaseMviFragment.kt:46–102；IBaseMviView.kt:35–42。

**静态**：只有继承标准视图模型基类时，页面才额外消费内部加载计数状态；仅实现旧接口的自定义模型依然以加载、成功、错误事件控制提示。默认创建态在后台仍可能消费一次性事件；不能把“没有重放”等同于“只在前台触发”。证据：BaseMviActivity.kt:58–61、77–85；BaseMviFragment.kt:66–69、93–102。

**已有回归实跑范围**：验证记录列出本轮执行的 BaseMviViewModelTest 与 PageLifecycleTest；其原始报告可确认不重放、慢消费确认、加载计数和生命周期相关用例。对当前新增页面只做本地虚拟机页面断言，未运行设备。

## 二、现有回调模型

| 主题 | 静态结论 | 代码证据 |
|---|---|---|
| 观察与状态持有 | 对外直接返回可变观察数据；基类只持有基础状态，不持有类型化业务页面数据。业务能通过自建观察数据保存内容，这本来就是现有可行方案 | dawn/src/main/java/com/lzq/dawn/mvvm/vm/BaseMvvmViewModel.kt:29–36；IBaseMvvmViewModel.kt:16–28 |
| 流入口 | 两个重载均每次启动新协程；起始写加载，正常完成写成功，异常写错误。没有并发计数，任何一个请求完成或取消均可覆盖整页状态 | BaseMvvmViewModel.kt:38–87 |
| 调度 | 协程由视图模型作用域启动；辅助函数把其上游切到主线程。数据源自己明确的流调度仍可能切到其他线程，不能宣称框架会自动把全部工作放后台 | BaseMvvmViewModel.kt:42、51、67、77；dawn/src/main/java/com/lzq/dawn/base/model/BaseRootRepository.kt:22–23 |
| 数据与异常 | 数据交给成功回调；有失败回调的重载还传原异常。上游异常与成功回调异常均会被转为基础错误；无成功回调结果的统一重放能力 | BaseMvvmViewModel.kt:44–58、69–85 |
| 取消 | 上游或宿主取消后写默认中性状态并继续抛出取消异常，不调用业务失败回调；本地超时也属于此分支。函数本身仍不返回单任务句柄 | BaseMvvmViewModel.kt:48、53–55、73、79–81；IBaseMvvmViewModel.kt:19–28 |
| 页面观察生命周期 | 活动观察归当前活动；片段观察归当前视图，销毁视图后清除绑定。默认状态隐藏提示，加载显示，成功或错误隐藏；错误消息会展示 | dawn/src/main/java/com/lzq/dawn/mvvm/v/BaseMvvmActivity.kt:31–47；BaseMvvmFragment.kt:43–62 |
| 响应式流入口 | 订阅工作切到输入输出调度器，观察切回主线程；订阅时写加载，结束写成功，错误写错误。订阅回调收到的释放句柄未保存，返回值也没有句柄，不能据此承诺视图模型释放会取消订阅 | BaseMvvmViewModel.kt:89–145；dawn/src/main/java/com/lzq/dawn/base/controller/BaseRootViewModel.kt:13 |

本表缩写文件属于对应完整路径的同目录；片段后续提示分支延续同一观察链。最后一条只静态核对，**本轮没有新增响应式流取消实跑证据**。

## 三、共享的所有权、背压与重建

1. **现有能力，不是缺口**：两套流入口都能并发、能使用业务自己持有的状态和上游操作符；已有取消中性处理。意图模型已具备不重放输出、消费确认及跨请求加载计数。不能再次包装成 1.3 新功能。
2. **不同的重订阅语义**：意图模型输出明确不重放；回调模型的基础状态由观察数据持有，新的活跃观察者能读到当前值，可能再次看到旧错误。成功回调本身没有基础设施缓存，业务是否重放内容取决于自己保存的数据。新增消费者的基础状态和业务内容都能直接读取；新搜索页面则在重订阅后仍无旧结果。
3. **慢消费者**：意图模型会等待每个订阅者消费并持有全局锁；回调模型的流收集顺序调用成功回调，主线程上的慢回调会延迟该次收集和界面。基础观察数据是单一最新值槽，不是逐请求事件队列；消费者若自行使用异步提交可能合并更新。本轮不对自定义异步提交提供压力实跑结论。
4. **并发结果**：默认入口没有请求代次检查。搜索的旧结果能在新结果后被继续呈现；刷新也可重复启动并倒序写入。并发本身是旧契约，不认定为框架回归；缺少的是可显式选择、统一复用的任务策略。
5. **重建与保留**：基类只调用 createViewModel，不替使用方决定存储范围；活动扩展使用活动自己的视图模型提供器。相同存储宿主可保留模型，手动新建则不保证保留；新进程不在现有承诺内。证据：BaseMviActivity.kt:33、BaseMviFragment.kt:38；dawn/src/main/java/com/lzq/dawn/mvvm/v/BaseMvvmActivity.kt:24、BaseMvvmFragment.kt:29；dawn/src/main/java/com/lzq/dawn/tools/extensions/ActivityExt.kt:46–49。新增独立页面显式使用提供器，但搜索页面归约器属于视图，重建不能依赖事件恢复内容。

## 四、由真实消费者证明的缺口

| 编号 | 具体缺口与实际断言 | 对照测试 |
|---|---|---|
| G1 | 当前输入仍为 B，但快 B 完成后慢 A 继续覆盖显示；两个请求确实都执行 | StateTaskLegacyBehaviorTest.searchSlowAOverwritesFastBWhileInputStillB：输入=B、最终结果查询=A、请求列表=[A,B]；StateTaskScenariosPageTest.searchControlsDisplayStaleAAfterFastB：真实文本最终显示 A |
| G2 | 运行中再点刷新没有内建忽略策略；两个收集同时挂起，先后完成还会倒序覆盖 | StateTaskLegacyBehaviorTest.refreshRepeatedClickStartsTwoRealCollections：请求计数=2、未完成请求数=2、最终内容=第一次结果；页面双击显示第 2 次完成 |
| G3 | 双区域旧回调模型没有总活动计数：一区成功即把整页置成功，另一区仍未完成 | StateTaskLegacyBehaviorTest.parallelFirstSuccessEndsGlobalLoadingWhileOtherRegionStillPending：基础状态=Success 且右区未完成；页面先显示右区数据且左区仍为空 |
| G4 | 单区域失败只能占用同一个全局错误槽，另一成功会覆盖全局错误；保留区域错误依赖业务状态 | StateTaskLegacyBehaviorTest.parallelRegionErrorIsBusinessOwnedAndGlobalErrorCanBeOverwritten：先 Error 后 Success，业务右区错误仍为右区离线 |
| G5 | 借助上游独立取消左区时，旧入口保持中性，但总状态变默认而右区仍运行 | StateTaskLegacyBehaviorTest.parallelSourceCancellationIsNeutralButResetsGlobalLoadingWithSiblingRunning：左区已取消、右区未完成、基础状态=Default、区域错误为空 |
| G6 | 新页面重订阅同一意图模型也拿不到已呈现结果，无法直接当作可恢复页面状态源 | StateTaskLegacyBehaviorTest.searchNewPageDoesNotReplayPreviouslyDisplayedResult：原页面有结果、新页面结果为空、重放缓存为空 |

测试源码在 examples/modules/app/src/test/java/com/lzq/dusk/statetask/，实际状态归约器、模型和可启动页面在该模块主源码的同名包。以上断言描述当前真实行为，因此测试本身应通过；不是把预期改成假失败。后续迁移新增独立新入口用例，继续保留这些旧入口对照。

限制：不能据 G3/G5 推导标准意图页面也会提前结束总加载；其内部计数已解决该问题。不能据无请求返回值推导业务无法取消任何工作；数据源自有取消、上游过滤以及业务自建协调器仍可实现。也不能把业务未选用去抖等同于缺少通用流操作符。

## 五、范围与运行入口

独立页面可通过显式启动 com.lzq.dusk/.statetask.StateTaskScenariosActivity 运行；新增活动不带启动器过滤器，不改原示例默认页面。本地延迟数据源仅用于可重复演示，受控测试只替换请求完成时序，真实流辅助入口和页面代码不替换。

构建与测试、各类通过数量、报告路径和未运行列表见 [本轮验证记录](state-task-1.3-prework-verification.zh-CN.md)。后续候选契约见 [状态、输出及任务策略设计](state-effect-task-strategy-design.zh-CN.md)。
