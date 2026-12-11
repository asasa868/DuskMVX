/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:02
 * @version 2.0.0
 * @description: 并发单飞 401 令牌刷新协调器
 *
 * 多个并发请求同时遇到 401 时，[kotlinx.coroutines.sync.Mutex] 保证同一时刻只有一个协程执行
 * 宿主的 `refreshToken`，其余协程在锁内读到新令牌后直接重试；刷新失败只通知一次会话过期，
 * 超过重试阈值立即停止，绝不自环刷新。
 */
package com.lzq.dusk.network.http

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 单飞令牌刷新协调器。
 *
 * @param refreshToken 刷新动作，必须使用**不附带认证头**的独立通道，避免刷新请求自身再次 401 形成死循环。
 * @param initialToken 初始令牌，可为空。
 * @param onSessionExpired 刷新失败时的会话过期回调，每个失败周期只触发一次。
 * @param maxRefreshAttempts 同一次请求允许的最大刷新次数，默认一次，超过后直接返回最后一次结果。
 */
class DuskTokenAuthenticator(
    private val refreshToken: suspend (staleToken: String?) -> String?,
    initialToken: String? = null,
    private val onSessionExpired: () -> Unit = {},
    private val maxRefreshAttempts: Int = DEFAULT_MAX_REFRESH_ATTEMPTS,
) {
    private val tokenRef = AtomicReference(initialToken)
    private val refreshMutex = Mutex()
    private val expiredNotified = AtomicBoolean(false)

    init {
        require(maxRefreshAttempts > 0) { "最大刷新次数必须大于零" }
    }

    /** 当前令牌，可能为空。 */
    val currentToken: String?
        get() = tokenRef.get()

    /** 登录、登出或宿主自行刷新后同步令牌，同时解除过期通知的抑制状态。 */
    fun updateToken(token: String?) {
        tokenRef.set(token)
        expiredNotified.set(false)
    }

    /**
     * 执行一次带刷新的请求。
     *
     * @param block 使用传入令牌发起请求并返回原始结果。
     * @param isUnauthorized 判断原始结果是否代表凭据失效。
     * @return 首次成功结果，或重试阈值耗尽后的最后一次结果。
     */
    suspend fun <T> execute(
        block: suspend (credential: String?) -> T,
        isUnauthorized: (T) -> Boolean,
    ): T {
        var credential = tokenRef.get()
        var result = block(credential)
        var attempt = 0
        while (isUnauthorized(result) && attempt < maxRefreshAttempts) {
            attempt++
            val refreshed = refreshSingleFlight(credential)
            if (refreshed == null) return result
            credential = refreshed
            result = block(credential)
        }
        return result
    }

    /**
     * 单飞刷新：只有真正持有过期令牌的协程会执行刷新，其余协程直接复用新令牌。
     *
     * @return 新令牌；刷新失败或返回空时为空值。
     */
    suspend fun refreshSingleFlight(staleToken: String?): String? = refreshMutex.withLock {
        val current = tokenRef.get()
        if (current != null && current != staleToken) return current
        val refreshed = try {
            refreshToken(staleToken)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            null
        }
        if (refreshed.isNullOrBlank()) {
            notifyExpiredOnce()
            null
        } else {
            tokenRef.set(refreshed)
            expiredNotified.set(false)
            refreshed
        }
    }

    private fun notifyExpiredOnce() {
        if (expiredNotified.compareAndSet(false, true)) onSessionExpired()
    }

    companion object {
        /** 默认最大刷新次数。 */
        const val DEFAULT_MAX_REFRESH_ATTEMPTS: Int = 1
    }
}
