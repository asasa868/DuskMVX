package com.example.duskmvx.catalog.mvimvvmbase

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.viewbinding.ViewBinding
import com.lzq.dawn.base.RegisterEventBus
import com.lzq.dawn.base.app.BaseApplication
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import com.lzq.dawn.base.controller.BaseRootViewModel
import com.lzq.dawn.base.model.BaseRootRepository
import com.lzq.dawn.base.view.BaseRootActivity
import com.lzq.dawn.base.view.BaseRootFragment
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import com.lzq.dawn.mvvm.v.BaseMvvmView
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.mvvm.vm.IBaseMvvmViewModel
import com.lzq.dawn.util.network.NetworkType
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

/**
 * @projectName DuskMVX 渐进接入示例
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:30:00
 * @version 1.0.0
 * @description 为 MVI/MVVM/base 消费者测试提供只经公开 API 构造的夹具。
 */

/** 固定根视图与文本的公开 ViewBinding，供页面消费者核对绑定身份。 */
class ConsumerTextBinding(context: Context) : ViewBinding {
    val text: TextView = TextView(context).apply { setText("mvvm-base-root") }
    override fun getRoot(): View = text
}

/** 直接继承公开根仓库，验证类型与构造器 ABI。 */
class ConsumerRootRepository : BaseRootRepository()

/** 直接继承公开 MVVM 仓库，验证类型与构造器 ABI。 */
class ConsumerMvvmRepository : BaseMvvmRepository()

/** 经公开根控制器接口返回自有仓库，并记录创建次数。 */
class ConsumerRootViewModel : BaseRootViewModel<ConsumerRootRepository>() {
    val repository = ConsumerRootRepository()
    var creations = 0
        private set

    override fun createModel(): ConsumerRootRepository {
        creations++
        return repository
    }
}

/** 以静态接口类型调用根视图初始化契约并记录顺序。 */
class ConsumerRootView : IBaseRootView {
    val calls = mutableListOf<String>()

    override fun getLayoutId(): Int = 0
    override fun initView() { calls += "initView" }
    override fun initData() { calls += "initData" }
    override fun initRequest() { calls += "initRequest" }
    override fun initObserver() { calls += "initObserver" }
    override fun showLoading(content: String?) { calls += "showLoading" }
    override fun hideLoading() { calls += "hideLoading" }
    override fun getNetConnected(): Boolean? = null
}

/** 复用公开根页面，记录基类生命周期回调顺序。 */
open class ConsumerRootActivity : BaseRootActivity() {
    val calls = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat)
        super.onCreate(savedInstanceState)
    }

    override fun getLayoutId(): Int = android.R.layout.simple_list_item_1
    override fun initView() { calls += "initView" }
    override fun initData() { calls += "initData" }
    override fun initRequest() { calls += "initRequest" }
    override fun initObserver() { calls += "initObserver" }

    override fun onRootContentReady() {
        super.onRootContentReady()
        calls += "onRootContentReady"
    }

    override fun onDestroy() {
        super.onDestroy()
        calls += "onDestroy"
    }
}

/** 带注解页面，验证 @RegisterEventBus 在公开基类生命周期中的注册效果。 */
@RegisterEventBus
class ConsumerAnnotatedActivity : ConsumerRootActivity() {
    var received = 0
        private set

    @Subscribe(threadMode = ThreadMode.POSTING)
    fun onConsumerEvent(event: ConsumerEvent) {
        received++
    }
}

/** 供订阅方法使用的自有事件类型，避免污染其他业务订阅。 */
data class ConsumerEvent(val value: Int)

/** 复用公开根片段，记录基类回调顺序并显式绑定基类创建视图入口。 */
open class ConsumerRootFragment : BaseRootFragment() {
    val calls = mutableListOf<String>()
    private var connected: Boolean? = null

    override fun getLayoutId(): Int = android.R.layout.simple_list_item_1
    override fun initView() { calls += "initView" }
    override fun initData() { calls += "initData" }
    override fun initRequest() { calls += "initRequest" }
    override fun initObserver() { calls += "initObserver" }
    override fun showLoading(content: String?) { calls += "showLoading" }
    override fun hideLoading() { calls += "hideLoading" }
    override fun getNetConnected(): Boolean? = connected
    override fun onConnected(networkType: NetworkType?) { connected = true }
    override fun onDisconnected() { connected = false }

    override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewLifecycleCreated(view, savedInstanceState)
        calls += "onViewLifecycleCreated"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        calls += "onDestroyView"
    }

    override fun onDestroy() {
        super.onDestroy()
        calls += "onDestroy"
    }

    /** 显式调用基类创建视图入口，避免只依赖框架反射派发。 */
    fun createViewFromBase(
        inflater: LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = super.onCreateView(inflater, container, savedInstanceState)
}

