/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 深链匹配与分发测试
 *
 * 覆盖 scheme/host/命名段命中与不命中、非法 URI 与非法模式，以及有/无控制器时的分发行为。
 */
package com.lzq.dusk.navigation

import android.net.Uri
import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@Serializable
data object DeepLinkHome : DuskRoute

@Serializable
data class DeepLinkDetail(val id: String) : DuskRoute

@RunWith(RobolectricTestRunner::class)
class DuskDeepLinkTest {
    @Before
    fun setUp() {
        DuskNavigationRuntime.reset()
    }

    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
    }

    private fun articleLink(
        scheme: String = "dusk",
        host: String? = "app",
        pattern: String = "/article/{id}",
        build: (Map<String, String>) -> DuskRoute? = { params -> params["id"]?.let(::DeepLinkDetail) },
    ) = DuskDeepLink(scheme = scheme, host = host, pathPattern = pattern, build = build)

    private fun install(vararg links: DuskDeepLink) {
        DuskNavigationRuntime.install(DuskNavigationOptions(deepLinks = links.toList()))
    }

    @Test
    fun matchesSchemeHostAndNamedSegments() {
        install(articleLink())

        assertEquals(DeepLinkDetail("42"), DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
    }

    @Test
    fun decodesPercentEncodedSegment() {
        install(articleLink())

        assertEquals(DeepLinkDetail("a b"), DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/a%20b")))
    }

    @Test
    fun rejectsSchemeMismatch() {
        install(articleLink())

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("https://app/article/42")))
    }

    @Test
    fun rejectsHostMismatch() {
        install(articleLink())

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://other/article/42")))
    }

    @Test
    fun rejectsMissingExtraOrMismatchedSegments() {
        install(articleLink())

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article")))
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42/extra")))
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/story/42")))
    }

    @Test
    fun rejectsIllegalUri() {
        install(articleLink())

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("article/42")))
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("")))
    }

    @Test
    fun malformedPatternNeitherThrowsNorMatches() {
        install(articleLink(pattern = "/article/{id"))

        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
        // 非法模式不应把带花括号的字面段当作通配。
        assertNull(DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/{id")))
    }

    @Test
    fun nullHostMatchesAnyHost() {
        install(articleLink(host = null))

        assertEquals(DeepLinkDetail("7"), DuskNavigation.parseDeepLink(Uri.parse("dusk://anything/article/7")))
    }

    @Test
    fun buildReturningNullFallsThroughToNextRule() {
        install(
            articleLink(build = { null }),
            articleLink(build = { params -> params["id"]?.let { DeepLinkDetail("fallback-$it") } }),
        )

        assertEquals(DeepLinkDetail("fallback-42"), DuskNavigation.parseDeepLink(Uri.parse("dusk://app/article/42")))
    }

    @Test
    fun handleDeepLinkWithoutControllerReportsEventAndReturnsFalse() {
        val events = mutableListOf<DuskNavEvent>()
        DuskNavigationRuntime.install(DuskNavigationOptions(deepLinks = listOf(articleLink()), onEvent = { events += it }))

        assertFalse(DuskNavigation.handleDeepLink(Uri.parse("dusk://app/article/42")))
        val event = events.single() as DuskNavEvent.DeepLinkUnattached
        assertTrue(event.uri.contains("/article/42"))
    }

    @Test
    fun handleDeepLinkNavigatesThroughAttachedController() {
        install(articleLink())
        val controller = DuskNavigation.controller(NavBackStack<DuskRoute>(DeepLinkHome))
        DuskNavigationRuntime.attach(controller)

        assertTrue(DuskNavigation.handleDeepLink(Uri.parse("dusk://app/article/42")))
        assertEquals(listOf<DuskRoute>(DeepLinkHome, DeepLinkDetail("42")), controller.stack)

        DuskNavigationRuntime.detach(controller)
    }
}
