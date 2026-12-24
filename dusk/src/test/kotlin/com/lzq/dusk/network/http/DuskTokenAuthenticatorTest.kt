/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:55
 * @version 2.0.0
 * @description: 并发单飞令牌刷新行为测试
 *
 * 覆盖八并发只刷新一次、刷新失败仅通知一次会话过期、防循环阈值，
 * 以及刷新请求走独立无认证通道的端到端路径。
 */
package com.lzq.dusk.network.http

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DuskTokenAuthenticatorTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun eightConcurrentUnauthorizedRequestsRefreshExactlyOnce() = runBlocking {
        val refreshCount = AtomicInteger()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                delay(100)
                refreshCount.incrementAndGet()
                "T1"
            },
            initialToken = "T0",
        )
        val gate = CountDownLatch(1)

        val results = (1..8).map {
            async(Dispatchers.IO) {
                gate.await()
                authenticator.execute(
                    block = { token -> if (token == "T1") "ok" else "401" },
                    isUnauthorized = { it == "401" },
                )
            }
        }
        gate.countDown()

        assertEquals(List(8) { "ok" }, results.awaitAll())
        assertEquals(1, refreshCount.get())
        assertEquals("T1", authenticator.currentToken)
    }

    @Test
    fun refreshFailureNotifiesSessionExpiredOnlyOnce() = runBlocking {
        val expired = AtomicInteger()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = { null },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )

        assertEquals("401", authenticator.execute({ "401" }, { it == "401" }))
        assertEquals("401", authenticator.execute({ "401" }, { it == "401" }))
        assertEquals(1, expired.get())
    }

    @Test
    fun throwingRefreshIsConvertedToSingleSessionExpiry() = runBlocking {
        val expired = AtomicInteger()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = { throw IllegalStateException("刷新网络失败") },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )

        assertEquals("401", authenticator.execute({ "401" }, { it == "401" }))
        assertEquals(1, expired.get())
    }

    @Test
    fun refreshAttemptsStopAtThreshold() = runBlocking {
        val refreshCount = AtomicInteger()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                refreshCount.incrementAndGet()
                "T${refreshCount.get()}"
            },
            initialToken = "T0",
            maxRefreshAttempts = 2,
        )

        val result = authenticator.execute({ "401" }, { it == "401" })

        assertEquals("401", result)
        assertEquals(2, refreshCount.get())
    }

    @Test
    fun refreshUsesIndependentChannelWithoutAuthorizationHeader() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("T1"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                val refreshRequest = Request.Builder()
                    .url(server.url("/refresh"))
                    .post(ByteArray(0).toRequestBody())
                    .build()
                client.newCall(refreshRequest).execute().use { response ->
                    if (response.isSuccessful) response.body.string() else null
                }
            },
            initialToken = "T0",
        )

        val result = authenticator.execute(
            block = { token ->
                val request = Request.Builder()
                    .url(server.url("/data"))
                    .header("Authorization", "Bearer $token")
                    .build()
                client.newCall(request).execute().use { it.code }
            },
            isUnauthorized = { it == 401 },
        )

        assertEquals(200, result)
        val firstCall = server.takeRequest()
        assertEquals("/data", firstCall.path)
        assertEquals("Bearer T0", firstCall.getHeader("Authorization"))
        val refreshCall = server.takeRequest()
        assertEquals("/refresh", refreshCall.path)
        assertNull(refreshCall.getHeader("Authorization"))
        val retriedCall = server.takeRequest()
        assertEquals("/data", retriedCall.path)
        assertEquals("Bearer T1", retriedCall.getHeader("Authorization"))
    }

    @Test
    fun concurrentRefreshFailureCallsRefreshTokenOnce() = runBlocking {
        val refreshCount = AtomicInteger()
        val expired = AtomicInteger()
        val barrier = CyclicBarrier(8)
        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                refreshCount.incrementAndGet()
                null
            },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )

        val results = (1..8).map {
            async(Dispatchers.IO) {
                authenticator.execute(
                    block = {
                        barrier.await(5, TimeUnit.SECONDS)
                        "401"
                    },
                    isUnauthorized = { it == "401" },
                )
            }
        }

        assertEquals(List(8) { "401" }, results.awaitAll())
        assertEquals("同代并发 401 刷新失败必须只调用一次 refreshToken", 1, refreshCount.get())
        assertEquals(1, expired.get())

        assertEquals("401", authenticator.execute(block = { "401" }, isUnauthorized = { it == "401" }))
        assertEquals("失败后发起的新请求仍允许重试刷新", 2, refreshCount.get())
    }

    @Test
    fun cancelledRefreshDoesNotBlockWaitersOrCountAsFailure() = runBlocking {
        val refreshCount = AtomicInteger()
        val expired = AtomicInteger()
        val firstStarted = CompletableDeferred<Unit>()
        val firstGate = CompletableDeferred<String?>()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = {
                if (refreshCount.incrementAndGet() == 1) {
                    firstStarted.complete(Unit)
                    firstGate.await()
                } else {
                    "T1"
                }
            },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )
        val first = launch(Dispatchers.IO) {
            // launch 期望返回 Unit，显式声明结果类型避免泛型被推断成 Unit。
            authenticator.execute<String>(block = { "401" }, isUnauthorized = { it == "401" })
        }
        firstStarted.await()

        val second = async(Dispatchers.IO) {
            authenticator.execute(
                block = { token -> if (token == "T1") "ok" else "401" },
                isUnauthorized = { it == "401" },
            )
        }
        // 给第二个请求时间进入刷新锁等待；即使稍后才进入，取消不记录失败也会让它自行刷新。
        delay(50)
        first.cancelAndJoin()

        assertEquals("取消首轮刷新后等待者必须自行重试拿到新令牌", "ok", second.await())
        assertEquals(2, refreshCount.get())
        assertEquals("取消不是刷新失败，不得通知会话过期", 0, expired.get())
        assertEquals("T1", authenticator.currentToken)
    }

    @Test
    fun successfulRefreshReArmsSessionExpiryNotification() = runBlocking {
        var shouldFail = true
        val expired = AtomicInteger()
        val authenticator = DuskTokenAuthenticator(
            refreshToken = { if (shouldFail) null else "T1" },
            initialToken = "T0",
            onSessionExpired = { expired.incrementAndGet() },
        )

        authenticator.execute({ "401" }, { it == "401" })
        assertEquals(1, expired.get())

        shouldFail = false
        assertEquals("ok", authenticator.execute(
            block = { token -> if (token == "T1") "ok" else "401" },
            isUnauthorized = { it == "401" },
        ))

        shouldFail = true
        authenticator.updateToken("T2")
        authenticator.execute({ "401" }, { it == "401" })
        assertEquals(2, expired.get())
        assertTrue(authenticator.currentToken == "T2")
    }
}
