# 渐进接入中的页面、状态与模块

本目录对应的生产源码位于 [架构页面](../../app/src/main/java/com/example/duskmvx/catalog/architecture/ArchitecturePages.kt) 与 [模块生命周期](../../app/src/main/java/com/example/duskmvx/catalog/architecture/CatalogModuleLifecycle.kt)，测试均直接消费公开 `com.github.asasa868:DuskMVX:0.0.32`。宿主继续使用既有应用与仪表盘页面，仅点击示例按钮时进入选用框架基类的页面；已有网络实现无需替换。

## 准备与运行

复制完整渐进消费者目录后，使用其独立包装器、开发工具与插件版本构建。应用模块声明公开固定依赖，协程测试额外依赖仅供测试使用；数据库示例处理器配置见 [数据库说明](../room/README.md)。本仓库按规则通过 `python3 scripts/wbuild.py --project-dir examples/gradual-integration :app:testDebugUnitTest --tests 'com.example.duskmvx.catalog.architecture.*'` 在构建机运行，不能在开发机直接构建。

启动“既有架构渐进接入”应用，点击“查看模型视图示例”或“查看意图状态示例”，预期分别显示“模型视图：42”和“意图结果：42”。两个页面在清单中单独声明兼容主题；宿主仍继承平台活动基类。页面使用手写视图绑定，不要求宿主启用布局绑定生成。设备实际视觉验收与本地模拟测试结果分开记录，未取得设备证据前不宣称视觉通过。

## 调用、参数与预期

| 场景 | 完整实调用入口 | 参数与准备 | 预期及限制 |
| --- | --- | --- | --- |
| 状态分发 | [状态测试](../../app/src/test/java/com/example/duskmvx/catalog/architecture/StateCatalogTest.kt) 的 `eachStateInvokesOnlyItsMatchingCallbackAndReturnsItself` | 默认、加载、成功、空、结果及带错误码状态；逐个链接五个扩展 | 仅匹配分支执行，返回同一状态；结果单例的可变载荷应在消费回调内复制 |
| 错误值和合成成员 | 同文件的 `errorConstructionCopyDestructuringAndEqualityKeepTheirValues` | 省略参数、指定错误码、复制消息、解构 | 明确校验默认错误码、消息、复制、两个分量、相等、散列和字符串；异常保留消息及因果链 |
| 模型视图异步流 | [模型视图测试](../../app/src/test/java/com/example/duskmvx/catalog/architecture/MvvmCatalogTest.kt) 的成功和失败用例 | 主调度器、观察者、视图模型持有器；两种回调重载 | 收到完整数据及加载/成功状态；受控异常返回原异常与错误状态，最终移除观察者并清理模型 |
| 响应式请求 | 同文件的 `rxSuccessAndFailureOverloadsDeliverTheirObservableResults` 与 `repositoryFlowAndRxTransformValuesAndPropagateControlledFailures` | 测试调度器隔离后台与主线程；正常数据和异常数据源 | 两种重载均校验数据、完成及错误；生产请求仍遵循其线程约束，示例不隐去缺少公开取消句柄的限制 |
| 意图输入输出 | [意图测试](../../app/src/test/java/com/example/duskmvx/catalog/architecture/MviCatalogTest.kt) | 先建立输出观察者，再发送意图；用状态与载荷快照记录结果 | 加载、两个结果、成功按序交付；无观察者不重放；取消和模型销毁不伪造成功 |
| 页面初始化、网络与重建 | [页面测试](../../app/src/test/java/com/example/duskmvx/catalog/architecture/ArchitecturePageTest.kt) | 按生命周期建立页面，主线程处理待运行任务，结束销毁 | 模型视图显示回调数据，意图页接住初始化请求；根接口连接/断开状态可查询，重建释放旧页面 |
| 生命周期扩展及内联模型工厂 | 同文件的 `activityExtensionKeepsModelAndCancelsRepeatedWorkOnStopAndDestroy` | 已启动页面、公开无参模型类、启动状态回调 | 同一所有者重复取模型为同实例，停止取消、重启重建回调、销毁全部取消；内联签名另以编译器源映射校验 |
| 手工服务注册 | [模块测试](../../app/src/test/java/com/example/duskmvx/catalog/architecture/ModuleLifecycleTest.kt) | [标准服务描述文件](../../app/src/main/resources/META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle)、公开无参模块类、有效应用上下文 | 实际服务发现后分发所有七种回调，前台任务返回“缓存就绪”，后台任务结束再断言，重复创建由模块自身幂等控制 |

