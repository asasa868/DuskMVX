/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 19:10
 * @version 2.11.5
 * @description: 核心线程安全操作的有界多线程压力测试
 */
package com.lzq.dusk.concurrency

import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.di.find
import com.lzq.dusk.core.di.findOrNull
import com.lzq.dusk.core.system.DuskUriRouter
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.core.util.DuskSerialTaskQueue
import com.lzq.dusk.network.DuskCallCancellation
import com.lzq.dusk.support.runConcurrently
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskConcurrencyStressTest {
    @After
    fun tearDown() {
        DuskUriRouters.reset()
    }

    @Test
    fun duskDiSustainsThousandsOfMixedConcurrentOperations() {
        val di = DuskDI()
        val threads = 8
        val rounds = 400
        runConcurrently(threads, timeoutSeconds = 20) { thread ->
            repeat(rounds) { round ->
                val tag = "stress-$thread-$round"
                val sample = StressSample("$thread-$round")
                di.put(StressSample::class, sample, tag)
                assertEquals(sample, di.find<StressSample>(tag))
                assertTrue(di.remove(StressSample::class, tag))
            }
        }
        assertEquals(0, di.size())

        val validShared = ConcurrentHashMap.newKeySet<String>()
        runConcurrently(threads, timeoutSeconds = 20) { thread ->
            repeat(rounds) { round ->
                val name = "shared-$thread-$round"
                validShared += name
                di.put(StressSample::class, StressSample(name), "shared")
                val found = di.find<StressSample>("shared")
                assertTrue("同键竞争不得返回非法值", found.name in validShared)
            }
        }
        assertTrue(di.find<StressSample>("shared").name in validShared)
        assertTrue(di.remove(StressSample::class, "shared"))
        assertNull(di.findOrNull<StressSample>("shared"))
        di.clearAll()
        assertEquals(0, di.size())
    }

    @Test
    fun duskUriRoutersSustainConcurrentRegistrationAndRouting() {
        DuskUriRouters.register(DuskUriRouter { throw IllegalStateException("压力异常") })
        val threads = 8
        val rounds = 300
        runConcurrently(threads, timeoutSeconds = 20) { thread ->
            repeat(rounds) { round ->
                val uri = "dusk://stress/$thread/$round"
                val router = DuskUriRouter { candidate -> candidate == uri }
                DuskUriRouters.register(router)
                assertTrue(DuskUriRouters.route(uri))
                DuskUriRouters.unregister(router)
                assertFalse(DuskUriRouters.route(uri))
            }
        }
        DuskUriRouters.reset()
        assertFalse(DuskUriRouters.route("dusk://stress/after-reset"))
    }

    @Test
    fun duskSerialTaskQueueSustainsThousandsOfConcurrentTasks() {
        val threads = 8
        val rounds = 500
        val queue = DuskSerialTaskQueue(Dispatchers.Default, capacity = threads * rounds)
        val executed = AtomicInteger()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        try {
            runConcurrently(threads, timeoutSeconds = 20) { thread ->
                repeat(rounds) { round ->
                    assertTrue(
                        queue.tryEnqueue {
                            val now = active.incrementAndGet()
                            try {
                                maxActive.accumulateAndGet(now, ::maxOf)
                                executed.incrementAndGet()
                                if ((thread + round) % 10 == 0) throw IllegalStateException("预期压力异常")
                            } finally {
                                active.decrementAndGet()
                            }
                        },
                    )
                }
            }
            runBlocking { withTimeout(10_000) { queue.awaitIdle() } }
            assertEquals(threads * rounds, executed.get())
            assertEquals("串行队列不得并发执行任务", 1, maxActive.get())
            assertEquals(0, active.get())
            queue.close(drain = true)
            runBlocking { withTimeout(5_000) { queue.awaitClosed() } }
            assertFalse(queue.tryEnqueue { executed.incrementAndGet() })
            assertEquals(threads * rounds, executed.get())
        } finally {
            queue.close(drain = false)
        }
    }

    @Test
    fun duskCallCancellationSustainsThousandsOfRegistrationsAndLateCallbacks() {
        val threads = 8
        val rounds = 400
        val cancellation = DuskCallCancellation()
        val executed = AtomicInteger()
        runConcurrently(threads, timeoutSeconds = 20) { _ ->
            repeat(rounds) {
                cancellation.register { executed.incrementAndGet() }
            }
        }
        cancellation.cancel()
        cancellation.cancel()
        assertEquals(threads * rounds, executed.get())

        val late = AtomicInteger()
        runConcurrently(threads, timeoutSeconds = 20) { _ ->
            repeat(200) {
                cancellation.register { late.incrementAndGet() }
            }
        }
        assertEquals("取消后的迟登记必须立即执行", threads * 200, late.get())
    }

    private class StressSample(val name: String)
}
