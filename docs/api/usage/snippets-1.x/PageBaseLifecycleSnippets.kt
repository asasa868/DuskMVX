/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: 页面基类生命周期示例
 *
 * 覆盖页面基类在创建、可见与销毁阶段的回调顺序。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.viewbinding.ViewBinding
import com.lzq.dawn.base.RegisterEventBus
import com.lzq.dawn.base.app.BaseApplication
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import com.lzq.dawn.base.state.doOnResult
import com.lzq.dawn.mvi.view.v.BaseMviActivity
import com.lzq.dawn.mvi.view.v.BaseMviFragment
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.tools.extensions.LifecycleStateCallBack
import com.lzq.dawn.tools.extensions.repeatOnLifecycle
import com.lzq.dawn.tools.extensions.viewModel
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.util.view.SystemBarInsets
import com.lzq.dawn.view.ShapeLoadingDialog
import org.greenrobot.eventbus.Subscribe

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: 应用基类、页面基类、扩展函数、EventBus 与加载弹窗生命周期的可编译代码片段
 */

class SnippetViewBinding(private val rootView: View) : ViewBinding {
    override fun getRoot(): View = rootView
}

data class SnippetSimpleEvent(val payload: String)

// region snippet:lifecycle.app.module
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
// endregion snippet:lifecycle.app.module

// region snippet:lifecycle.activity.mvvm-mvi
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
// endregion snippet:lifecycle.activity.mvvm-mvi

// region snippet:lifecycle.fragment.safe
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
// endregion snippet:lifecycle.fragment.safe

// region snippet:lifecycle.failure-boundaries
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
// endregion snippet:lifecycle.failure-boundaries
