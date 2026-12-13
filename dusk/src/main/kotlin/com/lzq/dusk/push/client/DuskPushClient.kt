/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送客户端
 *
 * 把多个通道适配器的 Token、消息与点击汇聚成统一数据流；安装前注册的适配器
 * 按注册顺序排队，安装后立即注册。单个适配器注册失败只记录日志并从汇聚结果中缺席，
 * 不阻断其它通道。
 */
package com.lzq.dusk.push.client

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.util.Log
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 日志标签；放在文件级避免内部常量进入公开 ABI。 */
private const val TAG: String = "DuskPush"

/**
 * 多通道推送客户端。
 *
 * 由 [com.lzq.dusk.push.plugin.PushPlugin] 在延迟阶段创建；宿主通过
 * `DuskPush.client()` 取得同一实例。安装前调用 [register] 只会排队，
 * 不会触碰通道；安装后调用立即触发 `adapter.register()`。
 *
 * 线程安全：注册、注销与安装可在任意线程调用，内部状态由同一把锁保护。
 */
class DuskPushClient internal constructor(
    private val scope: CoroutineScope,
    private val router: (String) -> Boolean = DuskUriRouters::route,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val autoRouteClicks: Boolean = true,
) {
    /** 单个通道的绑定关系与收集任务。 */
    private class Binding(val adapter: DuskPushChannelAdapter) {
        val jobs: MutableList<Job> = CopyOnWriteArrayList()
    }

    private val lock = Any()
    private val pending = LinkedHashMap<String, DuskPushChannelAdapter>()
    private val bindings = LinkedHashMap<String, Binding>()
    private var installed = false

    private val mutableTokens = MutableStateFlow<Map<String, String>>(emptyMap())

    /** 各通道当前 Token，键为通道标识；未就绪或已注销的通道不出现在映射中。 */
    val tokens: StateFlow<Map<String, String>> = mutableTokens.asStateFlow()

    private val mutableMessages = MutableSharedFlow<DuskPushMessage>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 所有通道合并后的透传消息流。 */
    val messages: SharedFlow<DuskPushMessage> = mutableMessages.asSharedFlow()

    private val mutableClicks = MutableSharedFlow<DuskPushMessage>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 所有通道合并后的点击事件流；事件先发出，再按配置尝试路由。 */
    val clicks: SharedFlow<DuskPushMessage> = mutableClicks.asSharedFlow()

    /**
     * 注册一个通道。
     *
     * 安装前调用只进入排队队列，[install] 时按注册顺序执行；安装后调用立即执行。
     * 同一标识重复注册时以最后一次为准（安装后重复注册保持首个绑定不变）。
     */
    fun register(adapter: DuskPushChannelAdapter) {
        synchronized(lock) {
            if (!installed) {
                pending[adapter.id] = adapter
                return
            }
            if (bindings.containsKey(adapter.id)) return
            val binding = Binding(adapter)
            bindings[adapter.id] = binding
            bind(binding)
        }
    }

    /**
     * 注销一个通道。
     *
     * 安装前调用只从排队队列移除；安装后取消全部收集、移除 Token 并调用
     * `adapter.unregister()`。未注册的标识无动作。
     */
    fun unregister(adapterId: String) {
        synchronized(lock) {
            if (pending.remove(adapterId) != null) return
        }
        detach(adapterId, callUnregister = true)
    }

    /**
     * 手动路由一个点击 URI。
     *
     * @return 是否有路由消费了该 URI；注册表为空或未命中时为 false。
     */
    fun handleClickUri(uri: String): Boolean = runCatching { router(uri) }.getOrDefault(false)

    /**
     * 协同申请通知权限。
     *
     * API 33 以下没有运行时通知权限，直接回调 [PermissionStatus.GRANTED]；
     * API 33 及以上转交宿主提供的 [PermissionRequester]。
     */
    @SuppressLint("InlinedApi")
    fun requestNotificationPermission(
        requester: PermissionRequester,
        onResult: (PermissionStatus) -> Unit,
    ) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) {
            onResult(PermissionStatus.GRANTED)
            return
        }
        val permission = Manifest.permission.POST_NOTIFICATIONS
        requester.request(listOf(permission)) { result ->
            onResult(result[permission] ?: PermissionStatus.DENIED)
        }
    }

    /** 激活排队中的通道；重复调用保持幂等。 */
    internal fun install() {
        synchronized(lock) {
            if (installed) return
            installed = true
            val queued = pending.values.map { Binding(it) }
            pending.clear()
            queued.forEach { binding ->
                bindings[binding.adapter.id] = binding
                bind(binding)
            }
        }
    }

    /** 绑定一个通道：先启动汇聚，再执行注册，注册失败时整体解绑。 */
    private fun bind(binding: Binding) {
        val adapter = binding.adapter
        binding.jobs += scope.launch {
            adapter.token.collect { token -> updateToken(adapter.id, token) }
        }
        binding.jobs += scope.launch {
            adapter.messages.collect { message -> mutableMessages.emit(message) }
        }
        binding.jobs += scope.launch {
            adapter.clicks.collect { message ->
                mutableClicks.emit(message)
                if (autoRouteClicks) {
                    message.clickUri?.let { uri -> runCatching { router(uri) } }
                }
            }
        }
        // 注册放在最后：失败时前面的收集任务已登记，可在 detach 中一并取消。
        binding.jobs += scope.launch {
            runCatching { adapter.register() }.onFailure { error ->
                Log.w(TAG, "推送通道注册失败：${adapter.id}", error)
                detach(adapter.id, callUnregister = false)
            }
        }
    }

    /** 解绑通道并可选地调用其注销方法。 */
    private fun detach(adapterId: String, callUnregister: Boolean) {
        val binding = synchronized(lock) { bindings.remove(adapterId) } ?: return
        binding.jobs.forEach { it.cancel() }
        updateToken(adapterId, null)
        if (callUnregister) {
            scope.launch {
                runCatching { binding.adapter.unregister() }.onFailure { error ->
                    Log.w(TAG, "推送通道注销失败：$adapterId", error)
                }
            }
        }
    }

    /** 同步 Token 映射；空值与注销都表现为“缺席”。 */
    private fun updateToken(adapterId: String, token: String?) {
        mutableTokens.update { current ->
            if (token == null) current - adapterId else current + (adapterId to token)
        }
    }
}
