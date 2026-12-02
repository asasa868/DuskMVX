package com.example.duskmvx.catalog.contracts

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.core.DawnCallAdapterFactory
import com.lzq.dawn.network.core.DawnConverterFactory
import com.lzq.dawn.network.core.DawnRequestBodyConverter
import com.lzq.dawn.network.core.DawnResponseBodyConverter
import com.lzq.dawn.network.core.IResponseCode
import com.lzq.dawn.network.core.IResponseEnvelopeParser
import com.lzq.dawn.network.error.DawnException
import com.lzq.dawn.network.error.IErrorHandler
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Call
import retrofit2.Converter
import retrofit2.Retrofit

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 直接检查公开网络工厂和转换器的固定序列化结果、错误传播和资源关闭。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class NetworkConverterContractsTest {
    @Test
    fun requestConverterWritesExactJsonBytesAndMediaType() {
        val gson = Gson()
        val adapter = gson.getAdapter(RequestPayload::class.java)
        val converter = DawnRequestBodyConverter(gson, adapter)
        val body = converter.convert(RequestPayload(7, "Dusk"))
        val bytes = Buffer().also(body::writeTo).readByteArray()

        assertEquals("{\"id\":7,\"label\":\"Dusk\"}", bytes.toString(Charsets.UTF_8))
        assertEquals("application/json; charset=UTF-8", body.contentType().toString())
    }

    @Test
    fun converterFactoryBuildsRequestAndCustomEnvelopeConverters() {
        val gson = Gson()
        val handler = RecordingHandler()
        val parser = IResponseEnvelopeParser { it.asJsonObject.get("payload") }
        val factory = DawnConverterFactory(gson, null, handler, parser)
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()

        @Suppress("UNCHECKED_CAST")
        val requestConverter = factory.requestBodyConverter(
            RequestPayload::class.java, emptyArray(), emptyArray(), retrofit
        ) as Converter<RequestPayload, okhttp3.RequestBody>
        val requestBody = requestConverter.convert(RequestPayload(11, "factory"))
        val requestBytes = Buffer().also { requestBody!!.writeTo(it) }.readByteArray()
        assertEquals("{\"id\":11,\"label\":\"factory\"}", requestBytes.toString(Charsets.UTF_8))

        @Suppress("UNCHECKED_CAST")
        val responseConverter = factory.responseBodyConverter(
            RequestPayload::class.java, emptyArray(), retrofit
        ) as Converter<ResponseBody, RequestPayload>
        val body = ClosingBody("{\"status\":\"ok\",\"payload\":{\"id\":12,\"label\":\"factory\"}}")
        val result = responseConverter.convert(body)

        assertEquals(RequestPayload(12, "factory"), result)
        assertEquals(1, body.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun legacyResponseConverterParsesEnvelopeAndClosesBody() {
        val handler = RecordingHandler()
        val body = ClosingBody("{\"code\":0,\"msg\":\"ok\",\"data\":{\"id\":7,\"label\":\"Dusk\"}}")
        val converter = DawnResponseBodyConverter(Gson(), Gson().getAdapter(RequestPayload::class.java), contract(), handler)
        val result = converter.convert(body)

        assertEquals(RequestPayload(7, "Dusk"), result)
        assertEquals(1, body.closeCount)
        assertTrue(handler.errors.isEmpty())
    }

    @Test
    fun legacyBusinessFailureNotifiesOnceAndClosesBody() {
        val handler = RecordingHandler()
        val body = ClosingBody("{\"code\":401,\"msg\":\"denied\",\"data\":null}")
        val converter = DawnResponseBodyConverter(Gson(), Gson().getAdapter(RequestPayload::class.java), contract(), handler)
        val failure = assertThrows(DawnException::class.java) { converter.convert(body) }

        assertEquals(401, failure.code)
        assertEquals("denied", failure.message)
        assertEquals(listOf(failure), handler.errors)
        assertEquals(1, body.closeCount)
    }

    @Test
    fun customEnvelopeConstructorUsesParserAndClosesBody() {
        val body = ClosingBody("{\"status\":\"ok\",\"payload\":{\"id\":9,\"label\":\"bound\"}}")
        val parser = IResponseEnvelopeParser { it.asJsonObject.get("payload") }
        val response = Gson().fromJson<JsonElement>(
            "{\"status\":\"ok\",\"payload\":{\"id\":9,\"label\":\"bound\"}}",
            JsonElement::class.java
        )
        assertEquals(9, parser.parse(response)?.asJsonObject?.get("id")?.asInt)
        val converter = DawnResponseBodyConverter(Gson(), Gson().getAdapter(RequestPayload::class.java),
            null, RecordingHandler(), parser)
        val result = converter.convert(body)

        assertEquals(RequestPayload(9, "bound"), result)
        assertEquals(1, body.closeCount)
    }

    @Test
    fun malformedCustomEnvelopePropagatesParseFailureAndStillClosesBody() {
        val body = ClosingBody("{\"status\":\"ok\"}")
        val parser = IResponseEnvelopeParser { throw com.google.gson.JsonParseException("payload missing") }
        val converter = DawnResponseBodyConverter(Gson(), Gson().getAdapter(RequestPayload::class.java),
            null, RecordingHandler(), parser)

        assertThrows(com.google.gson.JsonParseException::class.java) { converter.convert(body) }
        assertEquals(1, body.closeCount)
    }

    @Test
    fun callAdapterSelectsOnlyParameterizedDawnHttpResultCalls() {
        val handler = RecordingHandler()
        val defaultFactory = DawnCallAdapterFactory()
        val factory = DawnCallAdapterFactory(handler)
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()
        val resultType = object : TypeToken<Call<DawnHttpResult<RequestPayload>>>() {}.type
        val responseType = object : TypeToken<DawnHttpResult<RequestPayload>>() {}.type
        val stringType = object : TypeToken<Call<String>>() {}.type
        val adapter = factory.get(resultType, emptyArray(), retrofit)!!

        assertEquals(responseType, adapter.responseType())
        assertNull(defaultFactory.get(stringType, emptyArray(), retrofit))
        assertNull(factory.get(String::class.java, emptyArray(), retrofit))
        val companionFactory = DawnCallAdapterFactory.create(handler)
        assertEquals(responseType, companionFactory.get(resultType, emptyArray(), retrofit)!!.responseType())
    }

    @Test
    fun rawCallTypeIsRejectedWithThePublicDiagnostic() {
        val factory = DawnCallAdapterFactory()
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").build()
        val failure = assertThrows(IllegalStateException::class.java) {
            factory.get(Call::class.java, emptyArray(), retrofit)
        }

        assertEquals("return type must be parameterized as Call<DawnHttpResult<<Foo>> or Call<DawnHttpResult<out Foo>>", failure.message)
    }

    private fun contract() = object : IResponseCode {
        override fun getCodeName() = "code"
        override fun getMessageName() = "msg"
        override fun getDataName() = "data"
        override fun isSuccessCode() = 0
    }

    private data class RequestPayload(val id: Int, val label: String)

    private class RecordingHandler : IErrorHandler {
        val errors = mutableListOf<DawnException>()
        override fun handleError(dawnException: DawnException) { errors += dawnException }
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
