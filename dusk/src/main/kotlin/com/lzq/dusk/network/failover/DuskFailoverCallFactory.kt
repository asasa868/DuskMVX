/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 域名容灾调用工厂
 *
 * 以 `Call.Factory` 包装底层客户端，在传输层失败时按策略重放到备用地址。
 * 包装发生在 Call 层而不是拦截器层，因此宿主用 `withClient` 复用自有客户端时同样生效。
 */
package com.lzq.dusk.network.failover

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.network.http.rewriteRequestBaseUrl
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KClass
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.Timeout

/**
 * 域名容灾调用工厂。
 *
 * 每个工厂持有一份独立的熔断状态，同一 [DuskNetwork] 派生的所有调用共享该状态；
 * 不同网络实例即使策略相同也不会互相影响。
 *
 * @param delegate 真实执行请求的底层工厂，通常是框架自建客户端或宿主复用的客户端。
 * @param policy 容灾策略。
 * @param clock 毫秒时钟，测试可注入可控时钟。
 */
@AnyThread
class DuskFailoverCallFactory internal constructor(
    private val delegate: Call.Factory,
    private val policy: DuskFailoverPolicy,
    private val state: DuskFailoverState,
) : Call.Factory {
    /** 创建持有独立熔断状态的容灾工厂。 */
    constructor(
        delegate: Call.Factory,
        policy: DuskFailoverPolicy,
        clock: () -> Long = System::currentTimeMillis,
    ) : this(delegate, policy, DuskFailoverState(policy, clock))

    override fun newCall(request: Request): Call = DuskFailoverCall(delegate, policy, state, request)
}

/**
 * 把容灾重放挂到 OkHttp 拦截器链上。
 *
 * 仅用于无法注入 `Call.Factory` 的通道（如 WebSocket 握手）：应用拦截器可以多次调用 `chain.proceed`，
 * 在与 [DuskFailoverCall] 相同的熔断状态与失败分类下重放到备用地址。
 */
internal class DuskFailoverInterceptor(
    private val policy: DuskFailoverPolicy,
    private val state: DuskFailoverState,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val plan = state.plan(original)
        var lastError: IOException? = null
        for (index in plan.candidates.indices) {
            val candidate = plan.candidates[index]
            if (chain.call().isCanceled()) throw IOException(DuskErrorText.resolveKey("dusk_error_request_cancelled"))
            try {
                val response = chain.proceed(candidate.request)
                state.onResponse(candidate)
                return response
            } catch (error: IOException) {
                lastError = error
                state.onFailure(candidate, error)
                if (plan.nextIndex(index, candidate, error, policy) == null) throw error
                if (chain.call().isCanceled()) throw IOException(DuskErrorText.resolveKey("dusk_error_request_cancelled"))
            }
        }
        throw lastError ?: IOException(DuskErrorText.resolveKey("dusk_error_failover_no_url"))
    }
}

/** 一次逻辑请求的候选地址序列。 */
internal class DuskFailoverPlan(val candidates: List<DuskFailoverCandidate>)

/** 单个候选地址及其是否为原始主地址。 */
internal class DuskFailoverCandidate(val request: Request, val isPrimary: Boolean)

/**
 * 熔断状态：记录主地址最近一次失败时间与最近一次探测时间。
 *
 * 所有读写都在同一把锁内完成，多个线程并发触发切换时不会互相覆盖冷却状态。
 */
internal class DuskFailoverState(
    private val policy: DuskFailoverPolicy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** 进入冷却期的时间，`null` 表示主地址可用。 */
    private var openedAt: Long? = null

    /** 最近一次主地址探测时间，用于节流半开探测。 */
    private var lastProbeAt: Long? = null

    /**
     * 根据当前熔断状态生成候选序列。
     *
     * 冷却期内跳过主地址；冷却结束后每 [DuskFailoverPolicy.probeIntervalMillis] 只放行一次主地址探测。
     */
    @Synchronized
    fun plan(original: Request): DuskFailoverPlan {
        val now = clock()
        val opened = openedAt
        val probePrimary = when {
            opened == null -> true
            now - opened < policy.cooldownMillis -> false
            else -> {
                val lastProbe = lastProbeAt
                if (lastProbe == null || now - lastProbe >= policy.probeIntervalMillis) {
                    lastProbeAt = now
                    true
                } else {
                    false
                }
            }
        }
        val backups = policy.backupBaseUrls.map { base -> DuskFailoverCandidate(backupRequest(original, base), isPrimary = false) }
        val candidates = if (probePrimary) {
            listOf(DuskFailoverCandidate(original, isPrimary = true)) + backups
        } else {
            backups
        }
        return DuskFailoverPlan(candidates.take(policy.maxAttempts))
    }

    /** 主地址返回任意 HTTP 响应即视为传输可用，关闭熔断。 */
    @Synchronized
    fun onResponse(candidate: DuskFailoverCandidate) {
        if (!candidate.isPrimary) return
        openedAt = null
        lastProbeAt = null
    }

    /** 主地址出现策略内的传输失败时进入或延续冷却期；备用地址失败不改变熔断状态。 */
    @Synchronized
    fun onFailure(candidate: DuskFailoverCandidate, error: IOException) {
        if (!candidate.isPrimary) return
        val failure = classifyFailoverFailure(error) ?: return
        if (failure !in policy.failureTypes) return
        val now = clock()
        openedAt = now
        lastProbeAt = now
    }
}

