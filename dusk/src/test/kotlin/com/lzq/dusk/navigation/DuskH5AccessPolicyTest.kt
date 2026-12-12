/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: H5 白名单与域外策略测试
 *
 * 覆盖白名单与 WebView 协议策略交集、域外默认拒绝、可配置外部浏览器与非法地址拒绝。
 */
package com.lzq.dusk.navigation

import com.lzq.dusk.navigation.h5.DuskH5AccessPolicy
import com.lzq.dusk.navigation.h5.DuskH5Decision
import com.lzq.dusk.navigation.h5.DuskH5ExternalPolicy
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskH5AccessPolicyTest {
    @Test
    fun originsAreIntersectedWithWebViewSchemePolicy() {
        val both = DuskH5AccessPolicy(setOf("example.com"), DuskWebViewPolicy())
        assertTrue(both.allowedOrigins.contains("https://example.com"))
        assertTrue(both.allowedOrigins.contains("http://example.com"))

        val httpsOnly = DuskH5AccessPolicy(setOf("example.com"), DuskWebViewPolicy(allowedSchemes = setOf("https")))
        assertEquals(setOf("https://example.com"), httpsOnly.allowedOrigins)
    }

    @Test
    fun invalidWhitelistEntriesAreIgnored() {
        val policy = DuskH5AccessPolicy(
            setOf("example.com", "http://bad", "a/b", "user@host", " "),
            DuskWebViewPolicy(),
        )

        assertEquals(
            setOf("https://example.com", "http://example.com"),
            policy.allowedOrigins,
        )
    }

    @Test
    fun whitelistedPageIsAllowed() {
        val policy = DuskH5AccessPolicy(setOf("example.com"), DuskWebViewPolicy())

        assertEquals(DuskH5Decision.ALLOW, policy.decide("https://example.com/article/1"))
        assertTrue(policy.isPageAllowed("http://example.com/page"))
    }

    @Test
    fun outsideHostIsRejectedByDefault() {
        val policy = DuskH5AccessPolicy(setOf("example.com"), DuskWebViewPolicy())

        assertEquals(DuskH5Decision.REJECT, policy.decide("https://other.com/page"))
    }

    @Test
    fun outsideHostCanOpenExternalWhenConfigured() {
        val policy = DuskH5AccessPolicy(
            setOf("example.com"),
            DuskWebViewPolicy(),
            DuskH5ExternalPolicy.OPEN_EXTERNAL,
        )

        assertEquals(DuskH5Decision.OPEN_EXTERNAL, policy.decide("https://other.com/page"))
        assertFalse(policy.isPageAllowed("https://other.com/page"))
    }

    @Test
    fun illegalUrlsAreAlwaysRejected() {
        val policy = DuskH5AccessPolicy(
            setOf("example.com"),
            DuskWebViewPolicy(),
            DuskH5ExternalPolicy.OPEN_EXTERNAL,
        )

        assertEquals(DuskH5Decision.REJECT, policy.decide("javascript:alert(1)"))
        assertEquals(DuskH5Decision.REJECT, policy.decide("https://user:secret@example.com/page"))
        assertEquals(DuskH5Decision.REJECT, policy.decide(""))
    }

    @Test
    fun hostWithPortMustMatchExactly() {
        val policy = DuskH5AccessPolicy(setOf("example.com:8443"), DuskWebViewPolicy())

        assertEquals(DuskH5Decision.ALLOW, policy.decide("https://example.com:8443/page"))
        assertEquals(DuskH5Decision.REJECT, policy.decide("https://example.com/page"))
        assertTrue(policy.allowedOrigins.contains("https://example.com:8443"))
    }

    @Test
    fun emptyWhitelistAllowsAnySafePageButExposesNoBridgeOrigins() {
        val policy = DuskH5AccessPolicy(emptySet(), DuskWebViewPolicy())

        assertEquals(DuskH5Decision.ALLOW, policy.decide("https://any.example.com/page"))
        assertTrue(policy.allowedOrigins.isEmpty())
    }
}
