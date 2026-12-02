package com.example.duskmvx.gradual

import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.error.DawnException
import com.lzq.dawn.network.error.IErrorHandler
import com.lzq.dawn.DawnConstants
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:40:00+08:00
 * @version 0.0.32
 * @description 使用受控 HTTP 服务验证公开响应适配器的真实结果。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ExistingApplication::class, sdk = [29])
class NetworkExampleTest {
    private lateinit var server: MockWebServer

    @Before
    fun startServer() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stopServer() {
        server.shutdown()
    }

    @Test
    fun businessEnvelopeReturnsTypedSuccess() {
        server.enqueue(MockResponse().setBody("""{"code":0,"message":"ok","data":{"id":7,"title":"示例"}}"""))

        val response = NetworkExampleService(server.url("/").toString()).getApiService().getItem().execute()

        val result = response.body()
        assertTrue(result is DawnHttpResult.Success)
        assertEquals(7, (result as DawnHttpResult.Success).data.id)
        assertEquals("GET", server.takeRequest().method)
    }

    @Test
    fun nestedEnvelopeReturnsTypedSuccess() {
        server.enqueue(MockResponse().setBody("""{"status":"ok","payload":{"id":8,"title":"嵌套"}}"""))

        val response = NetworkExampleService(server.url("/").toString(), useNestedEnvelope = true)
            .getApiService().getItem().execute()

        val result = response.body()
        assertTrue(result is DawnHttpResult.Success)
        assertEquals("嵌套", (result as DawnHttpResult.Success).data.title)
    }

    @Test
    fun businessFailureInvokesHandlerAndReturnsFailureResult() {
        val errors = mutableListOf<Int>()
        val handler = object : IErrorHandler {
            override fun handleError(dawnException: DawnException) {
                errors += dawnException.code
            }
        }
        server.enqueue(MockResponse().setBody("""{"code":401,"message":"拒绝","data":null}"""))

        val response = await(NetworkExampleService(server.url("/").toString(), handler)
            .getApiService().getItem())

        assertTrue(response.isSuccessful)
        assertTrue(response.body() is DawnHttpResult.Failure)
        assertEquals(listOf(401), errors)
    }

    @Test
    fun noContentResponseMapsToThePublishedEmptyBodyFailure() {
        server.enqueue(MockResponse().setResponseCode(204))

        val response = NetworkExampleService(server.url("/").toString())
            .getApiService().getItem().execute()
        val failure = response.body() as DawnHttpResult.Failure

        assertEquals(DawnConstants.NetWorkConstants.RESPONSE_BODY_NULL_CODE, failure.code)
        assertEquals("GET", server.takeRequest().method)
    }

    @Test
    fun emptyAndMalformedJsonMapToParsingFailureWithoutCallingBusinessHandler() {
        server.enqueue(MockResponse().setBody(""))
        server.enqueue(MockResponse().setBody("{"))
        val errors = mutableListOf<Int>()
        val handler = object : IErrorHandler {
            override fun handleError(dawnException: DawnException) {
                errors += dawnException.code
            }
        }
        val service = NetworkExampleService(server.url("/").toString(), handler).getApiService()

        repeat(2) {
            val response = await(service.getItem())
            val failure = response.body() as DawnHttpResult.Failure
            assertEquals(DawnConstants.NetWorkConstants.RESPONSE_EXCEPTION_NULL_CODE, failure.code)
        }
        assertTrue(errors.isEmpty())
    }

    @Test
    fun cancelingAnInFlightRequestReportsIoFailureWithoutBusinessHandling() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val errors = mutableListOf<Int>()
        val handler = object : IErrorHandler {
            override fun handleError(dawnException: DawnException) {
                errors += dawnException.code
            }
        }
        val call = NetworkExampleService(server.url("/").toString(), handler)
            .getApiService().getItem()
        val terminal = CountDownLatch(1)
        var callbackFailure: Throwable? = null
        var callbackResponse: Response<DawnHttpResult<NetworkExampleItem>>? = null
        call.enqueue(object : Callback<DawnHttpResult<NetworkExampleItem>> {
            override fun onResponse(
                call: Call<DawnHttpResult<NetworkExampleItem>>,
                response: Response<DawnHttpResult<NetworkExampleItem>>
            ) {
                callbackResponse = response
                terminal.countDown()
            }

            override fun onFailure(call: Call<DawnHttpResult<NetworkExampleItem>>, failure: Throwable) {
                callbackFailure = failure
                terminal.countDown()
            }
        })

