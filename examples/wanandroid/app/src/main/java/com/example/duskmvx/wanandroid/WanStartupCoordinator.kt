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

import com.example.duskmvx.wanandroid.core.DuskFavoriteGateway
import com.example.duskmvx.wanandroid.core.FavoriteCollectionIds
import com.example.duskmvx.wanandroid.core.WanSettings
import com.example.duskmvx.wanandroid.core.WanStorage
import com.lzq.dusk.session.DuskCookieJar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface WanStartupState {
    data object Restoring : WanStartupState
    data class Ready(val sessionGeneration: Long) : WanStartupState
    data class Failed(val error: Throwable) : WanStartupState
}

internal class WanStartupCoordinator {
    private val restoreMutex = Mutex()
    private val stateFlow = MutableStateFlow<WanStartupState>(WanStartupState.Restoring)
    val state: StateFlow<WanStartupState> = stateFlow.asStateFlow()

    /** 重试前立即展示恢复态，避免按钮点击后继续停留在旧失败页。 */
    fun markRestoring() {
        stateFlow.value = WanStartupState.Restoring
    }

    suspend fun restore(block: suspend () -> Long) {
        restoreMutex.withLock {
            stateFlow.value = WanStartupState.Restoring
            try {
                stateFlow.value = WanStartupState.Ready(block())
            } catch (cancelled: CancellationException) {
                stateFlow.value = WanStartupState.Failed(cancelled)
                throw cancelled
            } catch (error: Throwable) {
                stateFlow.value = WanStartupState.Failed(error)
            }
        }
    }

    /** Worker 抢跑时等待恢复结论，失败状态向调用方显式传递。 */
    suspend fun awaitReady(): WanStartupState {
        return stateFlow.first { it !is WanStartupState.Restoring }
    }
}

/** 启动水合顺序固定：先本地设置与用户，再会话与收藏，全部成功后才绑定当前账号。 */
internal suspend fun restoreWanStartup(
    storage: WanStorage,
    cookies: DuskCookieJar,
    collectionIds: FavoriteCollectionIds,
    favoriteGateway: DuskFavoriteGateway,
    environment: () -> String,
    onStorageReady: (WanSettings) -> Unit = {},
): Long {
    storage.hydrateOrThrow()
    cookies.hydrate()
    collectionIds.hydrateOrThrow()
    favoriteGateway.hydrateOrThrow()
    val generation = favoriteGateway.sessionGeneration()
    favoriteGateway.bindSession(generation, storage.user.value.id.takeIf { it > 0 }, environment())
    onStorageReady(storage.settings.value)
    return favoriteGateway.sessionGeneration()
}
