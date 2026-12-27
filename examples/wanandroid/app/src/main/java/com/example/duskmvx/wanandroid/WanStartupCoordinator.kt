/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/26 20:15
 * @version 2.11.3
 * @description: 启动恢复与会话就绪协调
 *
 * 恢复顺序由宿主传入，协调器只负责提供可等待状态，避免后台任务把未恢复误判为换号。
 */
package com.example.duskmvx.wanandroid

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

internal sealed interface WanStartupState {
    data object Restoring : WanStartupState
    data class Ready(val sessionGeneration: Long) : WanStartupState
    data class Failed(val error: Throwable) : WanStartupState
}

internal class WanStartupCoordinator {
    private val stateFlow = MutableStateFlow<WanStartupState>(WanStartupState.Restoring)
    val state: StateFlow<WanStartupState> = stateFlow.asStateFlow()

    suspend fun restore(block: suspend () -> Long) {
        stateFlow.value = WanStartupState.Restoring
        try {
            stateFlow.value = WanStartupState.Ready(block())
        } catch (error: Throwable) {
            stateFlow.value = WanStartupState.Failed(error)
            throw error
        }
    }

    /** Worker 抢跑时等待恢复结论，失败状态向调用方显式传递。 */
    suspend fun awaitReady(): WanStartupState {
        return stateFlow.first { it !is WanStartupState.Restoring }
    }
}
