/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:40
 * @version 2.0.0
 * @description: 页面单向数据流控制器
 *
 * 状态一律以不可变快照通过 `StateFlow` 暴露，一次性效果走零重放有界通道；
 * 可选接入 `SavedStateHandle` 与 `kotlinx.serialization` 完成进程死亡恢复，
 * 并以内置字节阈值防止误写大列表触发 `TransactionTooLargeException`。
 */
package com.lzq.dusk.core.state

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import com.lzq.dusk.core.util.DuskDispatchers

/**
 * 页面状态与一次性效果的组合式控制器。
 *
 * @param initialState 无可恢复快照时使用的初始状态。
 * @param dispatchers 控制器内部使用的调度器集合。
 * @param savedStateHandle 进程死亡恢复句柄，为空时不做任何持久化。
 * @param stateSerializer 状态序列化器，与 [savedStateHandle] 同时提供才会启用恢复。
 */
class PageController<S : Any, E : Any>(
    initialState: S,
    private val dispatchers: DuskDispatchers,
    private val savedStateHandle: SavedStateHandle? = null,
    private val stateSerializer: KSerializer<S>? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.mainImmediate)
    private val stateFlow = MutableStateFlow(restoreState(initialState))
    private val effectChannel = Channel<E>(
        capacity = EFFECT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 当前界面状态。 */
    val uiState: StateFlow<S> = stateFlow.asStateFlow()

    /** 一次性效果流，零重放，晚订阅者拿不到历史事件。 */
    val effects: Flow<E> = effectChannel.receiveAsFlow()

    /** 以归约函数更新状态。 */
    fun updateState(reducer: (S) -> S) {
        stateFlow.value = reducer(stateFlow.value)
    }

    /** 直接替换状态。 */
    fun setState(state: S) {
        stateFlow.value = state
    }

    /** 投递一次性效果。 */
    suspend fun emitEffect(effect: E) {
        effectChannel.send(effect)
    }

    /** 尝试投递一次性效果，缓冲已满时按策略丢弃最旧事件。 */
    fun tryEmitEffect(effect: E): Boolean = effectChannel.trySend(effect).isSuccess

    /**
     * 在控制器作用域内启动任务。
     *
     * 任务内部的取消异常原样穿透，不做任何包装或吞掉。
     */
    fun launchTask(block: suspend CoroutineScope.() -> Unit): Job = scope.launch { block() }

    /**
     * 在控制器作用域内启动任务，并把非取消异常交给 [onError] 处理。
     *
     * 取消异常同样原样穿透，避免把正常取消误判成业务失败。
     */
    fun launchTask(onError: (Throwable) -> Unit, block: suspend CoroutineScope.() -> Unit): Job = scope.launch {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            onError(error)
        }
    }

    /**
     * 把当前状态写入进程死亡恢复句柄。
     *
     * @return 是否成功写入；未配置序列化器、序列化失败或超出字节阈值时返回 `false`。
     */
    fun saveState(): Boolean {
        val handle = savedStateHandle ?: return false
        val serializer = stateSerializer ?: return false
        val encoded = runCatching { json.encodeToString(serializer, stateFlow.value) }.getOrNull() ?: return false
        if (encoded.toByteArray(Charsets.UTF_8).size > MAX_STATE_BYTES) return false
        handle[STATE_KEY] = encoded
        return true
    }

    /** 释放控制器作用域与效果通道。 */
    fun close() {
        effectChannel.close()
        scope.cancel()
    }

    private fun restoreState(initialState: S): S {
        val handle = savedStateHandle ?: return initialState
        val serializer = stateSerializer ?: return initialState
        val raw = handle.get<String>(STATE_KEY) ?: return initialState
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(initialState)
    }

    companion object {
        /** 状态快照在 `SavedStateHandle` 中的固定键。 */
        const val STATE_KEY: String = "com.lzq.dusk.page.state"

        /** 状态快照允许的最大字节数，超过后拒绝写入以规避事务超限。 */
        const val MAX_STATE_BYTES: Int = 64 * 1024

        /** 一次性效果缓冲上限。 */
        private const val EFFECT_BUFFER = 64

        /** 控制器内部使用的宽松 JSON 配置。 */
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
