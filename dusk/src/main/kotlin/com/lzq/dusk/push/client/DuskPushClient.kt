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

import android.os.Build
import android.util.Log
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.push.POST_NOTIFICATIONS_PERMISSION
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 日志标签；放在文件级避免内部常量进入公开 ABI。 */
private const val TAG: String = "DuskPush"

/** 有订阅者时的缓冲容量，写满后挂起上游收集而不是丢弃事件。 */
private const val EVENT_BUFFER_CAPACITY: Int = 64

/** 无订阅者期间待发队列容量，超出后丢弃最旧事件。 */
private const val PENDING_EVENT_CAPACITY: Int = 64

/** 同一个适配器实例必须先结束上一次注销，客户端重建时也一样。 */
private object AdapterRegistrations {
    private class Lease {
        val mutex = Mutex()
        var users = 0
    }

    private val leases = IdentityHashMap<DuskPushChannelAdapter, Lease>()

    suspend fun run(adapter: DuskPushChannelAdapter, action: suspend () -> Unit) {
        val lease = synchronized(leases) { leases.getOrPut(adapter, ::Lease).also { it.users++ } }
        try {
            lease.mutex.withLock { action() }
        } finally {
            synchronized(leases) {
                lease.users--
                if (lease.users == 0) leases.remove(adapter)
            }
        }
    }
}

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
@AnyThread
class DuskPushClient internal constructor(
    private val scope: CoroutineScope,
    private val router: (String) -> Boolean = DuskUriRouters::route,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val autoRouteClicks: Boolean = true,
) {
    /** 先发布绑定身份，再启动协程，以支持同步重入和立即调度。 */
    private inner class Binding(val id: String, val adapter: DuskPushChannelAdapter) {
        val job: Job = scope.launch(start = CoroutineStart.LAZY) { bind(this@Binding) }
    }

    private val lock = Any()
    private val pending = LinkedHashMap<String, DuskPushChannelAdapter>()
    private val bindings = LinkedHashMap<String, Binding>()
    private var installed = false
    private var closed = false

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
        val id = adapter.id
        val binding = synchronized(lock) {
            if (closed) return
            if (!installed) {
                pending[id] = adapter
                return
            }
            if (bindings.containsKey(id)) return
            Binding(id, adapter).also { bindings[id] = it }
        }
        binding.job.start()
    }

    /**
     * 注销一个通道。
     *
     * 安装前调用只从排队队列移除；安装后取消收集并移除令牌。
     * 已开始注册的适配器会在注册退出后调用 `adapter.unregister()`。未注册的标识无动作。
     */
    fun unregister(adapterId: String) {
        val binding = synchronized(lock) {
            if (pending.remove(adapterId) != null) return
            val current = bindings[adapterId] ?: return
            removeBinding(current)
            current
        }
        binding.job.cancel()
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
    @MainThread
    fun requestNotificationPermission(
        requester: PermissionRequester,
        onResult: (PermissionStatus) -> Unit,
    ) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) {
            onResult(PermissionStatus.GRANTED)
            return
        }
        val permission = POST_NOTIFICATIONS_PERMISSION
        requester.request(listOf(permission)) { result ->
            onResult(result[permission] ?: PermissionStatus.DENIED)
        }
    }

    /** 激活排队中的通道；重复调用保持幂等。 */
    internal fun install() {
        val queued = synchronized(lock) {
            if (installed || closed) return
            installed = true
            val queued = pending.map { (id, adapter) -> Binding(id, adapter) }
            pending.clear()
            queued.forEach { bindings[it.id] = it }
            queued
        }
        queued.forEach { it.job.start() }
        // 宿主稍后才订阅时，把这段时间内到达的事件补发一次。
        messageHub.startWatching()
        clickHub.startWatching()
    }

    /** 使旧客户端失效，并在各绑定退出时注销已开始注册的适配器。 */
    internal fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            pending.clear()
            bindings.clear()
            mutableTokens.value = emptyMap()
        }
        scope.cancel()
    }

    /** 先启动汇聚，再注册；绑定结束时等收集退出，并清理已尝试的注册。 */
    @MainThread
    private suspend fun bind(binding: Binding) {
        AdapterRegistrations.run(binding.adapter) {
            var attemptedRegistration = false
            try {
                supervisorScope {
                    if (!isCurrent(binding)) return@supervisorScope
                    try {
                        collectEvents(binding)
                        ensureActive()
                        if (!isCurrent(binding)) return@supervisorScope
                        attemptedRegistration = true
                        try {
                            binding.adapter.register()
                        } catch (_: CancellationException) {
                            // 适配器自行取消注册时保留绑定，客户端取消时退出并注销。
                            ensureActive()
                        } catch (error: Throwable) {
                            synchronized(lock) { removeBinding(binding) }
                            Log.w(TAG, "推送通道注册失败：${binding.id}", error)
                            return@supervisorScope
                        }
                        awaitCancellation()
                    } finally {
                        coroutineContext.cancelChildren()
                    }
                }
            } finally {
                if (attemptedRegistration) withContext(NonCancellable) { unregisterAdapter(binding) }
            }
        }
    }

    private fun CoroutineScope.collectEvents(binding: Binding) {
        val adapter = binding.adapter
        launch(start = CoroutineStart.UNDISPATCHED) {
            adapter.token.collect { token -> updateToken(binding, token) }
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            adapter.messages.collect { message ->
                if (isCurrent(binding)) messageHub.emit(message)
            }
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            adapter.clicks.collect { message ->
                if (!isCurrent(binding)) return@collect
                clickHub.emit(message)
                if (autoRouteClicks && isCurrent(binding)) {
                    message.clickUri?.let { uri -> val _ = runCatching { router(uri) } }
                }
            }
        }
    }

    @MainThread
    private suspend fun unregisterAdapter(binding: Binding) {
        try {
            binding.adapter.unregister()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w(TAG, "推送通道注销失败：${binding.id}", error)
        }
    }

    private fun isCurrent(binding: Binding): Boolean = synchronized(lock) { bindings[binding.id] === binding }

    /** 在持锁时一并移除绑定与其令牌，避免覆盖同标识的新绑定。 */
    private fun removeBinding(binding: Binding) {
        if (bindings[binding.id] !== binding) return
        bindings.remove(binding.id)
        mutableTokens.value = mutableTokens.value - binding.id
    }

    private fun updateToken(binding: Binding, token: String?) {
        synchronized(lock) {
            if (bindings[binding.id] !== binding) return
            val current = mutableTokens.value
            mutableTokens.value = if (token == null) current - binding.id else current + (binding.id to token)
        }
    }
}
