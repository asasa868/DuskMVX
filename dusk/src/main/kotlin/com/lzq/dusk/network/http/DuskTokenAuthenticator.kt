/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:02
 * @version 2.0.0
 * @description: 并发单飞 401 令牌刷新协调器
 *
 * 多个并发请求同时遇到 401 时，[kotlinx.coroutines.sync.Mutex] 保证同一时刻只有一个协程执行
 * 宿主的 `refreshToken`，其余协程在锁内读到新令牌后直接重试；刷新失败时同代并发等待者共享
 * 一次失败结果，只通知一次会话过期，之后的新请求仍可重新尝试，超过重试阈值立即停止，绝不自环刷新。
 */
package com.lzq.dusk.network.http

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * 单飞令牌刷新协调器。
 *
 * @param refreshToken 刷新动作，必须使用**不附带认证头**的独立通道，避免刷新请求自身再次 401 形成死循环。
 * @param initialToken 初始令牌，可为空。
 * @param onSessionExpired 刷新失败时的会话过期回调，每个失败周期只触发一次。
 * @param maxRefreshAttempts 同一次请求允许的最大刷新次数，默认一次，超过后直接返回最后一次结果。
 */
@AnyThread
class DuskTokenAuthenticator(
    private val refreshToken: suspend (staleToken: String?) -> String?,
    initialToken: String? = null,
    private val onSessionExpired: () -> Unit = {},
    private val maxRefreshAttempts: Int = DEFAULT_MAX_REFRESH_ATTEMPTS,
) {
    private val tokenRef = AtomicReference(initialToken)
    private val refreshMutex = Mutex()
    private val expiredNotified = AtomicBoolean(false)

    /** 刷新尝试完成序号；每次失败递增，用于让同一代并发 401 共享一次失败结果。 */
    private val refreshSeq = AtomicLong(0L)

    /** 最近一次失败的刷新结果；锁内读写，[updateToken] 跨线程清空并为可见性加 volatile。 */
    @Volatile
    private var lastFailure: RefreshFailure? = null

    /** 一次失败刷新的记录：对应过期令牌与完成序号，用于识别同一代并发等待者。 */
    private class RefreshFailure(val staleToken: String?, val completedSeq: Long)

    init {
        require(maxRefreshAttempts > 0) {
            DuskErrorText.resolveKey("dusk_error_auth_max_refresh_attempts_positive")
        }
    }

    /** 当前令牌，可能为空。 */
    val currentToken: String?
        get() = tokenRef.get()

    /** 登录、登出或宿主自行刷新后同步令牌，同时解除过期通知的抑制状态。 */
    fun updateToken(token: String?) {
        tokenRef.set(token)
        expiredNotified.set(false)
        lastFailure = null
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
        // 入口序号在发请求前捕获：与本次入口并发的 401 才能复用同一次失败，之后的新请求仍可重试。
        val entrySeq = refreshSeq.get()
        var credential = tokenRef.get()
        var result = block(credential)
        var attempt = 0
        while (isUnauthorized(result) && attempt < maxRefreshAttempts) {
            attempt++
            val refreshed = refreshSingleFlight(credential, entrySeq)
            if (refreshed == null) return result
            credential = refreshed
            result = block(credential)
        }
        return result
    }

    /**
     * 单飞刷新：只有真正持有过期令牌的协程会执行刷新，其余协程直接复用新令牌或同代失败结果。
     *
     * @return 新令牌；刷新失败或返回空时为空值。
     */
    suspend fun refreshSingleFlight(staleToken: String?): String? =
        refreshSingleFlight(staleToken, refreshSeq.get())

    /**
     * 带入口序号单飞刷新。
     *
     * 失败会在锁内记录本次完成序号：在刷新完成前就已发起请求的同代等待者直接共享失败，
     * 不再逐个重试 `refreshToken`；刷新取消不记录失败、不触发过期通知，等待者可以继续尝试。
     */
    private suspend fun refreshSingleFlight(staleToken: String?, entrySeq: Long): String? =
        refreshMutex.withLock {
            val current = tokenRef.get()
            if (current != null && current != staleToken) return current
            val failed = lastFailure
            if (failed != null && failed.staleToken == staleToken && failed.completedSeq > entrySeq) return null
            val refreshed = try {
                refreshToken(staleToken)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                null
            }
            if (refreshed.isNullOrBlank()) {
                lastFailure = RefreshFailure(staleToken, refreshSeq.incrementAndGet())
                notifyExpiredOnce()
                null
            } else {
                lastFailure = null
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
