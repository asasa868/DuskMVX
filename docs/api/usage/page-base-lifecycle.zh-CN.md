# 页面基类与生命周期（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

继承 `BaseApplication`、`BaseRootActivity` / `BaseRootFragment`、`BaseMvvm*` / `BaseMvi*` 或接入 `@AutoService(BaseApplicationLifecycle::class)` 多模块初始化链的宿主开发者。

## 覆盖公开成员清单

- 应用与模块代理：`BaseApplication`、`BaseApplicationLifecycle`、`RootApplication`、`DawnApplication`
- 根页面与事件网络监听：`BaseRootActivity`、`BaseRootFragment`、`IBaseRootView`、`@RegisterEventBus`、`EventBusUtils`、`OnNetworkStatusChangedListener`
- 生命周期扩展与窗口组件：`ActivityExtKt`（`AppCompatActivity.repeatOnLifecycle`、`Fragment.repeatOnLifecycle`、`AppCompatActivity.viewModel`）、`LifecycleStateCallBack`、`ShapeLoadingDialog`（`Builder`、`show`）、`SystemBarInsets.applyTo`

## 1. 多模块 `BaseApplication` 与服务发现

新建模块需要通过 `@AutoService(BaseApplicationLifecycle::class)` 自动接入 `RootApplication` 代理链（实际模块示例见 [UsageLifecycle.kt](../../../examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/UsageLifecycle.kt)）。如果宿主保留普通 `Application`，则改用 [Kotlin 插件式初始化](plugin-initialization.zh-CN.md)。

<!-- snippet:begin id=lifecycle.app.module source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageBaseLifecycleSnippets.kt -->
```kotlin
/** 多模块根应用（继承 BaseApplication 自动分发模块代理链与网络监听）。 */
abstract class SnippetHostApplication : BaseApplication() {
    override fun onCreate() {
        super.onCreate()
    }

    override fun isNetWorkConnected(isConnected: Boolean) {
        // 全局网络状态变化回调
    }
}

/** 业务模块生命周期实现（实际项目须加 @AutoService(BaseApplicationLifecycle::class) 并配置 ksp 处理器）。 */
class SnippetModuleLifecycle : BaseApplicationLifecycle {
    override fun attachBaseContext(context: Context?) = Unit
    override fun onCreate(application: Application) = Unit
    override fun onTerminate(application: Application) = Unit
    override fun onLowMemory(application: Application) = Unit
    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun initForeground(): MutableList<() -> String> = mutableListOf({ "snippet-module-ready" })
    override fun initBackground() = Unit
}
```
<!-- snippet:end id=lifecycle.app.module -->

## 2. Activity 基类与时序对比

<!-- snippet:begin id=lifecycle.activity.mvvm-mvi source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageBaseLifecycleSnippets.kt -->
```kotlin
/** MVVM Activity：视图挂载与 Observer 建立发生在 super.onCreate() 之后。 */
class SnippetMvvmActivity : BaseMvvmActivity<SnippetViewBinding, LegacyMvvmVm>() {
    override fun createBinding() = SnippetViewBinding(View(this))

    // 使用 ActivityExtKt.viewModel 快捷获取归当前 Activity 所有的 ViewModel
    override fun createViewModel(): LegacyMvvmVm = viewModel(LegacyMvvmVm::class.java)

    override fun initView() {
        SystemBarInsets.applyTo(mViewBinding.root)
    }

    override fun initData() = Unit
    override fun initRequest() = Unit

    override fun initObserver() {
        repeatOnLifecycle(Lifecycle.State.STARTED, LifecycleStateCallBack {
            // 在 STARTED 生命周期区间安全收集流
        })
    }
}

/** MVI Activity：在 onRootContentReady() 即完成绑定并建立输出收集。 */
@RegisterEventBus
class SnippetMviActivity :
    BaseMviActivity<LegacyMviRepo, LegacyMviVm, SnippetViewBinding, LegacyMviIntent>() {
    override fun createBinding() = SnippetViewBinding(View(this))
    override fun createViewModel() = ViewModelProvider(this)[LegacyMviVm::class.java]

    override fun initView() {
        // 收窄默认 CREATED 收集阈值到 STARTED，避免后台无效消费
        onOutput(Lifecycle.State.STARTED)
    }

    override fun initData() = Unit
    override fun initRequest() {
        mViewModel.inputIntent(LegacyMviIntent.LoadBanner)
    }

    override fun initObserver() = Unit

    override fun outputIntentModel(intent: LegacyMviIntent) {
        intent.mViewState.doOnResult {
            val data = intent.mViewState.data
            check(data != null)
        }
    }

    @Subscribe
    fun onSimpleEvent(event: SnippetSimpleEvent) {
        check(event.payload.isNotEmpty())
    }
}
```
<!-- snippet:end id=lifecycle.activity.mvvm-mvi -->

## 3. Fragment 视图生命周期、弹窗与系统安全区

