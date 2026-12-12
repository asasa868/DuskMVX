/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 页面指令解析测试
 *
 * 覆盖有参/无参成功、缺参与类型不符、未知页面接管链、自定义解码器与配置门控。
 */
package com.lzq.dusk.navigation

import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.config.DuskFallback
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.config.DuskRouteConfig
import com.lzq.dusk.navigation.config.DuskRouteRule
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.payload.DuskRoutePayload
import com.lzq.dusk.navigation.payload.DuskRoutePayloadDecoder
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.payload.DuskRouteResolution
import com.lzq.dusk.navigation.payload.DuskRouteResolver
import com.lzq.dusk.navigation.payload.JsonDuskRoutePayloadDecoder
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Serializable
data class ArticlePage(val id: String) : DuskRoute

@Serializable
data object SettingsPage : DuskRoute

@Serializable
data object PayloadHome : DuskRoute

@Serializable
data object PayloadFallback : DuskRoute

class DuskRoutePayloadTest {
    private val registry = DuskRouteRegistry()

    @Before
    fun setUp() {
        registry.register("article", ArticlePage.serializer())
        registry.register("settings", SettingsPage.serializer())
    }

    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
    }

    @Test
    fun resolvesPageWithParameters() {
        val resolution = resolver().resolve("""{"page":"article","params":{"id":"42"}}""")

        assertEquals(DuskRouteResolution.Resolved(ArticlePage("42")), resolution)
    }

    @Test
    fun resolvesPageWithoutParameters() {
        val resolution = resolver().resolve("""{"page":"settings"}""")

        assertEquals(DuskRouteResolution.Resolved(SettingsPage), resolution)
    }

    @Test
    fun missingRequiredParameterIsInvalidParams() {
        val resolution = resolver().resolve("""{"page":"article","params":{}}""")

        assertTrue(resolution is DuskRouteResolution.InvalidParams)
        assertEquals("article", (resolution as DuskRouteResolution.InvalidParams).page)
    }

    @Test
    fun wrongParameterTypeIsInvalidParams() {
        val resolution = resolver().resolve("""{"page":"article","params":{"id":42}}""")

        assertTrue(resolution is DuskRouteResolution.InvalidParams)
    }

    @Test
    fun decodeErrorCallbackTakesOver() {
        val options = options(onDecodeError = { page, _ -> if (page == "article") PayloadFallback else null })

        val resolution = resolver(options).resolve("""{"page":"article","params":{}}""")

        assertEquals(DuskRouteResolution.Resolved(PayloadFallback), resolution)
    }

    @Test
    fun fallbackRouteUsedWhenDecodeFails() {
        val resolution = resolver(options(fallbackRoute = PayloadFallback))
            .resolve("""{"page":"article","params":{}}""")

        assertEquals(DuskRouteResolution.Resolved(PayloadFallback), resolution)
    }

    @Test
    fun unknownPageUsesCallbackThenFallbackThenIgnored() {
        val viaCallback = resolver(options(onUnknownPage = { _, _ -> PayloadFallback }))
            .resolve("""{"page":"missing"}""")
        assertEquals(DuskRouteResolution.Resolved(PayloadFallback), viaCallback)

        val viaFallback = resolver(options(fallbackRoute = PayloadFallback))
            .resolve("""{"page":"missing"}""")
        assertEquals(DuskRouteResolution.Resolved(PayloadFallback), viaFallback)

        assertEquals(
            DuskRouteResolution.Ignored("missing"),
            resolver().resolve("""{"page":"missing"}"""),
        )
    }

    @Test
    fun configuredH5FallbackIsUsed() {
        val config = DuskRouteConfig(
            version = 1,
            fallback = DuskFallback.H5("https://h5.example.com/fallback"),
        )

        val resolution = resolver(config = config).resolve("""{"page":"missing"}""")

        assertEquals(DuskRouteResolution.Resolved(DuskH5Route("https://h5.example.com/fallback")), resolution)
    }

    @Test
    fun customPayloadDecoderIsUsed() {
        val decoder = object : DuskRoutePayloadDecoder {
            override fun decode(raw: String): DuskRoutePayload {
                val root = Json.parseToJsonElement(raw).jsonObject
                val page = root.getValue("p").jsonPrimitive.content
                val params = root["a"]?.jsonObject?.let { obj ->
                    JsonObject(obj.mapValues { (_, value) -> JsonPrimitive(value.jsonPrimitive.content) })
                }
                return DuskRoutePayload(page, params)
            }
        }

        val resolution = resolver(options(decoder = decoder))
            .resolve("""{"p":"article","a":{"id":"7"}}""")

        assertEquals(DuskRouteResolution.Resolved(ArticlePage("7")), resolution)
    }

    @Test
    fun invalidRawPayloadIsIgnoredWithoutCallback() {
        val resolution = resolver().resolve("{not-json")

        assertEquals(DuskRouteResolution.Ignored(""), resolution)
    }

    @Test
    fun disabledPageIsTreatedAsUnknown() {
        val config = DuskRouteConfig(version = 1, routes = listOf(DuskRouteRule("article", enabled = false)))

        val resolution = resolver(config = config).resolve("""{"page":"article","params":{"id":"1"}}""")

        assertEquals(DuskRouteResolution.Ignored("article"), resolution)
    }

    @Test
    fun minimumVersionGatesPage() {
        val tooHigh = DuskRouteConfig(version = 1, routes = listOf(DuskRouteRule("article", minAppVersion = "9.9.9")))
        assertEquals(
            DuskRouteResolution.Ignored("article"),
            resolver(config = tooHigh).resolve("""{"page":"article","params":{"id":"1"}}"""),
        )

        val satisfied = DuskRouteConfig(version = 1, routes = listOf(DuskRouteRule("article", minAppVersion = "2.1.0")))
        assertEquals(
            DuskRouteResolution.Resolved(ArticlePage("1")),
            resolver(config = satisfied).resolve("""{"page":"article","params":{"id":"1"}}"""),
        )
    }

    @Test
    fun navigateByPayloadRequiresAttachedController() {
        installRuntime()

        assertFalse(DuskNavigation.navigateByPayload("""{"page":"article","params":{"id":"1"}}"""))

        val controller = DuskNavController(NavBackStack<DuskRoute>(PayloadHome))
        DuskNavigationRuntime.attach(controller)

        assertTrue(DuskNavigation.navigateByPayload("""{"page":"article","params":{"id":"1"}}"""))
        assertEquals(listOf<DuskRoute>(PayloadHome, ArticlePage("1")), controller.stack)
    }

    private fun installRuntime() {
        val config = DuskNavigationConfig().apply { registry = this@DuskRoutePayloadTest.registry }
        DuskNavigationRuntime.install(config.snapshot(), null)
    }

    private fun resolver(
        options: DuskNavigationOptions = options(),
        config: DuskRouteConfig = DuskRouteConfig(version = 0),
    ): DuskRouteResolver = DuskRouteResolver(options, config, registry)

    private fun options(
        fallbackRoute: DuskRoute? = null,
        onUnknownPage: ((String, DuskRoutePayload) -> DuskRoute?)? = null,
        onDecodeError: ((String, Throwable) -> DuskRoute?)? = null,
        decoder: DuskRoutePayloadDecoder = JsonDuskRoutePayloadDecoder(),
    ): DuskNavigationOptions = DuskNavigationOptions(
        fallbackRoute = fallbackRoute,
        onUnknownPage = onUnknownPage,
        onDecodeError = onDecodeError,
        payloadDecoder = decoder,
        registry = registry,
    )
}
