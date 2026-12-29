/**
 * @projectName com.lzq.dusk.network.http
 * @author Lzq
 * @date : Created by Lzq on 2026/12/25
 * @version 2.11.2
 * @description: 声明式强类型信封请求回归
 *
 * 通过本地服务核对泛型与空值、分类、取消和共享客户端行为。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.network.failover.DuskFailoverPolicy
import java.net.ConnectException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query

/** 验证默认服务工厂的公开调用行为。 */
class DuskResultCallAdapterTest {
    /** 业务数据含必填编号。 */
    @Serializable data class Item(val id: Int)

    /** 业务分页保留内部泛型。 */
    @Serializable data class Page<T>(val rows: List<T>)

    /** 缺少序列化器的类型。 */
    class Unsupported

    /** 同一服务混用普通方法、挂起方法与强类型信封。 */
    interface Service {
        @GET("item") suspend fun item(): DuskHttpResult<Item>
        @GET("items") suspend fun items(): DuskHttpResult<List<Item>>
        @GET("page") suspend fun page(): DuskHttpResult<Page<Item?>>
        @GET("optional") suspend fun optional(): DuskHttpResult<Item?>
        @GET("optional") suspend fun optional(@Query("id") id: Int): DuskHttpResult<Item>
        @GET("nested") fun nested(): Call<DuskHttpResult<List<Item?>?>>
        @GET("dynamic") suspend fun dynamic(): DuskHttpResult<JsonElement>
        @GET("call") fun call(): Call<DuskHttpResult<Item>>
        @GET("plain") fun plain(): Call<Item>
        @GET("direct") suspend fun direct(): Item
        @GET("invalid") fun invalid(): Call<DuskHttpResult<Unsupported>>
    }

    private val server = MockWebServer().apply { start() }
    private val builder = DuskNetwork.builder().baseUrl(server.url("/").toString())
    private val reports = CopyOnWriteArrayList<DuskHttpResult<*>>()

    @After fun close() {
        DuskNetworkRuntime.reset()
        server.shutdown()
    }

