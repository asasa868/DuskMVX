package com.example.duskmvx.catalog.architecture

import android.os.Bundle
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.lzq.dawn.base.RegisterEventBus
import com.lzq.dawn.base.view.BaseRootFragment
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.v.BaseMviFragment
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.util.network.NetworkType
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:18:30+08:00
 * @version 0.0.32
 * @description 为片段接入提供保留原生宿主的独立页面，重建时由片段管理器恢复页面。
 */
class CatalogFragmentActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ViewCompat.setOnApplyWindowInsetsListener(column) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        fun button(label: String, action: () -> Unit) {
            column.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        button("模型视图片段") {
            supportFragmentManager.beginTransaction().replace(CONTAINER, ArchitectureMvvmFragment(), "mvvm").commit()
        }
        button("意图片段") {
            supportFragmentManager.beginTransaction().replace(CONTAINER, ArchitectureMviFragment(), "mvi").commit()
        }
        button("发送片段事件") { EventBusUtils.postEvent(CatalogFragmentEvent(7)) }
        button("短暂显示加载") {
            val fragment = supportFragmentManager.findFragmentById(CONTAINER) as? BaseRootFragment
            fragment?.showLoading("片段加载")
            lifecycleScope.launch { delay(800); fragment?.hideLoading() }
        }
        column.addView(FrameLayout(this).apply { id = CONTAINER }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(column)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().add(CONTAINER, ArchitectureMvvmFragment(), "mvvm").commitNow()
        }
    }

    companion object { const val CONTAINER = 0x270123 }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:18:30+08:00
 * @version 0.0.32
 * @description 只在视图存在时消费事件，模型由片段保存，视图绑定由框架释放。
 */
@RegisterEventBus
class ArchitectureMvvmFragment : BaseMvvmFragment<CatalogTextBinding, CatalogPageMvvmModel>() {
    private var connected: Boolean? = null
    var receivedEvents = 0
        private set
    val textForExample: TextView get() = mViewBinding.text
    val modelForExample get() = mViewModel
    override fun createBinding() = CatalogTextBinding(requireContext())
    override fun createViewModel() = ViewModelProvider(this)[CatalogPageMvvmModel::class.java]
    override fun initView() { mViewBinding.text.text = "片段正在初始化" }
    override fun initData() = Unit
    override fun initRequest() {
        mViewModel.launchCallBackFlow(flowOf(42), { mViewBinding.text.text = "模型视图片段：$it" })
    }
    override fun initObserver() = Unit
    override fun getNetConnected() = connected
    override fun onConnected(networkType: NetworkType?) { connected = true }
    override fun onDisconnected() { connected = false }

    /** 事件投递时再次检查当前视图，避免保留片段的旧视图。 */
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onCatalogEvent(event: CatalogFragmentEvent) {
        if (view != null) {
            receivedEvents++
            mViewBinding.text.text = "片段事件：${event.value}"
        }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:18:30+08:00
 * @version 0.0.32
 * @description 在视图创建态订阅意图，销毁和重建时由框架取消旧收集者。
 */
class ArchitectureMviFragment : BaseMviFragment<CatalogPageRepository, CatalogPageMviModel, CatalogTextBinding, BaseMviIntent>() {
    private var connected: Boolean? = null
    var outputs = 0
        private set
    val textForExample: TextView get() = mViewBinding.text
    override fun createBinding() = CatalogTextBinding(requireContext())
    override fun createViewModel() = ViewModelProvider(this)[CatalogPageMviModel::class.java]
    override fun initView() { mViewBinding.text.text = "意图片段正在初始化" }
    override fun initData() = Unit
    override fun initRequest() { mViewModel.inputIntent(BaseMviIntent()) }
    override fun initObserver() = Unit
    override fun getNetConnected() = connected
    override fun onConnected(networkType: NetworkType?) { connected = true }
    override fun onDisconnected() { connected = false }
    override fun outputViewIntent(intent: BaseMviIntent) {
        if (intent.mViewState is com.lzq.dawn.base.state.BaseViewState.Result) {
            outputs++
            mViewBinding.text.text = "意图片段：${intent.mViewState.data}"
        }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:18:30+08:00
 * @version 0.0.32
 * @description 使用自有事件类型隔离其他业务订阅，不向宿主事件类型写入测试值。
 */
data class CatalogFragmentEvent(val value: Int)
