package com.example.duskmvx.catalog.contracts

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.MalformedJsonException
import com.lzq.dawn.DawnConstants
import com.lzq.dawn.network.DawnNetWork
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.core.DawnCallAdapterFactory
import com.lzq.dawn.network.core.DawnConverterFactory
import com.lzq.dawn.network.core.DawnRequestBodyConverter
import com.lzq.dawn.network.core.DawnResponseBodyConverter
import com.lzq.dawn.network.core.IResponseCode
import com.lzq.dawn.network.core.IResponseEnvelopeParser
import com.lzq.dawn.network.error.DawnErrorHandler
import com.lzq.dawn.network.error.DawnException
import com.lzq.dawn.network.error.IErrorHandler
import com.lzq.dawn.network.interceptor.DawnRequestInterceptor
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Timeout
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.CallAdapter
import retrofit2.Callback
import retrofit2.Converter
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET

/**
 * @projectName DuskMVX
 * @author DuskMVX 消费者测试
 * @date 2026-12-01T00:00:00+08:00
 * @version 公开依赖一点零零点零
 * @description 独立消费者测试：以公开工厂、转换器和调用适配器验证自定义响应信封、成功与错误解析以及结果结构，不发起外网请求。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class NetworkResponseContractRemainingTest {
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
    fun dawnNetWorkExposesTheOpenDefaultsAndTheConfiguredPolicy() {
        val defaultProbe = DefaultProbe()

        assertNull(defaultProbe.defaultInterceptors())
        assertNull(defaultProbe.defaultResponseCode())
        assertNull(defaultProbe.defaultEnvelopeParser())
        val firstHandler = defaultProbe.defaultErrorHandler()
        val secondHandler = defaultProbe.defaultErrorHandler()
        assertTrue(firstHandler is DawnErrorHandler)
        assertTrue(secondHandler is DawnErrorHandler)
        assertNotSame(firstHandler, secondHandler)
        assertEquals("https://probe.example.test/", defaultProbe.baseUrlValue())
        assertFalse(defaultProbe.debugValue())
        val builder = Request.Builder().url("https://probe.example.test/header")
        assertSame(builder, defaultProbe.header(builder))

        val owned = Interceptor { chain -> chain.proceed(chain.request()) }
        val configured = ConfiguredProbe(owned, RecordingHandler())
        assertEquals("https://probe.example.test/configured/", configured.baseUrlValue())
        assertTrue(configured.debugValue())
        assertSame(configured.contract, configured.configuredResponseCode())
        assertSame(configured.parser, configured.configuredEnvelopeParser())
        assertSame(owned, configured.configuredInterceptors()?.single())
    }

    @Test
    fun dawnNetWorkClientUsesThePublishedTimeoutUnitsAndInterceptors() {
        val defaultProbe = DefaultProbe()
        val defaultClient = defaultProbe.defaultClient()
        try {
            assertEquals(60000000, defaultClient.connectTimeoutMillis)
            assertEquals(60000000, defaultClient.readTimeoutMillis)
            assertEquals(60000000, defaultClient.writeTimeoutMillis)
            assertEquals(1800000000, defaultClient.callTimeoutMillis)
            assertEquals(2, defaultClient.interceptors.size)
            assertTrue(defaultClient.interceptors[1] is DawnRequestInterceptor)
        } finally {
            defaultClient.connectionPool.evictAll()
            defaultClient.dispatcher.executorService.shutdownNow()
        }

        val owned = Interceptor { chain -> chain.proceed(chain.request()) }
        val configuredClient = ConfiguredProbe(owned, RecordingHandler()).defaultClient()
        try {
            assertEquals(4, configuredClient.interceptors.size)
            assertTrue(configuredClient.interceptors[0] is HttpLoggingInterceptor)
            assertSame(owned, configuredClient.interceptors[1])
            assertTrue(configuredClient.interceptors[3] is DawnRequestInterceptor)
        } finally {
            configuredClient.connectionPool.evictAll()
            configuredClient.dispatcher.executorService.shutdownNow()
        }
    }

    @Test
    fun converterFactoryCompanionCreateOverloadsParseTheLegacyEnvelope() {
        val handler = RecordingHandler()
        val viaTwoArgument = DawnConverterFactory.create(contract(), handler)
        val viaThreeArgument = DawnConverterFactory.create(Gson(), contract(), handler)
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()

        assertEquals(
            ContractPayload(3, "two"),
            parseLegacy(viaTwoArgument, retrofit, """{"code":0,"msg":"ok","data":{"id":3,"label":"two"}}""", handler)
        )
        assertEquals(
            ContractPayload(4, "three"),
            parseLegacy(viaThreeArgument, retrofit, """{"code":0,"msg":"ok","data":{"id":4,"label":"three"}}""", handler)
        )
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun converterFactoryEnvelopeOverloadsUnwrapTheResultTypeToThePayload() {
        val parser = IResponseEnvelopeParser { it.asJsonObject.get("payload") }
        val handler = RecordingHandler()
        val nestedType = object : TypeToken<DawnHttpResult<ContractPayload>>() {}.type
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()

        val viaTwoArgument = DawnConverterFactory.createWithEnvelopeParser(parser, handler)
        val viaThreeArgument = DawnConverterFactory.createWithEnvelopeParser(Gson(), parser, handler)

        assertEquals(
            ContractPayload(8, "unwrapped-two"),
            parseEnvelopeForResultType(viaTwoArgument, nestedType, retrofit, """{"status":"ok","payload":{"id":8,"label":"unwrapped-two"}}""")
        )
        assertEquals(
            ContractPayload(9, "unwrapped-three"),
            parseEnvelopeForResultType(viaThreeArgument, nestedType, retrofit, """{"status":"ok","payload":{"id":9,"label":"unwrapped-three"}}""")
        )
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun converterFactoryPublicConstructorsExposeLegacyAndEnvelopeParsers() {
        val handler = RecordingHandler()
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()
        val legacyFactory = DawnConverterFactory(Gson(), contract(), handler)
        val envelopeFactory = DawnConverterFactory(Gson(), contract(), handler,
            IResponseEnvelopeParser { it.asJsonObject.get("payload") })

        assertEquals(
            ContractPayload(10, "legacy-ctor"),
            parseLegacy(legacyFactory, retrofit, """{"code":0,"msg":"ok","data":{"id":10,"label":"legacy-ctor"}}""", handler)
        )

        val requestConverter = requestConverterOf(legacyFactory, retrofit)
        val body = checkNotNull(requestConverter.convert(ContractPayload(11, "request")))
        val bytes = Buffer().also { body.writeTo(it) }.readByteArray()
        assertEquals("""{"id":11,"label":"request"}""", bytes.toString(Charsets.UTF_8))
        assertEquals("application/json; charset=UTF-8", body.contentType().toString())

        @Suppress("UNCHECKED_CAST")
        val envelopeConverter = envelopeFactory.responseBodyConverter(
            ContractPayload::class.java, emptyArray(), retrofit
        ) as Converter<ResponseBody, ContractPayload>
        val envelopeBody = ClosingBody("""{"status":"ok","payload":{"id":12,"label":"envelope-ctor"}}""")
        assertEquals(ContractPayload(12, "envelope-ctor"), envelopeConverter.convert(envelopeBody))
        assertEquals(1, envelopeBody.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun requestBodyConverterWritesExactJsonThroughThePublicConstructor() {
        val converter = DawnRequestBodyConverter(Gson(), Gson().getAdapter(ContractPayload::class.java))
        val body = converter.convert(ContractPayload(13, "direct"))
        val bytes = Buffer().also { body.writeTo(it) }.readByteArray()

        assertEquals("""{"id":13,"label":"direct"}""", bytes.toString(Charsets.UTF_8))
        assertEquals("application/json; charset=UTF-8", body.contentType().toString())
    }

    @Test
    fun converterFactoryRejectsNullGsonWithThePublishedCode() {
        val createFailure = assertThrows(DawnException::class.java) {
            DawnConverterFactory.create(null, contract(), RecordingHandler())
        }
        val envelopeFailure = assertThrows(DawnException::class.java) {
            DawnConverterFactory.createWithEnvelopeParser(
                null, IResponseEnvelopeParser { it }, RecordingHandler()
            )
        }

        assertEquals(DawnConstants.NetWorkConstants.GSON_NULL_CODE, createFailure.code)
        assertEquals("Gson is null", createFailure.message)
        assertEquals(DawnConstants.NetWorkConstants.GSON_NULL_CODE, envelopeFailure.code)
        assertEquals("Gson is null", envelopeFailure.message)
    }

    @Test
    fun responseBodyConverterWithoutContractReadsWholeDocumentAndRejectsTrailingNodes() {
        val handler = RecordingHandler()
        val strictConverter = DawnResponseBodyConverter(
            Gson(), Gson().getAdapter(ContractPayload::class.java), null, handler
        )

        val validBody = ClosingBody("""{"id":4,"label":"whole"}""")
        assertEquals(ContractPayload(4, "whole"), strictConverter.convert(validBody))
        assertEquals(1, validBody.closeCount)

        // 默认 Gson 为严格模式：尾随文档在转换器的 JSON_IO_CODE 分支之前由 peek 抛 MalformedJsonException 拒绝。
        val strictTrailingBody = ClosingBody("""{"id":4,"label":"whole"}{"id":5,"label":"extra"}""")
        assertThrows(MalformedJsonException::class.java) { strictConverter.convert(strictTrailingBody) }
        assertEquals(1, strictTrailingBody.closeCount)
        assertTrue(handler.errors.isEmpty())

        // 显式放宽 Gson 后，才能到达转换器“文档未完全消费”的既定分支。
        val lenientGson = GsonBuilder().setLenient().create()
        val lenientConverter = DawnResponseBodyConverter(
            lenientGson, lenientGson.getAdapter(ContractPayload::class.java), null, handler
        )
        val trailingBody = ClosingBody("""{"id":4,"label":"whole"}{"id":5,"label":"extra"}""")
        val failure = assertThrows(DawnException::class.java) { lenientConverter.convert(trailingBody) }

        assertEquals(DawnConstants.NetWorkConstants.JSON_IO_CODE, failure.code)
        assertEquals("JSON document was not fully consumed.", failure.message)
        assertEquals(1, trailingBody.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun responseBodyConverterEnvelopeRejectsTrailingDocument() {
        val parser = IResponseEnvelopeParser { it.asJsonObject.get("payload") }

        // 默认严格 Gson：第二段文档由 peek 抛 MalformedJsonException 拒绝。
        val strictHandler = RecordingHandler()
        val strictConverter = DawnResponseBodyConverter(
            Gson(), Gson().getAdapter(ContractPayload::class.java), null, strictHandler, parser
        )
        val strictBody = ClosingBody("""{"status":"ok","payload":{"id":6,"label":"a"}}{"status":"ok"}""")
        assertThrows(MalformedJsonException::class.java) { strictConverter.convert(strictBody) }
        assertEquals(1, strictBody.closeCount)
        assertTrue(strictHandler.errors.isEmpty())

        // 显式放宽 Gson 后，才能到达转换器“响应体包含多余的响应节点”的既定分支。
        val handler = RecordingHandler()
        val lenientGson = GsonBuilder().setLenient().create()
        val converter = DawnResponseBodyConverter(
            lenientGson, lenientGson.getAdapter(ContractPayload::class.java), null, handler, parser
        )
        val body = ClosingBody("""{"status":"ok","payload":{"id":6,"label":"a"}}{"status":"ok"}""")
        val failure = assertThrows(JsonParseException::class.java) { converter.convert(body) }

        // 公开 0.0.32 保留中文消息，候选 1.0.0 已统一为英文。
        val expectedMessage = if (System.getProperty("candidateMode") == "true") {
            "Response body contains unexpected extra response nodes"
        } else {
            "响应体包含多余的响应节点"
        }
        assertEquals(expectedMessage, failure.message)
        assertEquals(1, body.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun responseBodyConverterEnvelopeBusinessFailureIsHandledExactlyOnce() {
        val handler = RecordingHandler()
        val parser = IResponseEnvelopeParser { throw DawnException(7, "envelope-denied") }
        val converter = DawnResponseBodyConverter(
            Gson(), Gson().getAdapter(ContractPayload::class.java), null, handler, parser
        )

        val body = ClosingBody("""{"status":"ok","payload":{"id":6,"label":"a"}}""")
        val failure = assertThrows(DawnException::class.java) { converter.convert(body) }

        assertEquals(7, failure.code)
        assertEquals("envelope-denied", failure.message)
        assertEquals(listOf(failure), handler.errors)
        assertEquals(1, body.closeCount)
    }

    @Test
    fun responseBodyConverterEnvelopeEmptyDataFollowsTheEmptyResponseSemantics() {
        val handler = RecordingHandler()
        val parser = IResponseEnvelopeParser { null }
        val converter = DawnResponseBodyConverter(
            Gson(), Gson().getAdapter(ContractPayload::class.java), null, handler, parser
        )

        val body = ClosingBody("""{"status":"ok","payload":{"id":6,"label":"a"}}""")

        assertNull(converter.convert(body))
        assertEquals(1, body.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun callAdapterFactorySelectsOnlyParameterizedResultCalls() {
        val handler = RecordingHandler()
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()
        val resultType = object : TypeToken<Call<DawnHttpResult<ContractPayload>>>() {}.type
        val responseType = object : TypeToken<DawnHttpResult<ContractPayload>>() {}.type
        val zeroArgument = DawnCallAdapterFactory()
        val withHandler = DawnCallAdapterFactory(handler)
        val companion = DawnCallAdapterFactory.create(handler)

        assertEquals(responseType, withHandler.get(resultType, emptyArray(), retrofit)!!.responseType())
        assertEquals(responseType, companion.get(resultType, emptyArray(), retrofit)!!.responseType())
        assertNull(zeroArgument.get(object : TypeToken<Call<String>>() {}.type, emptyArray(), retrofit))
        assertNull(zeroArgument.get(String::class.java, emptyArray(), retrofit))

        val rawCallFailure = assertThrows(IllegalStateException::class.java) {
            zeroArgument.get(Call::class.java, emptyArray(), retrofit)
        }
        assertEquals(
            "return type must be parameterized as Call<DawnHttpResult<<Foo>> or Call<DawnHttpResult<out Foo>>",
            rawCallFailure.message
        )

        val rawResultType = TypeToken.getParameterized(Call::class.java, DawnHttpResult::class.java).type
        val rawResultFailure = assertThrows(IllegalStateException::class.java) {
            zeroArgument.get(rawResultType, emptyArray(), retrofit)
        }
        assertEquals(
            "Response must be parameterized as DawnHttpResult<Foo> or DawnResponseCall<out Foo>",
            rawResultFailure.message
        )
    }

    @Test
    fun callAdapterAdaptWrapsTheDelegateCallInTheResultType() {
        val factory = DawnCallAdapterFactory(RecordingHandler())
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()
        val resultType = object : TypeToken<Call<DawnHttpResult<ContractPayload>>>() {}.type
        @Suppress("UNCHECKED_CAST")
        val adapter = factory.get(resultType, emptyArray(), retrofit) as CallAdapter<Any, Call<*>>
        val request = Request.Builder().url("https://example.test/item").build()
        val timeout = Timeout()
        val delegate = RecordingCall<Any>(request, timeout)

        val adapted = adapter.adapt(delegate)

        assertEquals(request, adapted.request())
        assertFalse(adapted.isExecuted)
        assertFalse(adapted.isCanceled)
        assertSame(timeout, adapted.timeout())
        val cloned = adapted.clone()
        assertNotSame(adapted, cloned)
        assertEquals(request, cloned.request())
        adapted.cancel()
        assertTrue(delegate.canceled)
    }

    @Test
    fun apiServiceReturnsTheTypedSuccessResultAndKeepsTheRawHttpResponse() {
        server.enqueue(MockResponse().setBody("""{"status":"ok","payload":{"id":21,"label":"nested"}}"""))
        val handler = RecordingHandler()
        val service = ItemService(
            server.url("/").toString(),
            null,
            IResponseEnvelopeParser { it.asJsonObject.get("payload") },
            handler
        )

        val response = service.getApiService().item().execute()
        val result = response.body()

        assertEquals(200, response.code())
        assertTrue(result is DawnHttpResult.Success)
        val success = result as DawnHttpResult.Success
        assertEquals(ContractPayload(21, "nested"), success.data)
        assertEquals(200, success.httpResponse?.code())
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun apiServicePropagatesTheBusinessFailureAndNotifiesTheHandlerOnce() {
        server.enqueue(MockResponse().setBody("""{"code":500,"msg":"boom","data":null}"""))
        val handler = RecordingHandler()
        val service = ItemService(server.url("/").toString(), contract(), null, handler)

        val failure = assertThrows(DawnException::class.java) {
            service.getApiService().item().execute()
        }

        assertEquals(500, failure.code)
        assertEquals("boom", failure.message)
        assertEquals(listOf(failure), handler.errors)
    }

    @Suppress("UNCHECKED_CAST")
    private fun requestConverterOf(
        factory: DawnConverterFactory,
        retrofit: Retrofit
    ): Converter<ContractPayload, RequestBody> =
        factory.requestBodyConverter(ContractPayload::class.java, emptyArray(), emptyArray(), retrofit)
            as Converter<ContractPayload, RequestBody>

    @Suppress("UNCHECKED_CAST")
    private fun parseLegacy(
        factory: DawnConverterFactory,
        retrofit: Retrofit,
        json: String,
        handler: RecordingHandler
    ): ContractPayload {
        val converter = factory.responseBodyConverter(
            ContractPayload::class.java, emptyArray(), retrofit
        ) as Converter<ResponseBody, ContractPayload>
        val body = ClosingBody(json)
        val result = checkNotNull(converter.convert(body))
        assertEquals(1, body.closeCount)
        assertTrue(handler.errors.isEmpty())
        return result
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseEnvelopeForResultType(
        factory: DawnConverterFactory,
        resultType: java.lang.reflect.Type,
        retrofit: Retrofit,
        json: String
    ): ContractPayload {
        val converter = factory.responseBodyConverter(
            resultType, emptyArray(), retrofit
        ) as Converter<ResponseBody, ContractPayload>
        val body = ClosingBody(json)
        val result = checkNotNull(converter.convert(body))
        assertEquals(1, body.closeCount)
        return result
    }

    private fun contract(): IResponseCode = object : IResponseCode {
        override fun getCodeName() = "code"
        override fun getMessageName() = "msg"
        override fun getDataName() = "data"
        override fun isSuccessCode() = 0
    }

    data class ContractPayload(val id: Int, val label: String)

    private class RecordingHandler : IErrorHandler {
        val errors = mutableListOf<DawnException>()
        override fun handleError(dawnException: DawnException) {
            errors += dawnException
        }
    }

    interface ProbeApi

    private abstract class ProbeWork : DawnNetWork<ProbeApi>(ProbeApi::class.java) {
        fun defaultInterceptors(): MutableList<Interceptor>? = addInterceptor()
        fun defaultClient(): OkHttpClient = createOkhttpClient()
        fun defaultResponseCode(): IResponseCode? = getHttpResponseCode()
        fun defaultEnvelopeParser(): IResponseEnvelopeParser? = getResponseEnvelopeParser()
        fun defaultErrorHandler(): IErrorHandler = getErrorExceptionHandler()
        fun baseUrlValue(): String = getBaseUrl()
        fun debugValue(): Boolean = isDebug()
        fun header(builder: Request.Builder): Request.Builder? = createRequestHeader(builder)
    }

    private class DefaultProbe : ProbeWork() {
        override fun isDebug() = false
        override fun getBaseUrl() = "https://probe.example.test/"
        override fun createRequestHeader(builder: Request.Builder) = builder
    }

    private class ConfiguredProbe(
        private val owned: Interceptor,
        private val handler: IErrorHandler
    ) : ProbeWork() {
        val contract: IResponseCode = object : IResponseCode {
            override fun getCodeName() = "status"
            override fun getMessageName() = "reason"
            override fun getDataName() = "payload"
            override fun isSuccessCode() = 204
        }
        val parser: IResponseEnvelopeParser = IResponseEnvelopeParser { it.asJsonObject.get("payload") }

        override fun isDebug() = true
        override fun getBaseUrl() = "https://probe.example.test/configured/"
        override fun createRequestHeader(builder: Request.Builder) = builder
        override fun addInterceptor(): MutableList<Interceptor>? = mutableListOf(owned)
        override fun getHttpResponseCode(): IResponseCode? = contract
        override fun getResponseEnvelopeParser(): IResponseEnvelopeParser? = parser
        override fun getErrorExceptionHandler(): IErrorHandler = handler

        fun configuredInterceptors(): MutableList<Interceptor>? = addInterceptor()
        fun configuredResponseCode(): IResponseCode? = getHttpResponseCode()
        fun configuredEnvelopeParser(): IResponseEnvelopeParser? = getResponseEnvelopeParser()
    }

    interface ItemApi {
        @GET("item")
        fun item(): Call<DawnHttpResult<ContractPayload>>
    }

    private class ItemService(
        private val base: String,
        private val contract: IResponseCode?,
        private val parser: IResponseEnvelopeParser?,
        private val errorHandler: IErrorHandler
    ) : DawnNetWork<ItemApi>(ItemApi::class.java) {
        override fun isDebug() = false
        override fun getBaseUrl() = base
        override fun createRequestHeader(builder: Request.Builder) = builder
        override fun getHttpResponseCode(): IResponseCode? = contract
        override fun getResponseEnvelopeParser(): IResponseEnvelopeParser? = parser
        override fun getErrorExceptionHandler(): IErrorHandler = errorHandler
    }

    private class RecordingCall<T>(
        private val ownedRequest: Request,
        private val ownedTimeout: Timeout
    ) : Call<T> {
        var canceled = false

        override fun execute(): Response<T> = throw UnsupportedOperationException("不发起网络请求")
        override fun enqueue(callback: Callback<T>) = throw UnsupportedOperationException("不发起网络请求")
        override fun isExecuted(): Boolean = false
        override fun cancel() {
            canceled = true
        }

        override fun isCanceled(): Boolean = canceled
        override fun clone(): Call<T> = RecordingCall<T>(ownedRequest, ownedTimeout)
        override fun request(): Request = ownedRequest
        override fun timeout(): Timeout = ownedTimeout
    }

    private class ClosingBody(json: String) : ResponseBody() {
        var closeCount = 0
        private val buffered = object : ForwardingSource(Buffer().writeUtf8(json)) {
            override fun close() {
                closeCount++
                super.close()
            }
        }.buffer()

        override fun contentType(): MediaType = "application/json; charset=utf-8".toMediaType()
        override fun contentLength() = -1L
        override fun source(): BufferedSource = buffered
    }
}