    private fun respond(body: String, status: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(status).setBody(body))
    }

    @Test fun genericAndRawServiceMethodsCoexist() = runBlocking {
        val api = builder.build().create(Service::class.java)
        respond("""{"code":0,"data":{"id":3,"unknown":true}}""")
        assertEquals(DuskHttpResult.Success(Item(3)), api.item())
        respond("""{"code":200,"data":[{"id":4}]}""")
        assertEquals(DuskHttpResult.Success(listOf(Item(4))), api.items())
        respond("""{"code":0,"data":{"rows":[null,{"id":5}]}}""")
        assertEquals(DuskHttpResult.Success(Page(listOf(null, Item(5)))), api.page())
        respond("""{"code":0,"data":5}""")
        assertEquals(DuskHttpResult.Success(JsonPrimitive(5)), api.dynamic())
        respond("""{"id":6}""")
        assertEquals(Item(6), api.plain().execute().body())
        respond("""{"id":7}""")
        assertEquals(Item(7), api.direct())
    }

    @Test fun customContractAndNullableTypeAreBothRequired() = runBlocking {
        builder.envelopeFields(DuskEnvelopeFields("rc", "msg", "payload")).successCodes(setOf(42))
        respond("""{"rc":42,"payload":null}""")
        assertTrue(builder.build().create(Service::class).optional() is DuskHttpResult.ApiFailure)
        val api = builder.allowNullData(true).build().create(Service::class)
        respond("""{"rc":42,"payload":null}""")
        assertEquals(DuskHttpResult.Success(null), api.optional())
        respond("""{"rc":42,"payload":null}""")
        assertTrue(api.item() is DuskHttpResult.ApiFailure)
        respond("""{"rc":42,"payload":{"id":1}}""")
        assertEquals(DuskHttpResult.Success(Item(1)), api.item())
        respond("""{"rc":0,"msg":"拒绝","payload":false}""")
        assertEquals(DuskHttpResult.ApiFailure(0, "拒绝", 200), api.item())
        respond("""{"rc":9,"msg":"过期"}""", 401)
        assertEquals(DuskHttpResult.ApiFailure(9, "过期", 401), api.item())
    }

    @Test fun overloadsAndNestedNullabilityUseExactJvmSignatures() = runBlocking {
        val api = builder.allowNullData(true).build().create(Service::class)
        repeat(3) { respond("""{"code":0,"data":null}""") }
        assertEquals(DuskHttpResult.Success(null), api.optional())
        assertTrue(api.optional(1) is DuskHttpResult.ApiFailure)
        assertEquals(DuskHttpResult.Success(null), api.nested().execute().body())
        respond("""{"code":0,"data":[null,{"id":2}]}""")
        assertEquals(DuskHttpResult.Success(listOf(null, Item(2))), api.nested().execute().body())
        respond("""{"code":0,"data":[null]}""")
        assertTrue(api.items() is DuskHttpResult.SerializationFailure)
    }

    @Test fun typedAndManualCallsShareEnvelopeAndStatusRules() = runBlocking {
        val network = builder.allowNullData(true).build()
        val api = network.create(Service::class)
        val request = Request.Builder().url(server.url("/manual")).build()
        for ((status, body) in listOf(
            401 to """{"code":8,"message":"过期","data":false}""",
            503 to """{"code":null,"message":null}""",
            500 to "损坏",
            200 to """{"code":0}""",
            200 to """{"code":0,"data":null}""",
            200 to """{"code":7,"data":null}""",
        )) {
            repeat(2) { respond(body, status) }
            assertEquals(network.execute(request, Item.serializer().nullable), api.optional())
        }
        for (body in listOf("{}", """{"code":0,"data":{}}""")) {
            repeat(2) { respond(body) }
            assertTrue(network.execute(request, Item.serializer()) is DuskHttpResult.SerializationFailure)
            assertTrue(api.item() is DuskHttpResult.SerializationFailure)
        }
        val damaged = """{"code":7,"data":false}"""
        repeat(2) { respond(damaged) }
        assertTrue(DuskHttpResults.parseEnvelope(damaged, Item.serializer()) is DuskHttpResult.SerializationFailure)
        assertTrue(network.execute(request, Item.serializer()) is DuskHttpResult.SerializationFailure)
        assertEquals(DuskHttpResult.ApiFailure(7, null, 200), api.item())
    }

    @Test fun callSupportsCloneAndReportsEachFailureOnce() {
        DuskNetworkRuntime.install(builder.build().configuration) { reports += it }
        val call = DuskNetworkRuntime.network().create(Service::class).call()
        respond("维护中", 503)
        val result = call.execute().body()
        assertEquals(DuskHttpResult.ApiFailure(503, "dusk_error_http_result_http_status_code", 503), result)
        assertTrue(call.isExecuted)
        assertEquals("/call", call.request().url.encodedPath)
        respond("""{"code":0,"data":{"id":8}}""")
        assertEquals(DuskHttpResult.Success(Item(8)), call.clone().execute().body())
        assertSame(result, reports.single())
    }

    @Test fun damagedEnvelopesAndPayloadsKeepOnlyBoundedDiagnostics() = runBlocking {
        val api = builder.build().create(Service::class)
        for (body in listOf("x".repeat(1024), "{}", """{"code":"x"}""", """{"code":0,"data":{}}""", """{"code":0,"data":[]}""")) {
            respond(body)
            val failure = api.item() as DuskHttpResult.SerializationFailure
            assertEquals(body.take(DuskHttpResults.MAX_RAW_BODY_CHARS), failure.rawBody)
        }
        respond("", 204)
        assertTrue(api.item() is DuskHttpResult.SerializationFailure)
    }

    @Test fun missingSerializerFailsBeforeSending() {
        val error = runCatching { builder.build().create(Service::class).invalid() }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("dusk_error_network_business_type_unresolved", error?.message)
        assertTrue(error?.cause?.message.orEmpty().contains("Unsupported"))
        assertEquals(0, server.requestCount)
    }

    @Test fun disconnectedCallReportsNetworkFailure() = runBlocking {
        DuskNetworkRuntime.install(builder.build().configuration) { reports += it }
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val result = DuskNetworkRuntime.network().create(Service::class).item()
        assertTrue(result is DuskHttpResult.NetworkFailure)
        assertSame(result, reports.single())
    }

    @Test fun cancellationInterruptsTransportWithoutReportingFailure() = runBlocking {
        val idle = CountDownLatch(1)
        val client = OkHttpClient()
        client.dispatcher.idleCallback = Runnable { idle.countDown() }
        DuskNetworkRuntime.install(builder.withClient(client).build().configuration) { reports += it }
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val api = DuskNetworkRuntime.network().create(Service::class)
        val pending = async(start = CoroutineStart.UNDISPATCHED) { api.item() }
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        pending.cancel()
        assertTrue(runCatching { pending.await() }.exceptionOrNull() is CancellationException)
        assertTrue(idle.await(5, TimeUnit.SECONDS))
        assertTrue(reports.isEmpty())
    }

    @Test fun typedCallSharesFailoverStateAndDebugOverrideWithExecute() = runBlocking {
        MockWebServer().use { override ->
            val events = CopyOnWriteArrayList<DuskNetworkDebugEvent>()
            DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
            val attempts = AtomicInteger()
            val primary = "https://primary.example.com/"
            val network = builder.baseUrl(primary)
                .failover(DuskFailoverPolicy(listOf(server.url("/").toString())))
                .addInterceptor { chain ->
                    if (chain.request().url.host == "primary.example.com") {
                        attempts.incrementAndGet()
                        throw ConnectException("主站不可用")
                    }
                    chain.proceed(chain.request().newBuilder().header("X-Test", "yes").build())
                }.build()
            val api = network.create(Service::class)
            respond("""{"code":0,"data":{"id":1}}""")
            assertEquals(DuskHttpResult.Success(Item(1)), api.item())
            assertEquals("yes", server.takeRequest().getHeader("X-Test"))
            respond("""{"code":0,"data":{"id":2}}""")
            val request = Request.Builder().url(primary + "item").build()
            assertEquals(DuskHttpResult.Success(Item(2)), network.execute(request, Item.serializer()))
            assertEquals(1, attempts.get())
            DuskNetworkDebugHooks.baseUrlOverride = override.url("/").toString()
            override.enqueue(MockResponse().setBody("""{"code":0,"data":{"id":3}}"""))
            assertEquals(DuskHttpResult.Success(Item(3)), api.item())
            assertEquals(2, server.requestCount)
            assertEquals("/item", override.takeRequest().path)
            assertEquals(DuskNetworkDebugPhase.FINISHED, events.last().phase)
            assertEquals(200, events.last().statusCode)
        }
    }
}
