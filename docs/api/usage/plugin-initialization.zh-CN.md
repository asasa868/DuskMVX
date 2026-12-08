# Kotlin 插件式初始化（公开 1.5.0）

本页入口已随 JitPack `com.github.asasa868:DuskMVX:1.1.0` 公开发布，1.0.1 不含这些入口。按[接入说明](../../integration.md)添加 1.5.0 运行库；需要自动服务注册时添加同坐标的 `ksp` 分类器。[暮光阅读宿主 Application](../../../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt) 固定消费公开 1.5.0 并校验 AAR 摘要；本地候选由发布流程夹具消费者验证。

| 版本或环境 | 本页插件入口 | 实际验证范围 |
| --- | --- | --- |
| JitPack 1.0.1 | 不提供 | 使用原有初始化入口 |
| JitPack 1.1.0 | 提供 | Kotlin 独立消费者，三配置 Debug/R8 六包，PESM10、Android 12 / API 31 |
| JitPack 1.3.0 | 提供 | 三配置 Debug/R8 六包通过构建机 Android 14 / API 34 模拟器；每包服务、回调、日志和快照断言通过 |
| JitPack 1.5.0 | 提供，接口相对 1.4.0 无新增 | 用法模块在公开 1.5.0 下于构建机 Android 14 / API 34 模拟器完成受控设备测试，55 条中 53 条通过，init.snapshot、init.repeat、init.ksp 三条均通过 |
| JitPack 1.4.0 | 提供，接口相对 1.3.0 无新增 | 三配置完整单测与 Debug/R8 六包通过构建机 API 34 模拟器服务、回调、日志和快照断言 |
| API 26、其他设备与工具链、Central | 不由本轮结果推断 | minSdk 声明不等于真机验收；Central 未核验 |

表中 1.1.0、1.3.0、1.4.0 三行的「三配置」「六包」指原插件初始化示例工程的三种构建配置（仅核心、关闭日志、开启日志）各出调试包与压缩包；该工程已在示例瘦身时移除，以上结果保留为历史记录，暮光阅读不复现这三组配置的设备断言。

## 最小接入与可选日志

宿主保持自己的 Application，在原有初始化序列中调用一次：

    import android.app.Application
    import com.lzq.dawn.Core
    import com.lzq.dawn.DuskMVX
    import com.lzq.dawn.Logging

    class App : Application() {
        override fun onCreate() {
            super.onCreate()
            val result = DuskMVX.initialize(this) {
                install(Core) { debug = false }
                install(Logging) { enabled = false }
            }
            android.util.Log.i("AppInit", result.name)
        }
    }

核心负责宿主绑定、必要的生命周期登记及调试标志，始终存在；省略核心配置时调试默认关闭。日志是可选插件，只有安装它才准备日志并应用实际总开关。两个布尔值默认均为 false，互不推导；宿主可以自行选择各自的值，也可以分别引用自己的构建配置。

只需要核心、不希望这次初始化触碰日志时：

    DuskMVX.initialize(application) {
        install(Core) { debug = false }
    }

也可以直接调用 DuskMVX.initialize(application)，等价于仅使用默认核心。此时不创建 LogUtils.Config、不准备日志路径、不改已有日志设置；快照中的 committedConfiguration.logging 为 null。未准备过日志时 currentLogEnabled 也是 null，表示未知，而不是 false。以后主动调用既有 LogUtils 接口仍遵循其原有语义。

安装 Logging { enabled = false } 会准备日志并关闭实际总开关，插件集合包含日志，不能与未安装日志混同。核心调试关闭不等于日志关闭；日志关闭也不改变核心调试标志。

## 配置先冻结，再安装

配置块只收集和校验，完整结束后才产生不可变配置并执行安装。重复安装同一个插件键会在第二个配置块执行前抛 IllegalArgumentException，整个构建器失效；即使调用方捕获重复错误，也不能继续构建部分配置。配置块自身抛错时同样不会开始框架安装。

    val configuration = com.lzq.dawn.DawnConfiguration.Builder().apply {
        install(Core) { debug = true }
        install(Logging) { enabled = false }
    }.build()
    val first = DuskMVX.initialize(application, configuration)
    val repeated = DuskMVX.initialize(application, configuration)

冻结的是插件集合及配置值，不保留配置函数或构建器；幂等比较值，不比较两个配置块是否为同一个对象。声明顺序不影响固定的核心→日志安装顺序。配置作用域限制隐式访问外层接收者，例如不能在日志配置块中直接再写 install(Core)。宿主参数使用 Kotlin 非空约束。

