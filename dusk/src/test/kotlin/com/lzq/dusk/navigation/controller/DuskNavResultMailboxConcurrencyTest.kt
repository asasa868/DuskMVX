/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:00
 * @version 2.11.5
 * @description: 导航结果邮箱并发投递、等待与关闭测试
 */
package com.lzq.dusk.navigation.controller

import com.lzq.dusk.navigation.route.DuskRouteResult
import com.lzq.dusk.support.runConcurrently
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskNavResultMailboxConcurrencyTest {
    @Test
    fun concurrentPublishAndAwaitDeliverEveryResultExactlyOnce() = runBlocking {
        val mailbox = DuskNavResultMailbox()
        val producerCount = 8
        val perProducer = 100
        val total = producerCount * perProducer
        val consumed = Collections.synchronizedList(mutableListOf<DuskRouteResult>())
        val start = CompletableDeferred<Unit>()

        val consumers = (0 until 4).map {
            async(Dispatchers.Default) {
                while (true) {
                    val result = mailbox.await() ?: break
                    consumed += result
                }
            }
        }
        val producers = (0 until producerCount).map { producer ->
            async(Dispatchers.Default) {
                start.await()
                repeat(perProducer) { index ->
                    assertTrue(mailbox.publish(DuskRouteResult("p$producer", "$producer-$index")))
                }
            }
        }

        start.complete(Unit)
        withTimeout(10_000) { producers.awaitAll() }
        withTimeout(10_000) {
            while (consumed.size < total) delay(1)
        }
        mailbox.close()
        withTimeout(5_000) { consumers.awaitAll() }

        assertEquals(total, consumed.size)
        assertEquals(total, consumed.map { it.payload }.toSet().size)
        assertFalse(mailbox.publish(DuskRouteResult("late")))
        assertNull(mailbox.await())
    }

    @Test
    fun closeWakesSuspendedWaiters() = runBlocking {
        val mailbox = DuskNavResultMailbox()
        val waiters = (0 until 8).map {
            async(Dispatchers.Default) { mailbox.await() }
        }
        repeat(10) { yield() }
        mailbox.close()

        val results = withTimeout(5_000) { waiters.awaitAll() }
        assertTrue("关闭必须唤醒全部等待者", results.all { it == null })
        assertNull(mailbox.await())
        assertFalse(mailbox.publish(DuskRouteResult("after-close")))
    }

    @Test
    fun closeClearsPendingResults() = runBlocking {
        val mailbox = DuskNavResultMailbox()
        repeat(5) { index ->
            assertTrue(mailbox.publish(DuskRouteResult("queued", "$index")))
        }
        mailbox.close()

        repeat(6) { assertNull(mailbox.await()) }
    }

    @Test
    fun concurrentPublishAndCloseNeverThrowsOrCorruptsAccounting() {
        repeat(20) {
            val mailbox = DuskNavResultMailbox()
            val accepted = AtomicInteger()
            val rejected = AtomicInteger()
            val producers = 7
            val perProducer = 100

            runConcurrently(8) { thread ->
                if (thread == 7) {
                    mailbox.close()
                } else {
                    repeat(perProducer) { index ->
                        if (mailbox.publish(DuskRouteResult("p$thread", "$index"))) {
                            accepted.incrementAndGet()
                        } else {
                            rejected.incrementAndGet()
                        }
                    }
                }
            }

            assertEquals(producers * perProducer, accepted.get() + rejected.get())
            assertFalse(mailbox.publish(DuskRouteResult("post-close")))
            assertNull(runBlocking { withTimeout(5_000) { mailbox.await() } })
        }
    }

    @Test
    fun repeatedPublishAndAwaitNeverLosesWakeupOrDuplicates() = runBlocking {
        repeat(200) { round ->
            val mailbox = DuskNavResultMailbox()
            val value = DuskRouteResult("k", "v-$round")
            val waiter = async(Dispatchers.Default) { mailbox.await() }
            assertTrue(mailbox.publish(value))
            assertEquals(value, withTimeout(5_000) { waiter.await() })
            mailbox.close()
        }
    }
}
