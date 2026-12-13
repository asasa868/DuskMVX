/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 基础公开契约行为测试
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.core.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class DuskContractsTest {
    @Test fun defaultPluginsContainAllIdsInStableOrderWithoutDuplicates() {
        val expected = listOf(BuiltInPluginIds.CORE, BuiltInPluginIds.LOGGING, BuiltInPluginIds.CRASH,
            BuiltInPluginIds.NETWORK, BuiltInPluginIds.STORAGE, BuiltInPluginIds.WEBVIEW,
            BuiltInPluginIds.WORK, BuiltInPluginIds.NAVIGATION, BuiltInPluginIds.AUTH, BuiltInPluginIds.MEDIA, BuiltInPluginIds.CAMERA,
            BuiltInPluginIds.TELEMETRY, BuiltInPluginIds.PUSH, BuiltInPluginIds.DEBUG)

        assertEquals(expected, DuskDefaultPlugins.ids)
        assertEquals(14, DuskDefaultPlugins.ids.toSet().size)
        expected.forEach { assertTrue(DuskDefaultPlugins.contains(it)) }
        assertFalse(DuskDefaultPlugins.contains("unknown"))
    }

    @Test fun webPolicyAcceptsOnlyValidAllowedNetworkUrls() {
        val policy = DuskWebViewPolicy()

        listOf("https://example.com", "http://example.com", "HTTPS://example.com").forEach { assertTrue(it, policy.isUrlAllowed(it)) }
        listOf("javascript:alert(1)", "file:///tmp/page", "content://media/1", "", " ", "https://", "https://bad host", "//example.com", "https://user:secret@example.com").forEach { assertFalse(it, policy.isUrlAllowed(it)) }
        assertEquals(setOf("https", "http"), policy.allowedSchemes)
        assertEquals(20L, policy.timeoutSeconds)
    }

    @Test fun webPolicyCopiesCallerConfigurationAndEnforcesRestrictions() {
        val schemes = mutableSetOf("https")
        val policy = DuskWebViewPolicy(schemes)
        schemes += "http"

        assertFalse(policy.isUrlAllowed("http://example.com"))
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(setOf("file")) }
        assertThrows(IllegalArgumentException::class.java) { DuskWebViewPolicy(timeoutSeconds = 0) }
    }

    @Test fun fakeClockRetainsInitialTimeAndAdvancesExplicitly() {
        val clock = FakeDuskClock(100L)

        assertEquals(100L, clock.nowMillis())
        assertEquals(125L, clock.advanceBy(25L))
        assertEquals(125L, clock.advanceBy(0L))
        assertThrows(IllegalArgumentException::class.java) { clock.advanceBy(-1L) }
        assertEquals(125L, clock.nowMillis())
        val overflow = FakeDuskClock(Long.MAX_VALUE)
        assertThrows(ArithmeticException::class.java) { overflow.advanceBy(1L) }
        assertEquals(Long.MAX_VALUE, overflow.nowMillis())
    }

    @Test fun fakeClockAdvancesAtomicallyAcrossThreads() {
        val clock = FakeDuskClock()
        val executor = Executors.newFixedThreadPool(4)
        try {
            val jobs = List(4) { executor.submit { repeat(1000) { clock.advanceBy(1L) } } }
            jobs.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(4000L, clock.nowMillis())
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test fun httpResultPreservesSuccessValueAndFailureCause() {
        val success: DuskHttpResult<String> = DuskHttpResult.Success("ok")
        val cause = IllegalStateException("请求失败")
        val failure: DuskHttpResult<String> = DuskHttpResult.Failure(cause, 503)
        fun label(result: DuskHttpResult<String>): String = when (result) {
            is DuskHttpResult.Success -> result.value
            is DuskHttpResult.Failure -> result.statusCode.toString()
            is DuskHttpResult.ApiFailure -> "api:${result.code}:${result.statusCode}"
            is DuskHttpResult.NetworkFailure -> "network"
            is DuskHttpResult.SerializationFailure -> "serialization"
        }

        assertEquals("ok", label(success))
        assertEquals("503", label(failure))
        assertSame(cause, (failure as DuskHttpResult.Failure).cause)
        assertNull(DuskHttpResult.Failure(cause).statusCode)
        assertNull(DuskHttpResult.Success<String?>(null).value)
        assertEquals("api:4001:400", label(DuskHttpResult.ApiFailure(4001, "参数错误", 400)))
        assertEquals("network", label(DuskHttpResult.NetworkFailure(java.io.IOException("断开"))))
        assertEquals("serialization", label(DuskHttpResult.SerializationFailure(IllegalArgumentException("坏数据"))))
    }
}
