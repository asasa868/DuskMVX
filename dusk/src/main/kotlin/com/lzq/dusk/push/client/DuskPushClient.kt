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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 日志标签；放在文件级避免内部常量进入公开 ABI。 */
private const val TAG: String = "DuskPush"

/** 有订阅者时的缓冲容量，写满后挂起上游收集而不是丢弃事件。 */
private const val EVENT_BUFFER_CAPACITY: Int = 64

/** 无订阅者期间待发队列容量，超出后丢弃最旧事件。 */
private const val PENDING_EVENT_CAPACITY: Int = 64

/**
 * 推送事件汇聚中心。
 *
 * 有订阅者时直接分发，慢消费导致缓冲写满时挂起上游而不是丢事件；
 * 没有订阅者时进入待发队列，首个订阅者出现后按序补发并清空。
 * 冷启动由通知点击拉起时事件常早于宿主订阅到达，这样既不会丢，也不会像 `replay`
 * 那样把同一事件重复发给之后每一次新订阅。
 */
private class EventHub<T>(private val scope: CoroutineScope) {
    private val lock = Any()
    private val pending = ArrayDeque<T>()
    private var draining = false
    private var watching = false
    private val mutable = MutableSharedFlow<T>(
        extraBufferCapacity = EVENT_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.SUSPEND,
    )

    /** 对外只读的事件流。 */
    val flow: SharedFlow<T> = mutable.asSharedFlow()

    /** 分发一条事件；补发期间或无订阅者时先进入待发队列。 */
    suspend fun emit(value: T) {
        val direct = synchronized(lock) {
            if (!draining && mutable.subscriptionCount.value > 0) {
                true
            } else {
                if (pending.size >= PENDING_EVENT_CAPACITY) pending.removeFirst()
                pending.addLast(value)
                false
            }
        }
        if (direct) mutable.emit(value)
    }

    /** 开始监听订阅者出现，幂等。 */
    fun startWatching() {
        val start = synchronized(lock) {
            if (watching) {
                false
            } else {
                watching = true
                true
            }
        }
        if (!start) return
        scope.launch {
            mutable.subscriptionCount
                .filter { it > 0 }
                .collect { drainPending() }
        }
    }

    /** 把等待期间积压的事件按序补发给当前订阅者，补发期间新到的事件留到下一轮。 */
    private suspend fun drainPending() {
        while (true) {
            val batch: List<T>
            synchronized(lock) {
                batch = if (pending.isEmpty()) emptyList() else pending.toList().also { pending.clear() }
                draining = batch.isNotEmpty()
            }
            if (batch.isEmpty()) return
            batch.forEach { mutable.emit(it) }
        }
    }
}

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

    private val messageHub = EventHub<DuskPushMessage>(scope)

    /** 所有通道合并后的透传消息流。 */
    val messages: SharedFlow<DuskPushMessage> = messageHub.flow

    private val clickHub = EventHub<DuskPushMessage>(scope)

    /** 所有通道合并后的点击事件流；事件先发出，再按配置尝试路由。 */
    val clicks: SharedFlow<DuskPushMessage> = clickHub.flow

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
        // 宿主稍后才订阅时，把这段时间内到达的事件补发一次。
        messageHub.startWatching()
        clickHub.startWatching()
    }

    /** 绑定一个通道：先启动汇聚，再执行注册，注册失败时整体解绑。 */
    private fun bind(binding: Binding) {
        val adapter = binding.adapter
        binding.jobs += scope.launch {
            adapter.token.collect { token -> updateToken(adapter.id, token) }
        }
        binding.jobs += scope.launch {
            adapter.messages.collect { message -> messageHub.emit(message) }
        }
        binding.jobs += scope.launch {
            adapter.clicks.collect { message ->
                clickHub.emit(message)
                if (autoRouteClicks) {
                    message.clickUri?.let { uri -> val _ = runCatching { router(uri) } }
                }
            }
        }
        // 注册放在最后：失败时前面的收集任务已登记，可在 detach 中一并取消。
        binding.jobs += scope.launch {
            try {
                adapter.register()
            } catch (cancelled: CancellationException) {
                // 协程取消必须继续传播，不能被当作注册失败触发解绑与日志。
                throw cancelled
            } catch (error: Throwable) {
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
                try {
                    binding.adapter.unregister()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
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