        val request = server.takeRequest(5, TimeUnit.SECONDS)
        call.cancel()
        assertTrue("请求应到达受控服务", request != null)
        assertTrue("取消应终止当前请求", terminal.await(5, TimeUnit.SECONDS))
        assertTrue(callbackFailure is IOException)
        assertNull(callbackResponse)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun httpFailurePreservesRawHttpResponseForSynchronousCall() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("service unavailable"))

        val response = NetworkExampleService(server.url("/").toString()).getApiService().getItem().execute()

        assertFalse(response.isSuccessful)
        assertEquals(503, response.code())
        assertEquals("service unavailable", response.errorBody()?.string())
    }

    @Test
    fun invalidNestedEnvelopePropagatesParserFailure() {
        server.enqueue(MockResponse().setBody("""{"status":"ok"}"""))

        val failure = assertThrows(RuntimeException::class.java) {
            NetworkExampleService(server.url("/").toString(), useNestedEnvelope = true)
                .getApiService().getItem().execute()
        }

        assertTrue(failure.message?.contains("payload") == true)
    }

    @Test
    fun controlledReadTimeoutEndsTheCallWithoutInvokingBusinessErrorHandler() {
        val businessErrors = mutableListOf<Int>()
        val handler = object : IErrorHandler {
            override fun handleError(dawnException: DawnException) {
                businessErrors += dawnException.code
            }
        }
        val observed = java.util.concurrent.CopyOnWriteArrayList<String>()
        val eventListener = object : okhttp3.EventListener() {
            override fun responseHeadersStart(call: okhttp3.Call) { observed += "headersStart" }
            override fun responseBodyStart(call: okhttp3.Call) { observed += "bodyStart" }
            override fun callFailed(call: okhttp3.Call, ioe: IOException) {
                observed += "callFailed:" + ioe::class.java.simpleName
            }
        }
        // 正常响应头 + 有效业务 JSON 体，但体发送显式延迟 200ms（>readTimeout 100ms 且 <callTimeout 2s），真实触发响应体读取超时。
        server.enqueue(
            MockResponse()
                .setBody("""{"code":0,"message":"ok","data":{"id":7,"title":"示例"}}""")
                .setBodyDelay(200, TimeUnit.MILLISECONDS)
        )
        val service = NetworkExampleService(server.url("/").toString(), handler) { builder ->
            builder.readTimeout(100, TimeUnit.MILLISECONDS).callTimeout(2, TimeUnit.SECONDS)
                .eventListener(eventListener)
        }
        val call = service.getApiService().getItem()

        val diagnosticStartNanos = System.nanoTime()
        val failure = assertThrows(IOException::class.java) { call.execute() }
        val diagnosticElapsedMs = (System.nanoTime() - diagnosticStartNanos) / 1_000_000
        // 事项27 诊断：记录真实 IOException 类型/消息/原因链与单调时钟耗时；仅定位用途，原断言逐字保留。
        val diagnosticCauses = generateSequence<Throwable>(failure) { it.cause }
            .joinToString(" <- ") { it::class.java.name + ": " + it.message }
        println(
            "DIAG_READ_TIMEOUT class=" + failure::class.java.name +
                " message=" + failure.message +
                " elapsedMs=" + diagnosticElapsedMs +
                " causes=" + diagnosticCauses +
                " observed=" + observed
        )

        // JDK 对读超时可能给出 "timeout" 或 "Read timed out" 两类标准消息，均为真实读超时分支。
        assertTrue(failure.message?.matches(Regex("(?i).*time(d)?\\s*out.*")) == true)
        assertTrue(call.isExecuted)
        assertTrue(businessErrors.isEmpty())

        // 独立观察：真实经响应头接收与响应体读取阶段，排除连接失败/响应头等待/调用超时误充读超时。
        // responseBodyStart 在当前 OkHttp/MockWebServer（5.5.1）于读超时前并不可靠触发（实测未发出），故不伪造该观察；
        // 以可靠证据排除连接失败/调用超时：响应头已开始 + 真实异常为 SocketTimeoutException（非 InterruptedIOException）+ 耗时远小于 callTimeout。
        assertTrue(observed.contains("headersStart"))
        assertTrue(failure is java.net.SocketTimeoutException)
        assertTrue(diagnosticElapsedMs < 2_000)
        assertTrue(observed.none { it.startsWith("callFailed:") && it != "callFailed:SocketTimeoutException" })
    }

    private fun await(
        call: Call<DawnHttpResult<NetworkExampleItem>>
    ): Response<DawnHttpResult<NetworkExampleItem>> {
        val terminal = CountDownLatch(1)
        var response: Response<DawnHttpResult<NetworkExampleItem>>? = null
        var failure: Throwable? = null
        call.enqueue(object : Callback<DawnHttpResult<NetworkExampleItem>> {
            override fun onResponse(
                call: Call<DawnHttpResult<NetworkExampleItem>>,
                result: Response<DawnHttpResult<NetworkExampleItem>>
            ) {
                response = result
                terminal.countDown()
            }

            override fun onFailure(call: Call<DawnHttpResult<NetworkExampleItem>>, cause: Throwable) {
                failure = cause
                terminal.countDown()
            }
        })
        val completed = terminal.await(5, TimeUnit.SECONDS)
        if (!completed) call.cancel()
        assertTrue("受控请求应在截止时间内完成", completed)
        failure?.let { throw AssertionError("受控请求失败", it) }
        return checkNotNull(response)
    }
}
