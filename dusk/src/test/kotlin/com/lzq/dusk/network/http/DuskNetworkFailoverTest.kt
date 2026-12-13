/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 网络构建器与信封/Retrofit 两条调用链的容灾接入测试
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.network.failover.DuskFailoverPolicy
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import retrofit2.http.GET

class DuskNetworkFailoverTest {
    private lateinit var backup: MockWebServer

    @Before
    fun setUp() {
        backup = MockWebServer().apply { start() }
        backup.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.path) {
                    "/v1/items" -> """{"id":8,"name":"retrofit"}"""
                    "/envelope" -> """{"code":0,"message":"","data":{"id":7,"name":"backup"}}"""
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody(body)
            }
        }
    }

    @After
    fun tearDown() {
        backup.shutdown()
    }

    @Test
    fun envelopeExecutionUsesBackupWhenPrimaryIsDown() = runBlocking {
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .failover(DuskFailoverPolicy(listOf(backup.url("/").toString())))
            .build()

        val result = network.execute(
            request = Request.Builder().url(primary + "envelope").build(),
            dataSerializer = FailoverPayload.serializer(),
        )

        assertEquals(DuskHttpResult.Success(FailoverPayload(7, "backup")), result)
        assertEquals("/envelope", backup.takeRequest().path)
    }

    @Test
    fun retrofitSuspendCallUsesBackupWhenPrimaryIsDown() = runBlocking {
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .failover(DuskFailoverPolicy(listOf(backup.url("/").toString())))
            .build()

        val service = network.create(FailoverService::class.java)

        assertEquals(FailoverPayload(8, "retrofit"), service.items())
        assertEquals("/v1/items", backup.takeRequest().path)
    }

    @Test
    fun hostClientStillGetsFailoverWhenWrapped() = runBlocking {
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .withClient(okhttp3.OkHttpClient())
            .failover(DuskFailoverPolicy(listOf(backup.url("/").toString())))
            .build()

        val result = network.execute(
            request = Request.Builder().url(primary + "envelope").build(),
            dataSerializer = FailoverPayload.serializer(),
        )

        assertEquals(DuskHttpResult.Success(FailoverPayload(7, "backup")), result)
        assertEquals("/envelope", backup.takeRequest().path)
    }

    @Test
    fun builderExposesFailoverInConfigurationAndDerivedBuilders() {
        val policy = DuskFailoverPolicy(listOf("https://backup.example.com"))

        val network = DuskNetwork.builder()
            .baseUrl("https://primary.example.com/")
            .failover(policy)
            .build()

        assertSame(policy, network.configuration.failover)
        assertSame("newBuilder 必须继承容灾策略", policy, network.newBuilder().build().configuration.failover)
        assertNull(DuskNetwork.builder().build().configuration.failover)
    }

    @Test
    fun pluginSnapshotCarriesFailover() {
        val policy = DuskFailoverPolicy(listOf("https://backup.example.com"))
        val config = NetworkPlugin.createConfig().apply { failover = policy }

        assertSame(policy, config.snapshot().failover)
        assertNull(NetworkPlugin.createConfig().snapshot().failover)
    }

    private fun closedBaseUrl(): String = "http://127.0.0.1:${ServerSocket(0).use { it.localPort }}/"

    @Serializable
    data class FailoverPayload(val id: Int, val name: String)

    interface FailoverService {
        @GET("v1/items")
        suspend fun items(): FailoverPayload
    }
}
