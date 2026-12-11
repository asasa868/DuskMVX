/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 单飞刷新配方
 *
 * 并发刷新共享同一次在途请求，失败或取消后自动释放，下一次调用可以真正重试。
 */
package com.example.duskmvx.wanandroid.core.recipes

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// region snippet:recipe.single-flight
/**
 * 单飞刷新：并发调用只触发一次 [refresh]，结束后允许下一次重试。
 *
 * [scope] 必须带 `SupervisorJob`（`viewModelScope` 默认如此），一次刷新失败不会取消整页。
 */
class SingleFlightRefresher(private val refresh: suspend () -> String) {
    private val mutex = Mutex()
    private var inFlight: Deferred<String>? = null

    /** 加入当前在途刷新；没有在途请求时以 [scope] 启动一次。 */
    suspend fun run(scope: CoroutineScope): String {
        val job = mutex.withLock {
            inFlight?.takeIf { it.isActive } ?: scope.async {
                try {
                    refresh()
                } finally {
                    mutex.withLock { inFlight = null }
                }
            }.also { inFlight = it }
        }
        return job.await()
    }
}
// endregion
