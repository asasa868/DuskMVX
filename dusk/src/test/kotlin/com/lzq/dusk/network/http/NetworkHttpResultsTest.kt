/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:45
 * @version 2.0.0
 * @description: 信封解析与请求结果分类测试
 *
 * 覆盖成功、业务失败、HTTP 失败、网络异常与序列化异常五条分支，
 * 全部通过真实 MockWebServer 或真实 JSON 文本验证，不使用恒真断言。
 */
package com.lzq.dusk.network.http

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

@Serializable
private data class Payload(val id: Int, val name: String)

class NetworkHttpResultsTest {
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
    fun successEnvelopeYieldsDecodedPayload() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"code":0,"message":"ok","data":{"id":7,"name":"暮光"}}""",
            dataSerializer = Payload.serializer(),
        )

        assertEquals(DuskHttpResult.Success(Payload(7, "暮光")), result)
    }

    @Test
    fun businessFailureKeepsCodeAndMessage() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"code":1001,"message":"余额不足","data":null}""",
            dataSerializer = Payload.serializer(),
        )

        val failure = result as DuskHttpResult.ApiFailure
        assertEquals(1001, failure.code)
        assertEquals("余额不足", failure.message)
        assertEquals(200, failure.statusCode)
    }

    @Test
    fun successCodeWithoutDataIsBusinessFailure() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"code":0,"data":null}""",
            dataSerializer = Payload.serializer(),
        )

        val failure = result as DuskHttpResult.ApiFailure
        assertEquals("dusk_error_http_missing_business_data", failure.message)
    }

    @Test
    fun malformedJsonYieldsSerializationFailureWithTruncatedBody() {
        val raw = "not-a-json".repeat(200)
        val result = DuskHttpResults.parseEnvelope(raw, Payload.serializer())

        val failure = result as DuskHttpResult.SerializationFailure
        assertEquals(DuskHttpResults.MAX_RAW_BODY_CHARS, failure.rawBody!!.length)
    }

    @Test
    fun executeClassifiesHttpFailureAndKeepsServerMessage() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"code":2001,"message":"服务维护中"}"""),
        )

        val result = DuskHttpResults.execute(
            callFactory = client,
            request = Request.Builder().url(server.url("/api")).build(),
            dataSerializer = Payload.serializer(),
            ioDispatcher = Dispatchers.IO,
        )

        val failure = result as DuskHttpResult.ApiFailure
        assertEquals(2001, failure.code)
        assertEquals(503, failure.statusCode)
        assertEquals("服务维护中", failure.message)
    }

    @Test
    fun executeReturnsSuccessFromRealResponse() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"code":0,"data":{"id":1,"name":"a"}}"""),
        )

        val result = DuskHttpResults.execute(
            callFactory = client,
            request = Request.Builder().url(server.url("/api")).build(),
            dataSerializer = Payload.serializer(),
            ioDispatcher = Dispatchers.IO,
        )

        assertEquals(DuskHttpResult.Success(Payload(1, "a")), result)
        assertEquals("/api", server.takeRequest().path)
    }

    @Test
    fun executeClassifiesDisconnectedTransportAsNetworkFailure() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        val result = DuskHttpResults.execute(
            callFactory = client,
            request = Request.Builder().url(server.url("/api")).build(),
            dataSerializer = Payload.serializer(),
            ioDispatcher = Dispatchers.IO,
        )

        assertTrue(result is DuskHttpResult.NetworkFailure)
    }

    @Test
    fun customEnvelopeFieldsDecodeSuccessFromForeignContract() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"errorCode":0,"errorMsg":"","data":{"id":9,"name":"暮光"}}""",
            dataSerializer = Payload.serializer(),
            fields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data"),
        )

        assertEquals(DuskHttpResult.Success(Payload(9, "暮光")), result)
    }

    @Test
    fun customEnvelopeFieldsKeepBusinessFailureVisible() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"errorCode":-1001,"errorMsg":"请先登录","data":null}""",
            dataSerializer = Payload.serializer(),
            successCodes = setOf(0),
            fields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg"),
        )

        val failure = result as DuskHttpResult.ApiFailure
        assertEquals(-1001, failure.code)
        assertEquals("请先登录", failure.message)
    }

    @Test
    fun missingBusinessCodeIsSerializationFailureInsteadOfSilentSuccess() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"data":{"id":1,"name":"a"}}""",
            dataSerializer = Payload.serializer(),
        )

        val failure = result as DuskHttpResult.SerializationFailure
        assertEquals("dusk_error_http_envelope_code_missing", failure.cause.message)
    }

    @Test
    fun networkBuilderCarriesEnvelopeFieldsIntoExecution() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"errorCode":0,"errorMsg":"","data":{"id":3,"name":"c"}}"""),
        )
        val network = DuskNetwork.builder()
            .baseUrl(server.url("/").toString())
            .envelopeFields(DuskEnvelopeFields(code = "errorCode", message = "errorMsg"))
            .successCodes(setOf(0))
            .build()

        val result = network.execute(
            request = Request.Builder().url(server.url("/api")).build(),
            dataSerializer = Payload.serializer(),
        )

        assertEquals(DuskHttpResult.Success(Payload(3, "c")), result)
    }

    @Test
    fun allowNullDataKeepsSuccessfulWriteWithoutBodyAsSuccess() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"errorCode":0,"errorMsg":"","data":null}""",
            dataSerializer = JsonElement.serializer().nullable,
            successCodes = setOf(0),
            fields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg"),
            allowNullData = true,
        )

        assertEquals(DuskHttpResult.Success(null), result)
    }

    @Test
    fun allowNullDataRejectsNullDataForNonNullableType() {
        val result = DuskHttpResults.parseEnvelope(
            body = """{"code":0}""",
            dataSerializer = Payload.serializer(),
            successCodes = setOf(0),
            allowNullData = true,
        )

        assertTrue("非空类型遇到空业务数据必须失败，实际：$result", result is DuskHttpResult.ApiFailure)
        assertEquals(
            "dusk_error_http_business_data_null_for_non_nullable",
            (result as DuskHttpResult.ApiFailure).message,
        )
    }
}
