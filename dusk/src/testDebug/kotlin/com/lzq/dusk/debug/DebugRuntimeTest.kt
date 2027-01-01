/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试能力行为测试
 *
 * 覆盖生效判定、抓包、环形缓冲、脱敏导出、开关覆盖与 Base URL 切换。
 */
package com.lzq.dusk.debug

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.network.http.DuskNetworkDebugEvent
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkDebugPhase
import com.lzq.dusk.network.http.DuskNetworkOptions
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.telemetry.jank.DEBUG_TOOLS
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DebugRuntimeTest {
    private lateinit var application: Application
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskContainer.current().application = application
        DuskNetworkRuntime.reset()
        DebugRuntime.reset()
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        DebugRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun debugInstallCopiesLimitsBeforeCallerMutatesConfig() {
        assertTrue("调试单元测试必须运行在调试工具变体", DEBUG_TOOLS)
        val container = DuskContainer().apply { isDebug = true }
        val config = DebugConfig().apply {
            enabled = true
            captureLimit = 17
            captureBodyPreviewBytes = 256
        }

        DebugRuntime.install(container, config)
        config.enabled = false
        config.captureLimit = 9_999
        config.captureBodyPreviewBytes = 65_536

        val status = DebugRuntime.bufferStatus()
        assertTrue(DebugRuntime.enabled)
        assertEquals(17, status.capacity)
        assertEquals(256, status.previewLimit)
    }

    @Test
    fun coreNotDebugKeepsEverythingOff() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = false, config = DebugConfig().apply { enabled = true })

        assertFalse(DuskDebug.enabled)
        assertFalse(DuskDebug.captureActive)
        assertTrue(DuskDebug.records().value.isEmpty())
        assertNull(DuskNetworkDebugHooks.observer)
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
        assertFalse(DuskDebug.setBaseUrl(server.url("/").toString()))
        assertNull(DuskDebug.initializationSnapshot())
        assertTrue(DuskDebug.diBindings().isEmpty())
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun exportDiagnosticsUsesCurrentLocale() {
        installDebug(isDebug = true)

        val text = DuskDebug.exportDiagnostics()

        assertTrue(text.contains("DuskMVX diagnostic report"))
        assertTrue(text.contains("Exported at:"))
        assertTrue(text.contains("DataStore stores: 0"))
        assertTrue(text.contains("Room databases: 0"))
        assertFalse(text.contains("调试诊断"))
    }

    @Test
    fun coreDebugEnablesCaptureBeforeClientCreation() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)

        installDebug(isDebug = true)

        assertTrue(DuskDebug.enabled)
        assertTrue(DuskDebug.captureActive)
        assertNotNull(DuskNetworkDebugHooks.observer)
    }

    @Test
    fun captureIsInactiveWhenClientAlreadyCreated() = runBlocking {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        DuskNetworkRuntime.network().client
        server.enqueue(jsonResponse(1, "late"))

        installDebug(isDebug = true)
        DuskNetworkRuntime.network().execute(
            request = Request.Builder().url(server.url("/late").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )

        assertTrue(DuskDebug.enabled)
        assertFalse("客户端已创建时不得声称抓包已激活", DuskDebug.captureActive)
        assertTrue(DuskDebug.records().value.isEmpty())
    }

    @Test
    fun capturesRequestWithHeadersPreviewAndDuration() = runBlocking {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)
        server.enqueue(
            jsonResponse(2, "debug")
                .setHeader("X-Response", "yes"),
        )

        DuskNetworkRuntime.network().execute(
            request = Request.Builder()
                .url(server.url("/v1/items").toString())
                .header("Authorization", "Bearer secret")
                .build(),
            dataSerializer = DebugPayload.serializer(),
        )

        val record = DuskDebug.records().value.single()
        assertEquals("GET", record.method)
        assertTrue(record.url.endsWith("/v1/items"))
        assertEquals(200, record.statusCode)
        assertEquals("Bearer secret", record.requestHeaders["Authorization"])
        assertEquals("yes", record.responseHeaders["X-Response"])
        assertTrue(record.bodyPreview.orEmpty().contains("\"id\":2"))
        assertTrue(record.durationMillis >= 0)
    }

    @Test
    fun captureWorksWithHostProvidedClient() = runBlocking {
        val hostClient = OkHttpClient()
        DuskNetworkRuntime.install(
            DuskNetworkOptions(baseUrl = server.url("/").toString(), clientProvider = { hostClient }),
            null,
        )
        installDebug(isDebug = true)
        server.enqueue(jsonResponse(4, "host"))

        DuskNetworkRuntime.network().execute(
            request = Request.Builder().url(server.url("/v1/items").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )

        val record = DuskDebug.records().value.single()
        assertEquals(200, record.statusCode)
        assertTrue("宿主客户端也必须在调试构建下被抓包", record.bodyPreview.orEmpty().contains("\"id\":4"))
    }

    @Test
    fun ringBufferKeepsLatestAndClearEmpties() = runBlocking {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true, config = DebugConfig().apply { captureLimit = 2 })
        repeat(3) { index ->
            server.enqueue(jsonResponse(index, "r$index"))
            DuskNetworkRuntime.network().execute(
                request = Request.Builder().url(server.url("/r$index").toString()).build(),
                dataSerializer = DebugPayload.serializer(),
            )
        }

        val records = DuskDebug.records().value
        assertEquals(2, records.size)
        assertTrue(records.first().url.endsWith("/r1"))
        assertTrue(records.last().url.endsWith("/r2"))

        DuskDebug.clearRecords()
        assertTrue(DuskDebug.records().value.isEmpty())
    }

    @Test
    fun exportMasksSecretsAndOmitsInstanceValues() = runBlocking {
        DuskContainer.current().di.put(DebugSecret::class, DebugSecret("hunter2"))
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)
        server.enqueue(
            jsonResponse(3, "secret")
                .setHeader("Set-Cookie", "SID=cookie-secret"),
        )

        DuskNetworkRuntime.network().execute(
            request = Request.Builder()
                .url(server.url("/v1/items").toString() + "?token=url-secret")
                .header("Authorization", "Bearer secret")
                .header("Cookie", "SID=abc")
                .build(),
            dataSerializer = DebugPayload.serializer(),
        )

        val text = DuskDebug.exportDiagnostics()

        assertFalse(text.contains("Bearer secret"))
        assertFalse(text.contains("SID=abc"))
        assertFalse(text.contains("cookie-secret"))
        assertFalse(text.contains("url-secret"))
        assertFalse("DI 实例值绝不进入导出", text.contains("hunter2"))
        assertTrue(text.contains("Authorization"))
        assertTrue(text.contains("长度"))
        assertTrue(text.contains("com.lzq.dusk.debug.DebugSecret"))
    }

    @Test
    fun exportMasksUrlUserInfoPathFragmentAndSignatureQuery() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)
        emitEvent(
            url = "https://alice-user:hunter2@api.example.com/reset/secret-token/users/123456/v1/items" +
                "?api_key=key-secret&signature=sig-secret&X-Amz-Signature=amz-secret&key=key-param-secret" +
                "&sign=sign-secret&redirect=https://app.example.com/cb?token=nested-secret" +
                "&next=/reset/path-secret&page=2#frag-secret",
            responseHeaders = mapOf(
                "X-Api-Key" to "header-key-secret",
                "X-Trace" to "trace-ok",
                "Location" to "https://app.example.com/cb?code=location-secret",
            ),
        )

        val text = DuskDebug.exportDiagnostics()

        assertFalse(text.contains("alice-user"))
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("secret-token"))
        assertFalse(text.contains("key-secret"))
        assertFalse(text.contains("sig-secret"))
        assertFalse(text.contains("amz-secret"))
        assertFalse(text.contains("frag-secret"))
        assertFalse(text.contains("header-key-secret"))
        assertFalse(text.contains("key-param-secret"))
        assertFalse(text.contains("sign-secret"))
        assertFalse("内嵌在回调地址里的令牌必须遮罩", text.contains("nested-secret"))
        assertFalse("相对路径参数里的令牌必须遮罩", text.contains("path-secret"))
        assertFalse("跳转头里的授权码必须遮罩", text.contains("location-secret"))
        assertFalse("纯数字路径段按标识符遮罩", text.contains("123456"))
        assertTrue(text.contains("api.example.com"))
        assertTrue("普通路径段保留", text.contains("/v1/items"))
        assertTrue(text.contains("page=2"))
        assertTrue(text.contains("trace-ok"))
    }

    @Test
    fun exportMasksResponseBodiesAcrossFormats() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)
        val cases = listOf(
            "/form" to "access_token=token-form-secret&refresh_token=refresh-form-secret&user=alice",
            "/plain" to "password=hunter2-plain user=alice",
            "/xml" to "<token>xml-token-secret</token><user>alice</user>",
            "/json" to """{"token":123456,"secret":true,"password":987654321,"name":"alice"}""",
            "/escaped" to """{"token":"ab\"cd-escaped-secret"}""",
            "/single" to "{'password': 'single-secret'}",
            "/header" to "Authorization: Bearer bearer-secret\nCookie: SID=cookie-line-secret",
            "/truncated" to """{"token":"truncated-secret""",
        )
        cases.forEach { (path, body) ->
            emitEvent(url = "https://api.example.com$path", body = body)
        }

        val text = DuskDebug.exportDiagnostics()

        listOf(
            "token-form-secret",
            "refresh-form-secret",
            "hunter2-plain",
            "xml-token-secret",
            "123456",
            "987654321",
            "ab\\\"cd-escaped-secret",
            "single-secret",
            "bearer-secret",
            "cookie-line-secret",
            "truncated-secret",
        ).forEach { secret ->
            assertFalse("导出不得包含敏感值 $secret", text.contains(secret))
        }
        assertFalse("非字符串敏感值也必须遮罩", text.contains("\"secret\":true"))
    }

    @Test
    fun diBindingsExposeTypeKindWithoutValues() {
        DuskContainer.current().di.put(DebugSecret::class, DebugSecret("hunter2"))
        DuskContainer.current().di.factory(DebugOther::class) { DebugOther() }
        installDebug(isDebug = true)

        val bindings = DuskDebug.diBindings()

        assertTrue(bindings.any { it.type.endsWith("DebugSecret") && it.kind == "INSTANCE" })
        assertTrue(bindings.any { it.type.endsWith("DebugOther") && it.kind == "FACTORY" })
        assertFalse(bindings.any { it.type.contains("hunter2") })
    }

    @Test
    fun overrideFlagLandsOnFeatureFlagsAndCanBeCleared() {
        val flags = FeatureFlags(defaults = mapOf("offline" to "true"))
        DuskContainer.current().featureFlags = flags
        installDebug(isDebug = true)

        DuskDebug.overrideFlag("offline", "false")
        assertEquals("false", flags.values.value["offline"])

        DuskDebug.overrideFlag("offline", null)
        assertEquals("true", flags.values.value["offline"])
    }

    @Test
    fun setBaseUrlRequiresInstalledNetwork() {
        installDebug(isDebug = true)

        assertFalse("network 未安装时不得生效", DuskDebug.setBaseUrl(server.url("/").toString()))
        assertFalse(DuskDebug.clearBaseUrl())
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
    }

    @Test
    fun setBaseUrlRewritesRequestsAndClearRestoresPrimary() = runBlocking {
        val overrideServer = MockWebServer().apply { start() }
        try {
            DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
            installDebug(isDebug = true)
            val network = DuskNetworkRuntime.network()
            overrideServer.enqueue(jsonResponse(9, "override"))

            assertTrue(DuskDebug.setBaseUrl(overrideServer.url("/").toString()))
            val overridden = network.execute(
                request = Request.Builder().url(server.url("/envelope").toString()).build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(9, "override")), overridden)
            assertEquals("/envelope", overrideServer.takeRequest().path)

            server.enqueue(jsonResponse(4, "primary"))
            assertTrue(DuskDebug.clearBaseUrl())
            val restored = network.execute(
                request = Request.Builder().url(server.url("/envelope").toString()).build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(4, "primary")), restored)
        } finally {
            overrideServer.shutdown()
        }
    }

    @Test
    fun invalidBaseUrlIsRejected() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)

        assertFalse(DuskDebug.setBaseUrl("ftp://example.com"))
        assertFalse(DuskDebug.setBaseUrl("not-a-url"))
        assertFalse("非法端口必须在设置期拒绝", DuskDebug.setBaseUrl("http://localhost:99999/"))
        assertFalse("不接受 userinfo", DuskDebug.setBaseUrl("https://user:pass@example.com/"))
        assertFalse("不接受查询串", DuskDebug.setBaseUrl("https://example.com/path?x=1"))
        assertFalse(DuskDebug.setBaseUrl("https://example.com/path#fragment"))
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
    }

    @Test
    fun setBaseUrlRequiresValidPrimaryBaseUrl() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = ""), null)
        installDebug(isDebug = true)

        assertFalse("无主 baseUrl 时覆盖不会生效，必须返回 false", DuskDebug.setBaseUrl(server.url("/").toString()))
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)

        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = "http://"), null)
        installDebug(isDebug = true)
        assertFalse("主 baseUrl 非法时覆盖不会生效", DuskDebug.setBaseUrl(server.url("/").toString()))
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
    }

    @Test
    fun setBaseUrlNormalizesValidUrlWithoutTrailingSlash() {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        installDebug(isDebug = true)
        val overrideServer = MockWebServer().apply { start() }
        try {
            assertTrue(DuskDebug.setBaseUrl("http://localhost:${overrideServer.port}/prefix"))
            assertEquals(
                "http://localhost:${overrideServer.port}/prefix/",
                DuskNetworkDebugHooks.baseUrlOverride,
            )
        } finally {
            overrideServer.shutdown()
        }
    }

    private fun emitEvent(
        url: String,
        body: String? = null,
        requestHeaders: Map<String, String> = emptyMap(),
        responseHeaders: Map<String, String> = emptyMap(),
    ) {
        val observer = requireNotNull(DuskNetworkDebugHooks.observer)
        observer.onEvent(
            DuskNetworkDebugEvent(
                phase = DuskNetworkDebugPhase.FINISHED,
                method = "POST",
                url = url,
                statusCode = 200,
                durationMillis = 3L,
                atMillis = 1_000L,
                requestHeaders = requestHeaders,
                responseHeaders = responseHeaders,
                bodyPreview = body,
            ),
        )
    }

    private fun installDebug(isDebug: Boolean, config: DebugConfig = DebugConfig()) {
        DuskContainer.current().isDebug = isDebug
        DebugPlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@DebugRuntimeTest.application
                override val container: DuskContainer = DuskContainer.current()
                override val source: PluginSource = PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            config,
        )
    }

    private fun jsonResponse(id: Int, name: String): MockResponse = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody("""{"code":0,"message":"","data":{"id":$id,"name":"$name"}}""")
}

@Serializable
private data class DebugPayload(val id: Int, val name: String)

private class DebugSecret(val value: String)

private class DebugOther
