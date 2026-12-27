/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 14:00
 * @version 2.11.3
 * @description: 网络调用取消登记器契约测试
 */
package com.lzq.dusk.network

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DuskCallCancellationTest {
    @Test
    fun cancelIsIdempotentAndRunsEveryCallbackAfterFailure() {
        val cancellation = DuskCallCancellation()
        val calls = AtomicInteger()
        cancellation.register { throw IllegalStateException("清理失败") }
        cancellation.register { calls.incrementAndGet() }

        cancellation.cancel()
        cancellation.cancel()

        assertEquals(1, calls.get())
    }

    @Test
    fun registrationAfterCancellationRunsImmediately() {
        val cancellation = DuskCallCancellation()
        cancellation.cancel()
        val calls = AtomicInteger()

        val registration = cancellation.register { calls.incrementAndGet() }
        registration.detach()

        assertEquals(1, calls.get())
    }

    @Test
    fun repeatedDetachOnlyRemovesItsOwnCallback() {
        val cancellation = DuskCallCancellation()
        val first = AtomicInteger()
        val second = AtomicInteger()
        val detached = cancellation.register { first.incrementAndGet() }
        cancellation.register { second.incrementAndGet() }

        detached.detach()
        detached.detach()
        cancellation.cancel()

        assertEquals(0, first.get())
        assertEquals(1, second.get())
    }

    @Test
    fun concurrentRegistrationAndCancellationDoNotLoseCallbacks() {
        repeat(100) {
            val cancellation = DuskCallCancellation()
            val ready = CountDownLatch(2)
            val start = CountDownLatch(1)
            val calls = AtomicInteger()
            val failure = AtomicReference<Throwable?>()
            val registerThread = Thread {
                ready.countDown()
                start.await()
                try { cancellation.register { calls.incrementAndGet() } } catch (error: Throwable) { failure.set(error) }
            }
            val cancelThread = Thread {
                ready.countDown()
                start.await()
                try { cancellation.cancel() } catch (error: Throwable) { failure.set(error) }
            }
            registerThread.start()
            cancelThread.start()
            ready.await()
            start.countDown()
            registerThread.join()
            cancelThread.join()
            cancellation.cancel()

            assertNull(failure.get())
            assertEquals(1, calls.get())
        }
    }
}
