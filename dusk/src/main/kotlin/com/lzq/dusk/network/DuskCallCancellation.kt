/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 14:00
 * @version 2.11.3
 * @description: 线程安全的网络调用取消登记器
 */
package com.lzq.dusk.network

import androidx.annotation.AnyThread
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import okhttp3.Call

/** 管理可并发登记、解除和触发的取消回调。 */
@AnyThread
internal class DuskCallCancellation {
    private val cancelled = AtomicBoolean(false)
    private val lock = Any()
    private val callbacks = LinkedHashMap<Long, () -> Unit>()
    private var nextId = 0L

    /** 登记取消回调；已取消时立即执行，句柄可独立解除本次登记。 */
    fun register(callback: () -> Unit): Registration {
        val id: Long
        synchronized(lock) {
            if (cancelled.get()) {
                id = -1L
            } else {
                id = nextId++
                callbacks[id] = callback
            }
        }
        if (id == -1L) invokeSafely(callback)
        return Registration { if (id >= 0L) synchronized(lock) { callbacks.remove(id) } }
    }

    /** 将当前协程取消连接到 Call，并返回可解除的登记凭据。 */
    suspend fun register(call: Call): Registration {
        val watch = Job(currentCoroutineContext().job)
        val registration = register { call.cancel() }
        watch.invokeOnCompletion { cancel() }
        return Registration {
            registration.detach()
            watch.cancel()
        }
    }

    /** 取消所有当前登记；并发调用及后续登记均保持幂等。 */
    fun cancel() {
        val pending = synchronized(lock) {
            if (!cancelled.compareAndSet(false, true)) return
            callbacks.values.toList().also { callbacks.clear() }
        }
        pending.forEach(::invokeSafely)
    }

    private fun invokeSafely(callback: () -> Unit) {
        try {
            callback()
        } catch (_: Throwable) {
            // 单个资源的清理失败不能阻止其他资源收到取消。
        }
    }

    /** 一次登记的独立释放句柄。 */
    internal class Registration(private val detachAction: () -> Unit) {
        private val detached = AtomicBoolean(false)

        /** 幂等地解除本次登记。 */
        fun detach() {
            if (detached.compareAndSet(false, true)) detachAction()
        }
    }
}