模块示例通过公开服务契约为既有宿主分发回调。RootApplication构造器与ModuleApplicationProxy类在Kotlin源码标为internal，但固定公开AAR的JVM边界允许Java直接创建；[Java根应用示例](../../../quick-start/app/src/main/java/com/example/duskmvx/quickstart/RootOnlyApplication.java)及[实际分发测试](../../../quick-start/app/src/test/java/com/example/duskmvx/quickstart/JavaRootApplicationTest.java)单独展示此路径。既有宿主无需为使用模块契约替换Application。不能把仓库内未单独发布的符号处理器写成公开依赖。终止回调不能当作生产进程退出必达保证，真实资源需要由其所有者在对应生命周期释放。

## 当前验证边界

首轮架构十三项中十二项通过。`cancellationDoesNotConvertAnAbortedRequestIntoABusinessError` 保持正常取消期望并实际失败：公开版本把取消异常交给失败回调；测试、源码行和完整报告见项目级阶段验证记录，不能改成异常即成功。新增页面及模块测试仍需当前源码编译与运行，完整 API 候选、继承成员和配置覆盖尚未完成，目录存在不代表全组验收通过。

## 正式版候选的公开边界补充

前文公开零点零点三二的结果继续作为历史记录。新增 [ArchitecturePublicEdgesTest.java](../../app/src/test/java/com/example/duskmvx/catalog/architecture/ArchitecturePublicEdgesTest.java) 面向实际内部候选 io.github.asasa868:Dusk:1.0.0，预期 AAR SHA-256 为 6a9ed1b2c6d64c8d1c3be8b4e957c2197e1e6f1fd8db9259da9f43a13f46bc22。该测试源码冻结摘要为 7ff515c6e97b8a78e9367e634c1c3d64056375396fb95c90dd08a2108d6323ef，尚未获得本类 Windows 编译及原始 JUnit 执行结果，不能据此声称正式版发布或覆盖通过。

| 直接外部调用 | 独立固定预期 |
| --- | --- |
| Java new BaseViewState.Error() | 错误码为负一，消息和附加数据为空 |
| Java original.copy(409, "retry") | 副本为409及retry；原对象仍为403及forbidden，且身份不同 |
| Java error.equals(Object) | 相同两字段为真；错误码、消息、空值和其他类型分别为假 |
| OwnedRootRepository 显式 super() | 普通外部子类可以构造根仓库并提供仓库接口；公开流入口返回非空流对象 |
| ActivityExtKt.repeatOnLifecycle(fragment, STARTED, callback) | 回调只在当前视图达到启动态时运行；停止取消一次，重启创建新回调，移除视图再次取消，旧视图所有者终态为DESTROYED |

Fragment 用例创建自己的原生片段宿主和视图；回调挂起等待取消，精确检查两次启动、两次取消以及不同协程任务，最后销毁宿主。它没有复用Activity接收者重载，既有冻结测试保持不变。主实施统一运行时应显式过滤完整类名 com.example.duskmvx.catalog.architecture.ArchitecturePublicEdgesTest，并绑定本轮候选参数、实际依赖身份、编译清单及逐方法原始 XML。

本组贡献表由95项增为107项：原95个ID完整保留，将五项原空绑定关联到新测试；另复用既有MVI测试中的十二项静态调用入口，包括八个类型、带状态的意图构造器、MVI片段构造器和两个受保护访问器。复用的MVI类在原定向轮没有JUnit XML，十二项全部保持 implemented-unverified；其余三十个MVI缺口没有借此补写或缩减。当前本组仍有89项历史场景、18项实现未验证，没有新增 covered。

### 受保护绘制钩子的受限提案

完整候选ID com.lzq.dawn.view.ShapeLoadingView#onDraw(Landroid/graphics/Canvas;)V 保留在分母与贡献表中。实际候选catalog将 ShapeLoadingView 标为final类，将 onDraw(Canvas) 标为protected；普通外部消费者不能直接调用，也不能通过合法子类暴露。现有 view.draw(canvas) 只能证明平台绘制入口被调用，不能冒称消费者直接调用此精确钩子。

贡献表只新增 restrictedProposal 并提供上述原因，原 implemented-unverified 状态和空绑定保持不变；没有自动豁免或晋升。若最终采用restricted分类，须先独立复核实际发布产物的访问边界并保留完整ID与本条证据。测试不得使用反射、改变框架可见性或伪装成框架同包代码绕过限制。

