/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 16:10
 * @version 2.12.0
 * @description: 有界单写者任务队列
 *
 * 为日志和遥测回调提供按入队顺序执行的后台通道；队列满时丢弃新任务，
 * 关闭时可按调用方策略排空或立即取消，避免调用线程被慢出口阻塞。
 */
package com.lzq.dusk.core.util

import androidx.annotation.AnyThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

@AnyThread
internal class DuskSerialTaskQueue(
    dispatcher: CoroutineDispatcher,
    capacity: Int,
) {
    private val lock = Any()
    private val tasks = Channel<() -> Unit>(capacity)
    private val idleWaiters = mutableSetOf<CompletableDeferred<Unit>>()
    private var workerStarted = false
    private var closed = false

    private val worker: Job = CoroutineScope(dispatcher).launch(start = CoroutineStart.LAZY) {
        for (task in tasks) {
            val _ = runCatching(task)
        }
    }

    /**
     * 非阻塞加入一个任务。
     *
     * @return 队列已关闭或已满时返回 `false`，调用方按丢弃新任务处理。
     */
    fun tryEnqueue(task: () -> Unit): Boolean = synchronized(lock) {
        if (closed) return false
        val accepted = tasks.trySend(task).isSuccess
        if (accepted && !workerStarted) {
            workerStarted = true
            worker.start()
        }
        accepted
    }

    /** 丢弃尚未开始的任务；正在执行的回调不会被强制中断。 */
    fun discardPending() {
        while (tasks.tryReceive().isSuccess) {
            // 故意忽略被丢弃的闭包，撤销与重置只保留正在执行的回调。
        }
    }

    /**
     * 关闭队列。
     *
     * @param drain 为 `true` 时接受任务继续按序执行直到排空；为 `false` 时丢弃队列并取消等待中的工作。
     */
    fun close(drain: Boolean) {
        val waiters = synchronized(lock) {
            if (closed) return
            closed = true
            if (drain) {
                tasks.close()
                emptyList()
            } else {
                tasks.cancel(CancellationException("串行任务队列已取消"))
                if (workerStarted) worker.cancel()
                idleWaiters.toList().also { idleWaiters.clear() }
            }
        }
        waiters.forEach { it.complete(Unit) }
    }

    /** 等待当前已经入队的任务全部完成，供内部验证与关闭后的确定性收尾使用。 */
    suspend fun awaitIdle() {
        while (true) {
            val barrier = CompletableDeferred<Unit>()
            var closedNow = false
            val accepted = synchronized(lock) {
                if (closed) {
                    closedNow = true
                    false
                } else {
                    val sent = tasks.trySend { barrier.complete(Unit) }.isSuccess
                    if (sent) {
                        idleWaiters += barrier
                        if (!workerStarted) {
                            workerStarted = true
                            worker.start()
                        }
                    }
                    sent
                }
            }
            if (accepted) {
                try {
                    barrier.await()
                } finally {
                    synchronized(lock) { idleWaiters -= barrier }
                }
                return
            }
            if (closedNow) {
                awaitClosed()
                return
            }
            kotlinx.coroutines.yield()
        }
    }

    /** 等待工作协程结束；从未启动工作协程时立即返回。 */
    suspend fun awaitClosed() {
        val started = synchronized(lock) { workerStarted }
        if (started) worker.join()
    }
}