/** 判断失败后是否还能继续尝试下一个候选地址。 */
private fun DuskFailoverPlan.nextIndex(
    index: Int,
    candidate: DuskFailoverCandidate,
    error: IOException,
    policy: DuskFailoverPolicy,
): Int? {
    val failure = classifyFailoverFailure(error) ?: return null
    if (failure !in policy.failureTypes) return null
    if (!candidate.request.canReplayOnBackup(policy)) return null
    return (index + 1).takeIf { it < candidates.size }
}

/**
 * 非幂等请求默认不重放：请求可能已经被主地址处理，换域名重发会产生重复写入。
 *
 * 配置幂等键请求头后允许重放；一次性请求体（流式上传）仍拒绝重放，因为第二次发送无法读取同一份内容。
 */
private fun Request.canReplayOnBackup(policy: DuskFailoverPolicy): Boolean {
    if (method == "GET" || method == "HEAD") return true
    val header = policy.idempotencyHeader ?: return false
    if (header(header) == null) return false
    val requestBody: RequestBody = body ?: return true
    return !requestBody.isOneShot()
}

/** 把原始请求改写到备用地址，保留路径、查询参数与请求头，并禁用缓存。 */
/** 备用地址改写与调试覆盖共用同一实现，Host 由新地址重新生成。 */
private fun backupRequest(original: Request, backupBaseUrl: String): Request =
    rewriteRequestBaseUrl(original, backupBaseUrl)

/** 把多次尝试包装成一个标准 [Call]，同步与异步路径共用同一套熔断判定。 */
private class DuskFailoverCall(
    private val delegate: Call.Factory,
    private val policy: DuskFailoverPolicy,
    private val state: DuskFailoverState,
    private val original: Request,
) : Call {
    @Volatile
    private var canceled = false

    @Volatile
    private var executed = false

    /** 当前正在执行的底层调用，取消时只取消它。 */
    @Volatile
    private var active: Call? = null

    /** 包装层接收的调用级标签，底层 Request 不可变，只保存在本对象上。 */
    private val tags = ConcurrentHashMap<Class<*>, Any>()

    /** 包装层接收的事件监听器，每次尝试都要重新挂到新的底层调用上。 */
    private val listeners = CopyOnWriteArrayList<EventListener>()

    private val idleTimeout = Timeout()

    override fun request(): Request = original

    override fun execute(): Response {
        check(!executed) { DuskErrorText.resolveKey("dusk_error_request_already_executed") }
        executed = true
        val plan = state.plan(original)
        var lastError: IOException? = null
        for (index in plan.candidates.indices) {
            val candidate = plan.candidates[index]
            if (canceled) throw IOException(DuskErrorText.resolveKey("dusk_error_request_cancelled"))
            val call = delegate.newCall(candidate.request).applyListeners()
            active = call
            try {
                val response = call.execute()
                state.onResponse(candidate)
                return response
            } catch (error: IOException) {
                lastError = error
                state.onFailure(candidate, error)
                if (plan.nextIndex(index, candidate, error, policy) == null) throw error
                if (canceled) throw IOException(DuskErrorText.resolveKey("dusk_error_request_cancelled"))
                // 循环自然进入下一个候选地址。
            }
        }
        throw lastError ?: IOException(DuskErrorText.resolveKey("dusk_error_failover_no_url"))
    }

    override fun enqueue(responseCallback: Callback) {
        check(!executed) { DuskErrorText.resolveKey("dusk_error_request_already_executed") }
        executed = true
        val plan = state.plan(original)
        startAttempt(plan, 0, responseCallback)
    }

    private fun startAttempt(plan: DuskFailoverPlan, index: Int, responseCallback: Callback) {
        if (canceled) {
            responseCallback.onFailure(this, IOException(DuskErrorText.resolveKey("dusk_error_request_cancelled")))
            return
        }
        val candidate = plan.candidates[index]
        val call = delegate.newCall(candidate.request).applyListeners()
        active = call
        call.enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                state.onResponse(candidate)
                responseCallback.onResponse(this@DuskFailoverCall, response)
            }

            override fun onFailure(call: Call, e: IOException) {
                state.onFailure(candidate, e)
                val next = plan.nextIndex(index, candidate, e, policy)
                if (next != null) {
                    startAttempt(plan, next, responseCallback)
                } else {
                    responseCallback.onFailure(this@DuskFailoverCall, e)
                }
            }
        })
    }

    override fun cancel() {
        if (canceled) return
        canceled = true
        active?.cancel()
    }

    override fun isExecuted(): Boolean = executed

    override fun isCanceled(): Boolean = canceled

    override fun timeout(): Timeout = active?.timeout() ?: idleTimeout

    override fun addEventListener(eventListener: EventListener) {
        listeners += eventListener
        active?.addEventListener(eventListener)
    }

    override fun <T : Any> tag(type: KClass<T>): T? = original.tag(type)

    override fun <T> tag(type: Class<out T>): T? = original.tag(type)

    override fun <T : Any> tag(type: KClass<T>, computeIfAbsent: () -> T): T =
        tag(type.java, computeIfAbsent)

    override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T {
        val existing = tags[type] ?: original.tag(type)
        // Java 的 Class.cast 返回可空平台类型，非空入参必然有值，这里显式收窄为 T。
        if (existing != null) return type.cast(existing)!!
        val computed = computeIfAbsent()
        val previous = tags.putIfAbsent(type, computed as Any)
        @Suppress("UNCHECKED_CAST")
        return (previous ?: computed) as T
    }

    override fun clone(): Call = DuskFailoverCall(delegate, policy, state, original)

    /** 把包装层已注册的事件监听器补挂到新的底层调用。 */
    private fun Call.applyListeners(): Call = apply {
        listeners.forEach { listener -> addEventListener(listener) }
    }
}