## 处理幂等、配置冲突和宿主冲突

    import com.lzq.dawn.DawnInitializationResult

    when (val result = DuskMVX.initialize(application, configuration)) {
        DawnInitializationResult.APPLIED -> Unit
        DawnInitializationResult.ALREADY_APPLIED -> Unit
        DawnInitializationResult.CONFIGURATION_CONFLICT ->
            android.util.Log.w("AppInit", result.name)
        DawnInitializationResult.HOST_CONFLICT ->
            android.util.Log.w("AppInit", result.name)
        DawnInitializationResult.IN_PROGRESS,
        DawnInitializationResult.INITIALIZATION_FAILED,
        DawnInitializationResult.ROLLBACK_FAILED ->
            android.util.Log.e("AppInit", result.name)
    }

- APPLIED：本进程首次完整应用显式配置。
- ALREADY_APPLIED：同一宿主、相同插件集合与值；不重新登记、不重放日志开关。
- CONFIGURATION_CONFLICT：同一宿主传入不同值或插件集合；旧配置继续生效，不部分应用。先只装核心，再添加日志也属于冲突。
- HOST_CONFLICT：宿主引用不同；不换绑、不应用新配置。
- IN_PROGRESS：初始化回调在同一线程重入，当前调用没有完成新安装。
- INITIALIZATION_FAILED：安装失败且本次新增副作用已完整补偿；先前的自动绑定和设置保留。
- ROLLBACK_FAILED：无法完整补偿，不能按成功处理或盲目重试；用脱敏快照定位类别。

跨线程调用会等待正在进行的尝试；首个成功提交者获胜，其余按已提交值返回幂等或冲突。不同进程各自初始化，不提供跨进程配置同步。预期冲突返回类别，不用异常表示；配置错误与宿主非空约束仍属于编程错误。

## 只读快照与后续日志设置

    val snapshot = DuskMVX.snapshot()
    val committedLogging = snapshot.committedConfiguration?.logging?.enabled
    val currentLogging = snapshot.currentLogEnabled
    val latestResult = snapshot.lastResult

快照不触发首次日志准备、不查询进程或文件、不输出日志、不注册回调，也不安装崩溃处理器。进程角色在绑定时计算后缓存。快照只提供不可变值和脱敏类别，不包含宿主对象、包名、类名、完整进程名、文件路径或原始异常。

日志插件只在本次安装时应用总开关一次。既有日志配置入口仍允许后续写入；提交时的值与当前实际开关可能不同。重复调用相同初始化配置不会把外部后续写入覆盖回去。需要诊断这种情况时同时检查 committedConfiguration.logging 与 currentLogEnabled，不把二者当成同一个字段。

## 与现有初始化共存

Provider 或 DawnApplication 的自动绑定可以先发生；新入口对同一宿主显式提交配置，不重复登记。新入口成功后，同宿主的旧 DawnBridge.init 不覆盖显式配置；旧入口收到不同宿主时记录脱敏宿主冲突。只使用旧入口的项目保留其已有默认、首次调用、同宿主重复调用和换宿主行为，没有版本判断分支。

公开 1.0.1 的旧入口首次及同宿主重复调用不会重新应用传入的调试标记，不要通过重复旧调用来实现本页的新日志配置。新路径不安装全局崩溃处理器。

核心插件也不会把普通 Application 变成业务模块代理。继承 BaseApplication 的路线继续由框架分发模块生命周期；保留普通 Application 的宿主如需自行分发，应按自己的生命周期策略处理服务发现。暮光阅读 init.ksp 用法条目只验证 UsageLifecycle 服务可被发现，不验证七类回调执行或前台任务。

## 运行示例

暮光阅读的 [WanApplication](../../../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt) 保留普通 Application 并调用 DuskMVX.initialize；用法模块的 init.snapshot、init.repeat、init.ksp 条目分别读取快照、验证同配置幂等初始化和发现 UsageLifecycle。该示例固定校验公开坐标与摘要，不提供核心/日志配置变体或七类回调测试。历史 1.1.0 的 Debug 与启用 R8 的 Release 六包曾在 Android 12 / API 31 真机通过；当前 1.5.0 结果见接入说明。暮光阅读各条用法会验证其对应的公开调用，不将结果扩展为完整初始化生命周期覆盖。构建要求见[暮光阅读说明](../../../examples/wanandroid/README.md)，完整支持范围见[验证组合表](../../integration.md#已验证组合与已知限制)。其他设备、API 级别和配置不由此推断通过。
