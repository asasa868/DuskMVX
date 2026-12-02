package com.example.duskmvx.catalog.architecture

import android.content.Context
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.viewbinding.ViewBinding
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.state.doOnResult
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviActivity
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import kotlinx.coroutines.flow.flowOf

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 以手写视图绑定展示框架页面，不要求宿主启用布局生成。
 */
class CatalogTextBinding(context: Context) : ViewBinding {
    val text = TextView(context).apply { textSize = 22f; setPadding(24, 48, 24, 24) }
    override fun getRoot() = text
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 仅在选用的页面继承模型视图基类，宿主其他页面保持原样。
 */
class ArchitectureMvvmActivity : BaseMvvmActivity<CatalogTextBinding, CatalogPageMvvmModel>() {
    override fun createBinding() = CatalogTextBinding(this)
    override fun createViewModel() = ViewModelProvider(this)[CatalogPageMvvmModel::class.java]
    override fun initView() { mViewBinding.text.text = "模型视图正在初始化" }
    override fun initData() = Unit
    override fun initRequest() { mViewModel.launchCallBackFlow(flowOf("模型视图：42"), { mViewBinding.text.text = it }) }
    override fun initObserver() = Unit
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 用创建态收集接住初始化阶段的意图结果并及时读取共享载荷。
 */
class ArchitectureMviActivity : BaseMviActivity<CatalogPageRepository, CatalogPageMviModel, CatalogTextBinding, BaseMviIntent>() {
    override fun createBinding() = CatalogTextBinding(this)
    override fun createViewModel() = ViewModelProvider(this)[CatalogPageMviModel::class.java]
    override fun initView() { mViewBinding.text.text = "意图正在初始化" }
    override fun initData() = Unit
    override fun initRequest() { mViewModel.inputIntent(BaseMviIntent()) }
    override fun initObserver() = Unit
    override fun outputIntentModel(intent: BaseMviIntent) {
        intent.mViewState.doOnResult { mViewBinding.text.text = "意图结果：${intent.mViewState.data}" }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 提供页面模型的仓库依赖，实际项目可在此调用既有网络接口。
 */
class CatalogPageRepository : BaseMviRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 使用公开模型构造器与仓库工厂供页面按生命周期持有。
 */
class CatalogPageMvvmModel : BaseMvvmViewModel<CatalogPageMvvmRepository>() {
    override fun createModel() = CatalogPageMvvmRepository()
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 复用模型视图仓库的公开继承入口。
 */
class CatalogPageMvvmRepository : BaseMvvmRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 将初始意图转成一个结果，由页面消费后显示。
 */
class CatalogPageMviModel : BaseMviViewModel<BaseMviIntent, CatalogPageRepository>() {
    override fun createModel() = CatalogPageRepository()
    override fun handleIntent(intent: BaseMviIntent) {
        flowResult(intent, flowOf(42)) { value ->
            BaseMviIntent(BaseViewState.Default).also { it.mViewState.data = value }
        }
    }
}
