/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: 路由配置三级合并测试
 *
 * 覆盖远端优先、远端失败回退缓存、缓存非法回退默认、版本单调与语义校验失败回退。
 */
package com.lzq.dusk.navigation

import com.lzq.dusk.navigation.config.DuskRouteConfigOrigin
import com.lzq.dusk.navigation.config.DuskRouteConfigResolver
import com.lzq.dusk.navigation.config.DuskRouteConfigSource
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskRouteConfigResolverTest {
    @Test
    fun remoteConfigWinsAndIsWrittenToCache() = runTest {
        val store = MemoryKeyValueStore(mapOf(CACHE_KEY to configJson(1, "cache.example.com")))
        val resolver = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { configJson(2, "remote.example.com") },
            cache = store,
        )

        val resolution = resolver.refresh()

        assertEquals(DuskRouteConfigOrigin.REMOTE, resolution.state.origin)
        assertEquals(2, resolution.config.version)
        assertEquals("remote.example.com", resolution.config.routes.single().h5Hosts.single())
        assertNull(resolution.state.error)
        assertTrue(store.snapshot.value.getValue(CACHE_KEY).contains("remote.example.com"))
    }

    @Test
    fun remoteFailureFallsBackToCacheAndReportsError() = runTest {
        val store = MemoryKeyValueStore(mapOf(CACHE_KEY to configJson(3, "cache.example.com")))
        val resolver = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { error("network down") },
            cache = store,
        )

        val resolution = resolver.refresh()

        assertEquals(DuskRouteConfigOrigin.CACHE, resolution.state.origin)
        assertEquals(3, resolution.config.version)
        assertNotNull(resolution.state.error)
    }

    @Test
    fun lowerRemoteVersionIsRejectedInFavorOfCache() = runTest {
        val store = MemoryKeyValueStore(mapOf(CACHE_KEY to configJson(5, "cache.example.com")))
        val resolver = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { configJson(4, "remote.example.com") },
            cache = store,
        )

        val resolution = resolver.refresh()

        assertEquals(DuskRouteConfigOrigin.CACHE, resolution.state.origin)
        assertTrue(resolution.state.error!!.contains("低于缓存版本"))
    }

    @Test
    fun invalidRemoteFallsBackToCache() = runTest {
        val store = MemoryKeyValueStore(mapOf(CACHE_KEY to configJson(1, "cache.example.com")))
        val invalid = """{"version":9,"routes":[{"id":"bad","h5Hosts":["http://bad host"]}]}"""
        val resolver = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { invalid },
            cache = store,
        )

        val resolution = resolver.refresh()

        assertEquals(DuskRouteConfigOrigin.CACHE, resolution.state.origin)
        assertNotNull(resolution.state.error)
    }

    @Test
    fun invalidJsonAtEveryLevelFallsBackToDefault() = runTest {
        val store = MemoryKeyValueStore(mapOf(CACHE_KEY to "not-json"))
        val resolver = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { "{broken" },
            cache = store,
        )

        val resolution = resolver.refresh()

        assertEquals(DuskRouteConfigOrigin.DEFAULT, resolution.state.origin)
        assertEquals(0, resolution.config.version)
        assertTrue(resolution.config.routes.isEmpty())
        assertNotNull(resolution.state.error)
    }

    @Test
    fun emptySourceAndCacheGiveDefaultWithoutError() = runTest {
        val resolution = DuskRouteConfigResolver(source = null, cache = null).refresh()

        assertEquals(DuskRouteConfigOrigin.DEFAULT, resolution.state.origin)
        assertNull(resolution.state.error)
    }

    @Test
    fun insecureH5FallbackIsRejected() = runTest {
        val insecure = """{"version":1,"fallback":{"type":"h5","url":"http://example.com"}}"""

        val resolution = DuskRouteConfigResolver(
            source = DuskRouteConfigSource { insecure },
            cache = null,
        ).refresh()

        assertEquals(DuskRouteConfigOrigin.DEFAULT, resolution.state.origin)
        assertNotNull(resolution.state.error)
    }

    private fun configJson(version: Int, host: String): String = """
        {
          "version": $version,
          "routes": [
            {"id": "article", "h5Hosts": ["$host"]}
          ],
          "fallback": {"type": "home"}
        }
    """.trimIndent()

    private companion object {
        const val CACHE_KEY = "dusk.navigation.route_config"
    }
}
