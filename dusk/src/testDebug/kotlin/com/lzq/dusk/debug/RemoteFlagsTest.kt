/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 远端开关回归
 *
 * 本机服务返回真实响应并验证跨账号分桶与回退。
 */
package com.lzq.dusk.debug

import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.state.FeatureFlagStore
import com.lzq.dusk.debug.flags.FlagOrigin
import com.lzq.dusk.debug.flags.RemoteFlags
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteFlagsTest {
    @After fun reset() {
        DebugRuntime.reset()
        DuskContainer.reset()
    }

    @Test fun rolloutCacheDefaultsAndOverrides() = runBlocking {
        MockWebServer().use { server ->
            val store = object : FeatureFlagStore {
                var saved = emptyMap<String, String>()
                override suspend fun read() = saved
                override suspend fun write(values: Map<String, String>) { saved = values }
            }
            fun remote(subject: String) = RemoteFlags(server.url("/flags"), subject, mapOf("home" to "false"), store)
            val first = remote("b")
            assertTrue(first.flags.refresh().isFailure)
            assertEquals(0, server.requestCount)
            DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
            server.enqueue(MockResponse().setBody("""{"home":{"value":"true","percent":40}}"""))
            first.flags.load()
            assertTrue(first.flags.boolean("home"))
            assertEquals(FlagOrigin.REMOTE, first.origin.value)
            assertEquals("/flags", server.takeRequest().path)
            server.enqueue(MockResponse().setResponseCode(503))
            val other = remote("a")
            other.flags.load()
            assertFalse(other.flags.boolean("home"))
            assertEquals(FlagOrigin.CACHE, other.origin.value)
            assertNotNull("回退也视为一次完成刷新并记录时间，来源看 origin", other.flags.lastRefreshAtMillis())
            server.enqueue(MockResponse().setBody("""{"home":{"value":"true","percent":101}}"""))
            store.saved = mapOf("rules" to "{")
            first.flags.override("home", "true")
            first.flags.refresh().getOrThrow()
            assertEquals(FlagOrigin.DEFAULTS, first.origin.value)
            assertNotNull("非法规则回退仍完成刷新", first.flags.lastRefreshAtMillis())
            assertTrue(first.flags.boolean("home"))
            first.flags.override("home", null)
            assertFalse(first.flags.boolean("home"))
        }
    }
}
