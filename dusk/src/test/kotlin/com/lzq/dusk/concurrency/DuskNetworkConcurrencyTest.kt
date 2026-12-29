/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:30
 * @version 2.11.5
 * @description: 401 令牌刷新单飞协调器的并发与取消释放测试
 */
package com.lzq.dusk.concurrency

import com.lzq.dusk.network.http.DuskTokenAuthenticator
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class DuskNetworkConcurrencyTest {
    @Test
    fun concurrentUnauthorizedRequestsRefreshOncePerRound() = runBlocking {
        repeat(10) { round ->
            val refreshCount = AtomicInteger()
            val expired = AtomicInteger()
            val barrier = CyclicBarrier(8)
            val newToken = "T-$round"
            val authenticator = DuskTokenAuthenticator(
                refreshToken = {
                    refreshCount.incrementAndGet()
                    delay(5)
                    newToken
                },
                initialToken = "T0",
                onSessionExpired = { expired.incrementAndGet() },
            )

            val results = withTimeout(15_000) {
                (1..8).map {
                    async(Dispatchers.IO) {
                        authenticator.execute(
                            block = { credential ->
                                barrier.await(5, TimeUnit.SECONDS)
                                if (credential == newToken) "ok" else "401"
                            },
                            isUnauthorized = { it == "401" },
                        )
                    }
                }.awaitAll()
            }

            assertEquals(List(8) { "ok" }, results)
            assertEquals("第 $round 轮并发 401 只能刷新一次", 1, refreshCount.get())
            assertEquals(0, expired.get())
            assertEquals(newToken, authenticator.currentToken)
        }
    }

    @Test
    fun refreshFailureReleasesSingleFlightAndNextGenerationRetries() = runBlocking {
        val refreshCount = AtomicInteger()
        val expired = AtomicInteger()
        val barrier = CyclicBarrier(8)
        var fail = true
        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                refreshCount.incrementAndGet()
                if (fail) null else "T1"
            },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )

        val firstWave = withTimeout(15_000) {
            (1..8).map {
                async(Dispatchers.IO) {
                    authenticator.execute(
                        block = { credential ->
                            barrier.await(5, TimeUnit.SECONDS)
                            if (credential == "T1") "ok" else "401"
                        },
                        isUnauthorized = { it == "401" },
                    )
                }
            }.awaitAll()
        }

        assertEquals(List(8) { "401" }, firstWave)
        assertEquals("同代并发失败只调用一次刷新", 1, refreshCount.get())
        assertEquals(1, expired.get())

        fail = false
        val retried = authenticator.execute(
            block = { credential -> if (credential == "T1") "ok" else "401" },
            isUnauthorized = { it == "401" },
        )
        assertEquals("失败后新请求必须可以重新刷新", "ok", retried)
        assertEquals(2, refreshCount.get())
        assertEquals(1, expired.get())
    }

    @Test
    fun cancelledRefreshReleasesWaitingRequests() = runBlocking {
        repeat(5) { round ->
            val refreshCount = AtomicInteger()
            val expired = AtomicInteger()
            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<String?>()
            val newToken = "T1-$round"
            val authenticator = DuskTokenAuthenticator(
                refreshToken = {
                    if (refreshCount.incrementAndGet() == 1) {
                        firstStarted.complete(Unit)
                        releaseFirst.await()
                    } else {
                        newToken
                    }
                },
                initialToken = "T0",
                onSessionExpired = { expired.incrementAndGet() },
            )

            val first = launch(Dispatchers.Default) {
                authenticator.execute<String>(block = { "401" }, isUnauthorized = { it == "401" })
            }
            withTimeout(5_000) { firstStarted.await() }
            val waiter = async(Dispatchers.Default) {
                authenticator.execute(
                    block = { credential -> if (credential == newToken) "ok" else "401" },
                    isUnauthorized = { it == "401" },
                )
            }
            delay(10)
            withTimeout(5_000) { first.cancelAndJoin() }

            assertEquals("取消首轮刷新后等待者必须自行刷新成功", "ok", withTimeout(5_000) { waiter.await() })
            assertEquals(2, refreshCount.get())
            assertEquals("取消不得触发会话过期通知", 0, expired.get())
            assertEquals(newToken, authenticator.currentToken)
        }
    }
}