/** 公开应用子类，验证基类网络钩子可被外部重写并调用。 */
class ConsumerBaseApplication : BaseApplication() {
    val connected = mutableListOf<Boolean>()

    override fun isNetWorkConnected(isConnected: Boolean) {
        connected += isConnected
        super.isNetWorkConnected(isConnected)
    }
}

/** 公开应用生命周期实现，逐项记录接口回调。 */
class ConsumerApplicationLifecycle : BaseApplicationLifecycle {
    val calls = mutableListOf<String>()

    override fun attachBaseContext(context: Context?) { calls += "attachBaseContext" }
    override fun onCreate(application: Application) { calls += "onCreate" }
    override fun onTerminate(application: Application) { calls += "onTerminate" }
    override fun onLowMemory(application: Application) { calls += "onLowMemory" }
    override fun onConfigurationChanged(newConfig: Configuration) {
        calls += "onConfigurationChanged"
    }

    override fun initForeground(): MutableList<() -> String> {
        calls += "initForeground"
        return mutableListOf({ "consumer-foreground" })
    }

    override fun initBackground() { calls += "initBackground" }
}

/** 公开 MVVM 模型，暴露受保护的懒加载仓库。 */
class ConsumerMvvmModel : BaseMvvmViewModel<ConsumerMvvmRepository>() {
    val repository = ConsumerMvvmRepository()
    var creations = 0
        private set

    override fun createModel(): ConsumerMvvmRepository {
        creations++
        return repository
    }

    fun repositoryFromBase(): ConsumerMvvmRepository = mModel
}

/** 以静态接口类型实现 MVVM 视图工厂，并实现根视图契约。 */
class ConsumerMvvmView(context: Context) : BaseMvvmView<ConsumerTextBinding, IBaseMvvmViewModel> {
    val binding = ConsumerTextBinding(context)
    val model = ConsumerMvvmModel()
    val calls = mutableListOf<String>()

    override fun createBinding(): ConsumerTextBinding = binding
    override fun createViewModel(): IBaseMvvmViewModel = model
    override fun initView() { calls += "initView" }
    override fun initData() { calls += "initData" }
    override fun initRequest() { calls += "initRequest" }
    override fun initObserver() { calls += "initObserver" }
    override fun showLoading(content: String?) { calls += "showLoading" }
    override fun hideLoading() { calls += "hideLoading" }
    override fun getNetConnected(): Boolean? = null
}

/** 公开 MVVM 页面，暴露受保护的绑定与模型。 */
open class ConsumerMvvmActivity : BaseMvvmActivity<ConsumerTextBinding, ConsumerMvvmModel>() {
    val model = ConsumerMvvmModel()
    var bindingCreations = 0
        private set
    var modelCreations = 0
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat)
        super.onCreate(savedInstanceState)
    }

    override fun createBinding(): ConsumerTextBinding {
        bindingCreations++
        return ConsumerTextBinding(this)
    }

    override fun createViewModel(): ConsumerMvvmModel {
        modelCreations++
        return model
    }

    override fun initView() {}
    override fun initData() {}
    override fun initRequest() {}
    override fun initObserver() {}

    fun bindingFromBase(): ConsumerTextBinding = mViewBinding
    fun modelFromBase(): ConsumerMvvmModel = mViewModel
}

/** 公开 MVVM 片段，暴露受保护的绑定与模型。 */
open class ConsumerMvvmFragment : BaseMvvmFragment<ConsumerTextBinding, ConsumerMvvmModel>() {
    val model = ConsumerMvvmModel()
    var contextOverride: Context? = null
    private var connected: Boolean? = null

    override fun createBinding(): ConsumerTextBinding =
        ConsumerTextBinding(contextOverride ?: requireContext())

    override fun createViewModel(): ConsumerMvvmModel = model
    override fun initView() {}
    override fun initData() {}
    override fun initRequest() {}
    override fun initObserver() {}
    override fun getNetConnected(): Boolean? = connected
    override fun onConnected(networkType: NetworkType?) { connected = true }
    override fun onDisconnected() { connected = false }

    fun bindingFromBase(): ConsumerTextBinding = mViewBinding
    fun modelFromBase(): ConsumerMvvmModel = mViewModel
}

/** 为片段消费者提供稳定的容器宿主。 */
class ConsumerFragmentHost : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = CONTAINER })
    }

    companion object {
        const val CONTAINER = 0x271701
    }
}
