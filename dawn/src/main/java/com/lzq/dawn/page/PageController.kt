package com.lzq.dawn.page

import android.os.Looper
import androidx.annotation.MainThread
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 可组合到现有视图模型中的页面状态、一次性输出与按键任务控制器。
 *
 * 构造、主动状态更新、任务提交和显式关闭要求主线程。取消句柄可在任意线程使用。
 * 传入作用域必须包含宿主任务；宿主取消时自动关闭，显式关闭不取消借用的宿主。
 * @param initialState 立即可读的不可变初值。
 * @param parentScope 通常传入视图模型作用域，决定页面数据和任务的寿命。
 * @throws IllegalStateException 不在主线程构造时抛出。
 * @throws IllegalArgumentException 作用域没有宿主任务时抛出。
 */
class PageController<S : Any, E : Any> @MainThread constructor(
    initialState: S,
    parentScope: CoroutineScope,
) : PageStateSource<S>, PageEffectSource<E>, AutoCloseable {
    private val parent = parentScope.coroutineContext[Job].also {
        requireMainThread()
        requireNotNull(it) { "页面控制器的作用域必须包含宿主任务" }
    }!!
    private val lock = Any()
    private val mutableState = MutableStateFlow(initialState)
    private val effectFlow = TransientEffectFlow<E>()
    private val mutableTasks = MutableStateFlow(TaskSnapshot(emptyMap()))
    private val entries = LinkedHashMap<String, Entry>()
    private var closed = false
    private var reducing = false
    private val supervisor = SupervisorJob(parent)
    private val scope = CoroutineScope(parentScope.coroutineContext + supervisor + Dispatchers.Main.immediate)

    // 独立的无子任务观察哨会在宿主取消时立即结束，不等待不合作的工作退出。
    private val lifetime = Job(parent)

    override val state = mutableState.asStateFlow()
    override val effects = effectFlow.flow

    /** 当前未结束任务的不可变计数快照，不包含其他旧入口启动的请求。 */
    val tasks = mutableTasks.asStateFlow()

    init {
        lifetime.invokeOnCompletion { closeInternal() }
        if (!parent.isActive) closeInternal()
    }

    /**
     * 同步更新页面状态，适用于输入编辑等不属于请求结果的事件。
     * @throws IllegalStateException 非主线程、已经关闭或归约器嵌套更新时抛出。
     */
    @MainThread
    fun updateState(reducer: StateReducer<S>) {
        requireMainThread()
        synchronized(lock) {
            check(!closed) { "页面控制器已经关闭" }
            val next = reduce(reducer)
            check(!closed) { "状态归约期间页面控制器已经关闭" }
            mutableState.value = next
        }
    }

    /**
     * 按显式策略提交任务；结果必须经任务上下文提交才能受到过期保护。
     *
     * 同键仍有活动任务时不能切换策略。忽略重复时返回独立已完成句柄。
     * @param key 控制器内的非空白任务键，不跨页面共享。
     * @param policy 本次任务采用的同键策略，没有隐式默认值。
     * @param onFailure 当前任务普通异常的映射器，取消不进入此回调。
     * @param block 从主线程开始执行的工作。
     * @return 本次提交的独立任务句柄。
     * @throws IllegalArgumentException 键为空白或同键混用策略时抛出。
     * @throws IllegalStateException 非主线程或控制器已关闭时抛出。
     */
    @MainThread
    fun launchTask(
        key: String,
        policy: TaskPolicy,
        onFailure: TaskFailure<S, E>,
        block: PageTask<S, E>,
    ): TaskHandle {
        requireMainThread()
        require(key.isNotBlank()) { "任务键不能为空白" }
        val record: RunningTask
        val previous: RunningTask?
        synchronized(lock) {
            check(!closed && supervisor.isActive) { "页面控制器已经关闭" }
            val entry = entries[key]
            require(entry == null || entry.policy == policy) { "同键任务运行期间不能切换策略" }
            if (entry != null && policy == TaskPolicy.IGNORE_WHILE_RUNNING) {
                return Handle(false, Job().also { it.complete() })
            }
            val target = entry ?: Entry(policy).also { entries[key] = it }
            record = RunningTask(key, policy)
            record.job = scope.launch(start = CoroutineStart.LAZY) { execute(record, onFailure, block) }
            previous = if (policy == TaskPolicy.LATEST) target.latest else null
            target.running.add(record)
            if (policy == TaskPolicy.LATEST) target.latest = record
            // 先登记再安装终态回调，已被宿主取消的惰性任务也能正确清理。
            record.job.invokeOnCompletion { finish(record) }
            publishTasks()
        }
        previous?.job?.cancel()
        record.job.start()
        return Handle(true, record.job)
    }

    /** 幂等关闭本控制器，清空键登记并取消自己的子任务，不关闭借用资源。 */
    @MainThread
    override fun close() {
        requireMainThread()
        closeInternal()
    }

    private suspend fun execute(record: RunningTask, onFailure: TaskFailure<S, E>, block: PageTask<S, E>) {
        val context = Context(record)
        try {
            block.run(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (context.reductionFailure === error) throw error
            if (synchronized(lock) { mayCommit(record) }) onFailure.onFailure(context, error)
        }
    }

    private fun reduce(reducer: StateReducer<S>): S {
        check(!reducing) { "状态归约器不能嵌套更新状态" }
        reducing = true
        return try {
            reducer.reduce(mutableState.value)
        } finally {
            reducing = false
        }
    }

    private fun mayCommit(record: RunningTask): Boolean {
        if (closed || !record.job.isActive) return false
        val entry = entries[record.key] ?: return false
        return record in entry.running && (record.policy != TaskPolicy.LATEST || entry.latest === record)
    }

    private fun finish(record: RunningTask) {
        synchronized(lock) {
            val entry = entries[record.key] ?: return
            if (!entry.running.remove(record)) return
            if (entry.latest === record) entry.latest = null
            if (entry.running.isEmpty()) entries.remove(record.key)
            publishTasks()
        }
    }

    private fun publishTasks() {
        val counts = entries.mapValuesTo(LinkedHashMap()) { it.value.running.size }
        mutableTasks.value = TaskSnapshot(Collections.unmodifiableMap(counts))
    }

    private fun closeInternal() {
        synchronized(lock) {
            if (closed) return
            closed = true
            entries.clear()
            mutableTasks.value = TaskSnapshot(emptyMap())
        }
        supervisor.cancel()
        lifetime.cancel()
    }

    private inner class Entry(val policy: TaskPolicy) {
        val running = LinkedHashSet<RunningTask>()
        var latest: RunningTask? = null
    }

    private inner class RunningTask(val key: String, val policy: TaskPolicy) {
        lateinit var job: Job
    }

    private inner class Context(private val record: RunningTask) : TaskContext<S, E> {
        var reductionFailure: Throwable? = null
        override val job: Job get() = record.job

        override fun updateState(reducer: StateReducer<S>): Boolean {
            requireMainThread()
            synchronized(lock) {
                if (!mayCommit(record)) return false
                val next = try {
                    reduce(reducer)
                } catch (error: Throwable) {
                    reductionFailure = error
                    throw error
                }
                if (!mayCommit(record)) return false
                mutableState.value = next
                return true
            }
        }

        override suspend fun emitEffect(effect: E) {
            currentCoroutineContext().ensureActive()
            if (!synchronized(lock) { mayCommit(record) }) return
            coroutineScope {
                val sender = currentCoroutineContext()[Job]!!
                // 额外观察真实任务，同时保留调用链自己的超时与取消关系。
                val watcher = Job(record.job)
                watcher.invokeOnCompletion { if (record.job.isCancelled) sender.cancel() }
                try {
                    withContext(Dispatchers.Main.immediate) {
                        if (synchronized(lock) { mayCommit(record) }) effectFlow.emit(effect)
                    }
                } finally {
                    watcher.complete()
                }
            }
        }
    }

    private class Handle(override val accepted: Boolean, override val job: Job) : TaskHandle {
        override fun cancel() { job.cancel() }
    }
}

private fun requireMainThread() {
    check(Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper()) {
        "页面控制器的此操作必须在主线程调用"
    }
}
