/**
 * @projectName com.lzq.dusk.support
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:10
 * @version 2.11.5
 * @description: 并发测试公用的线程启动、超时等待与线程工厂辅助
 */
package com.lzq.dusk.support

import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 创建带前缀的守护线程，避免失败测试遗留非守护线程阻塞进程退出。 */
internal fun daemonThreadFactory(prefix: String): ThreadFactory {
    val sequence = AtomicInteger()
    return ThreadFactory { runnable ->
        Thread(runnable, "$prefix-${sequence.incrementAndGet()}").apply { isDaemon = true }
    }
}

/** 让指定数量的线程在栅栏处同时开始，并在统一超时内收集全部结果。 */
internal fun <T> runConcurrently(
    threadCount: Int,
    timeoutSeconds: Long = 10L,
    task: (threadIndex: Int) -> T,
): List<T> {
    require(threadCount > 0) { "并发线程数必须大于零" }
    val executor = Executors.newFixedThreadPool(threadCount, daemonThreadFactory("dusk-concurrency-test"))
    val barrier = CyclicBarrier(threadCount)
    try {
        val futures = (0 until threadCount).map { index ->
            executor.submit(Callable<T> {
                barrier.await(timeoutSeconds, TimeUnit.SECONDS)
                task(index)
            })
        }
        return futures.map { it.get(timeoutSeconds, TimeUnit.SECONDS) }
    } finally {
        executor.shutdownNow()
        executor.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)
    }
}

/** 轮询等待异步状态满足条件，失败时抛出带上下文的超时错误。 */
internal fun awaitUntil(
    message: String,
    timeoutMillis: Long = 5_000L,
    condition: () -> Boolean,
) {
    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
    while (!condition()) {
        if (System.nanoTime() >= deadline) error(message)
        Thread.sleep(5L)
    }
}
