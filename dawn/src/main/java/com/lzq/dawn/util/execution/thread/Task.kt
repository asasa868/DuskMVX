package com.lzq.dawn.util.execution.thread

import androidx.annotation.CallSuper
import java.util.Timer
import java.util.TimerTask
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * @Name :Task
 * @Time :2022/9/1 15:37
 * @Author :  Lzq
 * @Desc :
 */
abstract class Task<T>() : Runnable {
    /**
     * 当前线程状态
     */
    private val state = AtomicInteger(NEW)
    private val cleaned = AtomicBoolean()

    @Volatile
    private var isSchedule = false

    @Volatile
    private var runner: Thread? = null
    private var mTimer: Timer? = null
    private var mTimeoutMillis: Long = 0
    private var mTimeoutListener: OnTimeoutListener? = null
    private var deliver: Executor? = null

    /**
     * 在后台
     *
     * @return T
     * @throws Throwable Throwable
     */
    @Throws(Throwable::class)
    abstract fun doInBackground(): T

    /**
     * 执行成功
     *
     * @param result T
     */
    abstract fun onSuccess(result: T)

    /**
     * 执行取消
     */
    abstract fun onCancel()

    /**
     * 执行出错
     *
     * @param t Throwable
     */
    abstract fun onFail(t: Throwable)

    override fun run() {
        val scheduled = isSchedule
        val result = try {
            synchronized(state) {
                if (scheduled) {
                    if (state.get() == NEW) state.set(RUNNING)
                    // 同一周期任务的前次计算未结束时不重入。
                    if (state.get() != RUNNING || runner != null) return
                } else if (!state.compareAndSet(NEW, RUNNING)) {
                    return
                }
                runner = Thread.currentThread()
                if (!scheduled && mTimeoutListener != null) {
                    mTimer = Timer("DuskMVX-task-timeout", true)
                    mTimer!!.schedule(
                        object : TimerTask() {
                            override fun run() {
                                timeout()
                            }
                        },
                        mTimeoutMillis,
                    )
                }
            }
            doInBackground()
        } catch (error: Throwable) {
            try {
                if (state.compareAndSet(RUNNING, EXCEPTIONAL)) deliverCompletion { onFail(error) }
            } finally {
                synchronized(state) { runner = null }
            }
            return
        }
        try {
            if (scheduled) {
                if (state.get() == RUNNING) {
                    val started = AtomicBoolean()
                    try {
                        getDeliver().execute {
                            started.set(true)
                            if (state.get() == RUNNING) onSuccess(result)
                        }
                    } catch (error: RuntimeException) {
                        if (!started.get() && state.compareAndSet(RUNNING, EXCEPTIONAL)) onDone()
                        throw error
                    }
                }
            } else if (state.compareAndSet(RUNNING, COMPLETING)) {
                deliverCompletion { onSuccess(result) }
            }
        } finally {
            synchronized(state) { runner = null }
        }
    }

    @JvmOverloads
    fun cancel(mayInterruptIfRunning: Boolean = true) {
        synchronized(state) {
            val previous = state.get()
            if (previous > RUNNING || !state.compareAndSet(previous, CANCELLED)) return
            if (mayInterruptIfRunning) runner?.interrupt()
        }
        deliverCompletion { onCancel() }
    }

    val isCanceled: Boolean
        get() = state.get() >= CANCELLED
    val isDone: Boolean
        get() = state.get() > RUNNING

    fun setDeliver(deliver: Executor?): Task<T> {
        this.deliver = deliver
        return this
    }

    /**
     * Scheduled task doesn't support timeout.
     */
    fun setTimeout(
        timeoutMillis: Long,
        listener: OnTimeoutListener?,
    ): Task<T> {
        require(timeoutMillis >= 0 && timeoutMillis <= Long.MAX_VALUE - System.currentTimeMillis()) {
            "Timeout must be within the timer's representable range"
        }
        mTimeoutMillis = timeoutMillis
        mTimeoutListener = listener
        return this
    }

    fun setSchedule(isSchedule: Boolean) {
        this.isSchedule = isSchedule
    }

    private fun timeout() {
        val listener: OnTimeoutListener?
        synchronized(state) {
            if (!state.compareAndSet(RUNNING, TIMEOUT)) return
            listener = mTimeoutListener
            runner?.interrupt()
        }
        try {
            deliverCompletion { listener?.onTimeout() }
        } catch (error: RuntimeException) {
            android.util.Log.e("ThreadUtils", "Failed to deliver timeout callback", error)
        }
    }

    /** 投递被拒绝时也释放终态资源，不重复调用用户回调。 */
    private fun deliverCompletion(callback: () -> Unit) {
        val started = AtomicBoolean()
        try {
            getDeliver().execute {
                started.set(true)
                try { callback() } finally { onDone() }
            }
        } catch (error: RuntimeException) {
            if (!started.get()) onDone()
            throw error
        }
    }

    private fun getDeliver(): Executor {
        return deliver ?: ThreadUtils.globalDeliver
    }

    @CallSuper
    protected fun onDone() {
        if (!cleaned.compareAndSet(false, true)) return
        ThreadUtils.TASK_POOL_MAP.remove(this)
        synchronized(state) {
            mTimer?.cancel()
            mTimer = null
            mTimeoutListener = null
        }
    }

    interface OnTimeoutListener {
        fun onTimeout()
    }

    companion object {
        /**
         * 线程状态
         */
        private const val NEW = 0
        private const val RUNNING = 1
        private const val EXCEPTIONAL = 2
        private const val COMPLETING = 3
        private const val CANCELLED = 4
        private const val INTERRUPTED = 5
        private const val TIMEOUT = 6
    }
}
