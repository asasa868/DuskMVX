/**
 * @projectName com.lzq.dusk.core.util
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:50
 * @version 2.11.5
 * @description: 有界串行任务队列的并发入队、异常隔离、排空与关闭测试
 */
package com.lzq.dusk.core.util

import com.lzq.dusk.support.runConcurrently
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskSerialTaskQueueConcurrencyTest {
    @Test
    fun concurrentEnqueueExecutesEveryTaskOnceAndSerially() {
        val threads = 8
        val perThread = 200
        val queue = DuskSerialTaskQueue(Dispatchers.Default, capacity = threads * perThread)
        val executed = AtomicInteger()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val received = Array(threads) { Collections.synchronizedList(mutableListOf<Int>()) }

        try {
            runConcurrently(threads, timeoutSeconds = 15) { thread ->
                repeat(perThread) { index ->
                    assertTrue(
                        "充足容量下不得丢弃任务",
                        queue.tryEnqueue {
                            val now = active.incrementAndGet()
                            try {
                                maxActive.accumulateAndGet(now, ::maxOf)
                                Thread.yield()
                                received[thread].add(index)
                                executed.incrementAndGet()
                            } finally {
                                active.decrementAndGet()
                            }
                        },
                    )
                }
            }
            runBlocking { withTimeout(10_000) { queue.awaitIdle() } }

            assertEquals(threads * perThread, executed.get())
            assertEquals("队列出口不得被并发调用", 1, maxActive.get())
            received.forEachIndexed { thread, values ->
                assertEquals((0 until perThread).toList(), values.toList())
            }

            queue.close(drain = true)
            runBlocking { withTimeout(5_000) { queue.awaitClosed() } }
            assertFalse(queue.tryEnqueue { executed.incrementAndGet() })
            assertEquals(threads * perThread, executed.get())
        } finally {
            queue.close(drain = false)
        }
    }

    @Test
    fun concurrentExceptionIsolationDoesNotBreakLaterTasks() {
        val queue = DuskSerialTaskQueue(Dispatchers.Default, capacity = 128)
        val attempted = AtomicInteger()
        val succeeded = AtomicInteger()
        try {
            repeat(60) { index ->
                assertTrue(
                    queue.tryEnqueue {
                        attempted.incrementAndGet()
                        if (index % 5 == 0) throw IllegalStateException("预期异常 $index")
                        succeeded.incrementAndGet()
                    },
                )
            }
            runBlocking { withTimeout(5_000) { queue.awaitIdle() } }
            assertEquals(60, attempted.get())
            assertEquals(48, succeeded.get())

            assertTrue(queue.tryEnqueue { succeeded.incrementAndGet() })
            runBlocking { withTimeout(5_000) { queue.awaitIdle() } }
            assertEquals(49, succeeded.get())
        } finally {
            queue.close(drain = false)
        }
    }

    @Test
    fun fullQueueDropsNewestAndDiscardPendingKeepsInFlightTask() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executed = CopyOnWriteArrayList<String>()
        val queue = DuskSerialTaskQueue(Dispatchers.Default, capacity = 1)
        try {
            assertTrue(
                queue.tryEnqueue {
                    executed += "running"
                    entered.countDown()
                    assertTrue(release.await(5, TimeUnit.SECONDS))
                },
            )
            assertTrue("执行线程应进入首任务", entered.await(5, TimeUnit.SECONDS))
            assertTrue(queue.tryEnqueue { executed += "queued" })
            assertFalse("队列满时必须丢弃新任务", queue.tryEnqueue { executed += "dropped" })

            queue.discardPending()
            release.countDown()
            runBlocking { withTimeout(5_000) { queue.awaitIdle() } }

            assertEquals(listOf("running"), executed.toList())
        } finally {
            release.countDown()
            queue.close(drain = false)
        }

        val closeEntered = CountDownLatch(1)
        val closeRelease = CountDownLatch(1)
        val afterClose = CopyOnWriteArrayList<String>()
        val closing = DuskSerialTaskQueue(Dispatchers.Default, capacity = 4)
        try {
            assertTrue(
                closing.tryEnqueue {
                    afterClose += "running"
                    closeEntered.countDown()
                    assertTrue(closeRelease.await(5, TimeUnit.SECONDS))
                },
            )
            assertTrue(closeEntered.await(5, TimeUnit.SECONDS))
            assertTrue(closing.tryEnqueue { afterClose += "pending" })
            closing.close(drain = false)
            assertFalse(closing.tryEnqueue { afterClose += "late" })
            closeRelease.countDown()
            runBlocking { withTimeout(5_000) { closing.awaitClosed() } }

            assertEquals("正在执行的回调可收尾，已排队任务必须丢弃", listOf("running"), afterClose.toList())
        } finally {
            closeRelease.countDown()
            closing.close(drain = false)
        }
    }
}