<!-- snippet:begin id=lifecycle.fragment.safe source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageBaseLifecycleSnippets.kt -->
```kotlin
/** Fragment 基类：mViewBinding 仅在 onViewCreated ~ onDestroyView 期间有效。 */
class SnippetMvvmFragment : BaseMvvmFragment<SnippetViewBinding, LegacyMvvmVm>() {
    override fun createBinding() = SnippetViewBinding(View(requireContext()))
    override fun createViewModel() = ViewModelProvider(this)[LegacyMvvmVm::class.java]

    override fun initView() {
        repeatOnLifecycle(Lifecycle.State.STARTED, LifecycleStateCallBack {
            // Fragment.repeatOnLifecycle 自动绑定 viewLifecycleOwner
        })
    }

    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit

    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit
    override fun getNetConnected(): Boolean? = null
}

class SnippetMviFragment :
    BaseMviFragment<LegacyMviRepo, LegacyMviVm, SnippetViewBinding, LegacyMviIntent>() {
    override fun createBinding() = SnippetViewBinding(View(requireContext()))
    override fun createViewModel() = ViewModelProvider(this)[LegacyMviVm::class.java]

    override fun initView() {
        onOutput(Lifecycle.State.STARTED)
    }

    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun outputViewIntent(intent: LegacyMviIntent) = Unit

    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit
    override fun getNetConnected(): Boolean? = null
}

fun buildLoadingDialog(activity: Activity): ShapeLoadingDialog {
    return ShapeLoadingDialog.Builder(activity)
        .loadText("加载中")
        .cancelable(false)
        .canceledOnTouchOutside(false)
        .build()
}
```
<!-- snippet:end id=lifecycle.fragment.safe -->

## 4. 失败边界与典型生命周期陷阱

<!-- snippet:begin id=lifecycle.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageBaseLifecycleSnippets.kt -->
```kotlin
/** 失败边界：Fragment 视图销毁前手动确认事件注册、系统栏版本门控。 */
fun verifyLifecycleSafeGuards(rootView: View): Boolean {
    val subscriber = object {
        @Subscribe
        fun onEvent(event: SnippetSimpleEvent) = Unit
    }
    if (!EventBusUtils.isRegistered(subscriber)) {
        EventBusUtils.register(subscriber)
    }
    EventBusUtils.postEvent(SnippetSimpleEvent("ping"))
    EventBusUtils.unRegister(subscriber)

    // SystemBarInsets 仅在 Android 15 (API 35+) 且 targetSdk >= 35 时安装并返回 true
    return SystemBarInsets.applyTo(rootView)
}
```
<!-- snippet:end id=lifecycle.failure-boundaries -->

1. **MVVM vs MVI Activity `onCreate` 时序反转**：
   - `BaseRootActivity.onCreate()` 按固定顺序执行：`onRootContentReady() -> initView() -> initData() -> initRequest() -> initObserver()`。
   - `BaseMviActivity` 在 `onRootContentReady()` 内即完成 `setContentView(_viewBinding.root)` 与 `onOutput()`，符合常规直觉；
   - **但 `BaseMvvmActivity` 在 `super.onCreate()` 返回之后才执行 `setContentView(_viewBinding.root)` 与 `observerViewState()`**——这意味着在 `BaseMvvmActivity.initView()` 或 `initRequest()` 阶段视图尚未挂载、状态观察者尚未注册。
2. **Fragment 不自动回调 `initObserver()` 且 `@RegisterEventBus` 注销时机晚于视图销毁**：
   - `BaseRootFragment.onViewCreated()` 仅依次调用 `initView()`、`initData()`、`initRequest()`，**不会触发 `initObserver()`**。
   - `BaseMvvmFragment` 与 `BaseMviFragment` 在 `onDestroyView()` 立即将 `_viewBinding` 置 `null`（之后访问 `mViewBinding` 抛 `IllegalStateException`），但 `@RegisterEventBus` 是在 `onDestroy()` 才注销。若 Fragment 处于回退栈且视图已销毁，此时收到事件并操作 `mViewBinding` 会直接崩溃——需改用显式注册/反注册或配合 `view != null` 守护。
3. **MVI 后台收集默认阈值与加载弹窗参数差异**：`IBaseMviView.onOutput()` 默认 `Lifecycle.State.CREATED`，页面切入后台仍会消费事件；建议在 `initView()` 中显式改调 `onOutput(Lifecycle.State.STARTED)`。此外 `BaseRootActivity.showLoading()` 默认 `canceledOnTouchOutside(true)`，而 `BaseRootFragment.showLoading()` 默认为 `false`。
4. **KSP 漏配静默失败与内部/生成类型提示**：
   - 仅声明 `@AutoService(BaseApplicationLifecycle::class)` 但未在对应模块配置 `ksp("com.github.asasa868:DuskMVX:<版本>:ksp")`，编译不报错但 `ServiceLoader` 发现列表为空；且 R8 压缩时需确保消费了框架内置或等价 `-keep` 规则。
   - **2.0 清理候选池提示**：`DawnLayoutDialogBinding`、`DawnLoadViewBinding`（自动生成绑定类）、`DawnFileProvider`（清单自启）与 `LoadingView` 属于内部/生成或遗留产物，不推荐宿主直接引用（已列入内部清单 L3 及 2.0 清理候选池）。

<!-- snippet:compile-fail reason="反例：演示仅加注解但遗漏 KSP 配置导致运行时服务发现为空" -->
```kotlin
// 遗漏 ksp("com.github.asasa868:DuskMVX:1.5.0:ksp") 时，以下模块虽能编译通过，
// 但产物中不会生成 META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle：
@com.google.auto.service.AutoService(BaseApplicationLifecycle::class)
class MissingProcessorLifecycle : BaseApplicationLifecycle { /* ... */ }
```
