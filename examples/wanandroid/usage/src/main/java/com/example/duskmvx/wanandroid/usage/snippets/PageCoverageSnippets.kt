/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:05
 * @version 1.7.0
 * @description: 页面基类覆盖示例
 *
 * 覆盖 Activity 与 Fragment 页面基类的生命周期与网络回调成员。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.ViewModelProvider
import com.lzq.dawn.base.view.BaseRootActivity
import com.lzq.dawn.base.view.BaseRootFragment
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.mvi.view.v.BaseMviActivity
import com.lzq.dawn.mvi.view.v.BaseMviFragment
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.util.network.NetworkType

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:45
 * @version 1.7.0
 * @description: 根页面与 MVVM/MVI 基类全部可覆写回调的可编译片段
 *
 * 逐项展示根 Activity/Fragment 的生命周期与网络回调、接口最小实现、
 * 四种页面基类的布局入口与视图回调，以及 ViewModel 状态读取。
 */

// region snippet:coverage.root-page
/** 根 Activity：网络、加载弹窗与生命周期回调都由基类串起。 */
class SnippetRootActivity : BaseRootActivity() {
    override fun getLayoutId(): Int = 0
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun getNetConnected(): Boolean? = super.getNetConnected()
    override fun showLoading(content: String?) = super.showLoading(content)
    override fun hideLoading() = super.hideLoading()
    override fun onRootContentReady() = super.onRootContentReady()
    override fun onConnected(networkType: NetworkType?) = super.onConnected(networkType)
    override fun onDisconnected() = super.onDisconnected()
    override fun onCreate(savedInstanceState: Bundle?) = super.onCreate(savedInstanceState)
    override fun onDestroy() = super.onDestroy()
}

/** 根 Fragment：视图创建与销毁期间持有加载弹窗，销毁前解除网络监听。 */
class SnippetRootFragment : BaseRootFragment() {
    override fun getLayoutId(): Int = 0
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun getNetConnected(): Boolean? = null
    override fun showLoading(content: String?) = Unit
    override fun hideLoading() = Unit
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit
    override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) =
        super.onViewLifecycleCreated(view, savedInstanceState)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = super.onCreateView(inflater, container, savedInstanceState)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) =
        super.onViewCreated(view, savedInstanceState)

    override fun onDestroyView() = super.onDestroyView()
    override fun onDestroy() = super.onDestroy()
}

/** 只实现接口时无弹窗与网络能力，适合被其他页面组合复用。 */
class SnippetPlainRootView : IBaseRootView {
    override fun getLayoutId(): Int = 0
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun showLoading(content: String?) = Unit
    override fun hideLoading() = Unit
    override fun getNetConnected(): Boolean? = null
}

/** MVVM Activity：布局入口可在子类改写，绑定与模型由基类持有。 */
class SnippetMvvmRootActivity : BaseMvvmActivity<SnippetViewBinding, LegacyMvvmVm>() {
    override fun getLayoutId(): Int = 0
    override fun createBinding() = SnippetViewBinding(View(this))
    override fun createViewModel(): LegacyMvvmVm = ViewModelProvider(this)[LegacyMvvmVm::class.java]
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
}

/** MVVM Fragment：视图销毁回调先于 Fragment 销毁回调执行。 */
class SnippetMvvmRootFragment : BaseMvvmFragment<SnippetViewBinding, LegacyMvvmVm>() {
    override fun getLayoutId(): Int = 0
    override fun createBinding() = SnippetViewBinding(View(requireContext()))
    override fun createViewModel(): LegacyMvvmVm = ViewModelProvider(this)[LegacyMvvmVm::class.java]
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun getNetConnected(): Boolean? = null
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = super.onCreateView(inflater, container, savedInstanceState)

    override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) =
        super.onViewLifecycleCreated(view, savedInstanceState)

    override fun onDestroyView() = super.onDestroyView()
}

/** MVI Activity：输出收集阈值与根内容就绪回调均由基类串联。 */
class SnippetMviRootActivity :
    BaseMviActivity<LegacyMviRepo, LegacyMviVm, SnippetViewBinding, LegacyMviIntent>() {
    override fun getLayoutId(): Int = 0
    override fun createBinding() = SnippetViewBinding(View(this))
    override fun createViewModel() = ViewModelProvider(this)[LegacyMviVm::class.java]
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun outputIntentModel(intent: LegacyMviIntent) = Unit
    override fun onRootContentReady() = super.onRootContentReady()
    override fun onDestroy() = super.onDestroy()
}

/** MVI Fragment：布局由子类声明，视图生命周期回调用于注册输出收集。 */
class SnippetMviRootFragment :
    BaseMviFragment<LegacyMviRepo, LegacyMviVm, SnippetViewBinding, LegacyMviIntent>() {
    override fun getLayoutId(): Int = 0
    override fun createBinding() = SnippetViewBinding(View(requireContext()))
    override fun createViewModel() = ViewModelProvider(this)[LegacyMviVm::class.java]
    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit
    override fun outputViewIntent(intent: LegacyMviIntent) = Unit
    override fun getNetConnected(): Boolean? = null
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? = super.onCreateView(inflater, container, savedInstanceState)

    override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) =
        super.onViewLifecycleCreated(view, savedInstanceState)

    override fun onDestroyView() = super.onDestroyView()
}

/** ViewModel 状态读取：基类统一暴露 BaseViewState LiveData。 */
fun readMvvmViewState(model: BaseMvvmViewModel<LegacyMvvmRepo>) = model.getViewState()
// endregion snippet:coverage.root-page
