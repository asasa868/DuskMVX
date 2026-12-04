package com.lzq.dawn.page

import androidx.annotation.MainThread
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 提供视图模型生命周期内可读取的最新页面状态。状态值应为不可变对象。 */
interface PageStateSource<S : Any> {
    /** 初值立即可读，慢订阅者只保证获得最新值。 */
    val state: StateFlow<S>
}

/** 提供零重放、零缓冲的一次性页面输出；没有活跃订阅者时丢弃。 */
interface PageEffectSource<E : Any> {
    /**
     * 向本次投递开始时的活跃订阅者并发交接，不受订阅顺序影响。
     * 发送等待全部仍活跃订阅者接收，慢订阅者对发送方形成背压；同一发送协程须等本次交接完成才能发送后续效果。
     * 发送完成不代表业务处理已经完成；订阅者退出只释放自己的交接，发送方取消继续传播。
     */
    val effects: SharedFlow<E>
}

/** 显式选择同一任务键的并发处理方式，不影响任何旧请求入口。 */
enum class TaskPolicy {
    /** 使旧任务失去提交权限并取消它，再启动新任务。 */
    LATEST,

    /** 同键尚有未结束任务时忽略新触发，不执行新任务块。 */
    IGNORE_WHILE_RUNNING,

    /** 允许同键任务并行，各自拥有独立取消句柄。 */
    PARALLEL,
}

/**
 * 尚未结束的已接受任务计数。
 *
 * 控制器发布的映射不可修改；被取消但尚未退出的任务仍计入。
 * @property activeByKey 每个任务键对应的任务数，不保存已经空闲的键。
 */
data class TaskSnapshot(val activeByKey: Map<String, Int>)

/** 将旧状态计算为新状态；归约过程必须快速、无副作用且不能嵌套更新。 */
fun interface StateReducer<S : Any> {
    /** 计算新的不可变状态，异常不会提交部分更新。 */
    fun reduce(previous: S): S
}

/** 在控制器拥有的子任务中执行工作，结果应经任务上下文提交。 */
fun interface PageTask<S : Any, E : Any> {
    /** 从主线程开始，耗时工作由调用方显式切换调度器。 */
    suspend fun run(context: TaskContext<S, E>)
}

/** 映射当前任务的普通异常；取消和过期任务不会进入此回调。 */
fun interface TaskFailure<S : Any, E : Any> {
    /** 在主线程快速更新业务错误；回调自身异常继续向协程异常处理器传播。 */
    fun onFailure(context: TaskContext<S, E>, error: Exception)
}

/** 限定本次任务的页面提交权限，防止被替换或取消的工作覆盖新结果。 */
interface TaskContext<S : Any, E : Any> {
    /** 当前任务；取消只影响本项及其子任务。 */
    val job: Job

    /**
     * 在主线程提交状态；失效时不执行归约器并返回假。
     * @return 有效任务接受本次更新时返回真，同值更新也返回真。
     */
    @MainThread
    fun updateState(reducer: StateReducer<S>): Boolean

    /**
     * 挂起发送一次性输出，无订阅者时丢弃，失效时不开始投递。
     * 已开始投递的输出不能撤回；取消异常继续传播。
     */
    suspend fun emitEffect(effect: E)
}

/** 一次任务提交的结果；被忽略的提交不会借用原任务的句柄。 */
interface TaskHandle {
    /** 此次提交是否实际创建了工作。 */
    val accepted: Boolean

    /** 已接受提交对应的任务，或被忽略提交对应的独立已完成任务。 */
    val job: Job

    /** 可从任意线程取消本句柄；不会取消同键的其他并行任务。 */
    fun cancel()
}
