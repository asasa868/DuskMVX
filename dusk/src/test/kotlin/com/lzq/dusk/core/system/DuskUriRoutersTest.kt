/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: URI 路由注册表行为测试
 *
 * 覆盖注册顺序、短路、注销、重复注册幂等、空表与异常路由隔离。
 */
package com.lzq.dusk.core.system

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DuskUriRoutersTest {
    @Before
    fun setUp() {
        DuskUriRouters.reset()
    }

    @After
    fun tearDown() {
        DuskUriRouters.reset()
    }

    @Test
    fun emptyRegistryReturnsFalse() {
        assertFalse(DuskUriRouters.route("dusk://article/1"))
    }

    @Test
    fun routesInRegistrationOrderAndShortCircuits() {
        val calls = mutableListOf<String>()
        val first = DuskUriRouter { uri -> calls += "first:$uri"; false }
        val second = DuskUriRouter { uri -> calls += "second:$uri"; true }
        val third = DuskUriRouter { uri -> calls += "third:$uri"; true }

        DuskUriRouters.register(first)
        DuskUriRouters.register(second)
        DuskUriRouters.register(third)

        assertTrue(DuskUriRouters.route("dusk://article/42"))
        assertEquals(listOf("first:dusk://article/42", "second:dusk://article/42"), calls)
    }

    @Test
    fun unregisterStopsRouting() {
        val router = DuskUriRouter { true }
        DuskUriRouters.register(router)
        assertTrue(DuskUriRouters.route("dusk://article/1"))

        DuskUriRouters.unregister(router)

        assertFalse(DuskUriRouters.route("dusk://article/1"))
    }

    @Test
    fun duplicateRegistrationIsIdempotent() {
        var calls = 0
        val router = DuskUriRouter { calls += 1; false }

        DuskUriRouters.register(router)
        DuskUriRouters.register(router)
        DuskUriRouters.route("dusk://article/1")

        assertEquals("同一实例重复注册只应执行一次", 1, calls)
    }

    @Test
    fun throwingRouterIsSkippedAndLaterRouterStillRuns() {
        val broken = DuskUriRouter { throw IllegalStateException("路由失效") }
        val fallback = DuskUriRouter { true }
        DuskUriRouters.register(broken)
        DuskUriRouters.register(fallback)

        assertTrue(DuskUriRouters.route("dusk://article/1"))
    }

    @Test
    fun unregisterUnknownRouterIsNoOp() {
        DuskUriRouters.unregister(DuskUriRouter { false })

        assertFalse(DuskUriRouters.route("dusk://article/1"))
    }
}
