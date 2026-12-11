/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:16
 * @version 2.0.0
 * @description: 网页安全策略扩展测试
 *
 * 覆盖 SSL 永不放行、算法暗色判定与多进程目录后缀校验。
 */
package com.lzq.dusk.webview.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskWebViewPolicyTest {
    @Test
    fun sslDecisionNeverProceeds() {
        val policy = DuskWebViewPolicy()

        assertEquals(DuskSslDecision.CANCEL, policy.sslErrorDecision("https://example.com", 0))
        assertEquals(DuskSslDecision.CANCEL, policy.sslErrorDecision("https://example.com", 5))
        assertTrue(DuskSslDecision.entries.none { it == DuskSslDecision.PROCEED && policy.sslErrorDecision("x", 1) == it })
    }

    @Test
    fun algorithmicDarkeningOnlyWhenBothEnabled() {
        val algorithmic = DuskWebViewPolicy(darkMode = DuskWebViewDarkMode.ALGORITHMIC)
        val disabled = DuskWebViewPolicy(darkMode = DuskWebViewDarkMode.NONE)

        assertTrue(algorithmic.shouldAlgorithmicDarken(systemDark = true))
        assertFalse(algorithmic.shouldAlgorithmicDarken(systemDark = false))
        assertFalse(disabled.shouldAlgorithmicDarken(systemDark = true))
    }

    @Test
    fun dataDirectorySuffixIsValidated() {
        assertEquals("dusk_web", DuskWebViewPolicy(dataDirectorySuffix = "dusk_web").dataDirectorySuffix)
        assertEquals(null, DuskWebViewPolicy().dataDirectorySuffix)
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(dataDirectorySuffix = " ") }
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(dataDirectorySuffix = "a/b") }
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(dataDirectorySuffix = "a\\b") }
    }

    @Test
    fun schemesAreNormalizedAndRestricted() {
        val policy = DuskWebViewPolicy(setOf("HTTPS"))

        assertTrue(policy.isUrlAllowed("https://example.com"))
        assertFalse(policy.isUrlAllowed("http://example.com"))
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(setOf("javascript")) }
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(setOf("https", "data")) }
    }
}
