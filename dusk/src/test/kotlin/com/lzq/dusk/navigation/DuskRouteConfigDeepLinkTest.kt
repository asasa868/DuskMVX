/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 下发深链规则测试
 *
 * 覆盖配置下发规则命中、命名段解码、禁用与最低版本门控以及非法规则整级拒绝。
 */
package com.lzq.dusk.navigation

import android.net.Uri
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.config.DuskRouteConfigOrigin
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@Serializable
data class ConfigArticle(val id: String) : DuskRoute

@RunWith(RobolectricTestRunner::class)
class DuskRouteConfigDeepLinkTest {
    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
    }

    @Test
    fun configuredRuleResolvesThroughRegistry() {
        install(
            """
            {"version":2,"routes":[{"id":"article","deepLinks":[{"scheme":"dusk","host":"app","path":"/article/{id}"}]}],"fallback":{"type":"home"}}
            """.trimIndent(),
        )

        assertEquals(ConfigArticle("42"), DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
        assertEquals(ConfigArticle("a b"), DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/a%20b")))
        assertEquals(DuskRouteConfigOrigin.CACHE, DuskNavigation.routeConfigState().value.origin)
    }

    @Test
    fun nonMatchingHostIsIgnored() {
        install(
            """
            {"version":2,"routes":[{"id":"article","deepLinks":[{"scheme":"dusk","host":"app","path":"/article/{id}"}]}]}
            """.trimIndent(),
        )

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://other/article/42")))
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("https://app/article/42")))
    }

    @Test
    fun disabledRuleDoesNotMatch() {
        install(
            """
            {"version":2,"routes":[{"id":"article","enabled":false,"deepLinks":[{"scheme":"dusk","host":"app","path":"/article/{id}"}]}]}
            """.trimIndent(),
        )

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
    }

    @Test
    fun minimumVersionAboveCurrentDisablesRule() {
        install(
            """
            {"version":2,"routes":[{"id":"article","minAppVersion":"9.9.9","deepLinks":[{"scheme":"dusk","host":"app","path":"/article/{id}"}]}]}
            """.trimIndent(),
        )

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
    }

    @Test
    fun dangerousSchemeInvalidatesWholeLevel() {
        install(
            """
            {"version":2,"routes":[{"id":"article","deepLinks":[{"scheme":"javascript","host":"app","path":"/article/{id}"}]}]}
            """.trimIndent(),
        )

        assertEquals(DuskRouteConfigOrigin.DEFAULT, DuskNavigation.routeConfigState().value.origin)
        assertNotNull(DuskNavigation.routeConfigState().value.error)
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
    }

    private fun install(configJson: String) = runBlocking {
        DuskNavigationRuntime.reset()
        val registry = DuskRouteRegistry().apply {
            register("article") { params -> ConfigArticle(params?.get("id")?.jsonPrimitive?.content.orEmpty()) }
        }
        val config = DuskNavigationConfig().apply {
            this.registry = registry
            routeConfigCache = MemoryKeyValueStore(mapOf(CACHE_KEY to configJson))
        }
        DuskNavigationRuntime.install(config.snapshot(), null)
        DuskNavigationRuntime.refreshAwait()
    }

    private companion object {
        const val CACHE_KEY = "dusk.navigation.route_config"
    }
}
