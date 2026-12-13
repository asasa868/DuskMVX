/**
 * @projectName com.example.duskmvx.hiltdemo
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 注入集合消费逻辑的单元测试
 */
package com.example.duskmvx.hiltdemo

import org.junit.Assert.assertEquals
import org.junit.Test

/** 验证汇总器对注入 Set 的排序与广播语义（Hilt 装配本身由编译期 Dagger 校验）。 */
class AnalyticsRegistryTest {
    @Test
    fun `按渠道名排序`() {
        val registry = AnalyticsRegistry(setOf(FakeSink("zeta"), FakeSink("alpha")))

        assertEquals(listOf("alpha", "zeta"), registry.sinkNames)
    }

    @Test
    fun `事件广播到全部渠道`() {
        val first = FakeSink("a")
        val second = FakeSink("b")
        val registry = AnalyticsRegistry(setOf(first, second))

        registry.track("open")

        assertEquals(listOf("open"), first.events)
        assertEquals(listOf("open"), second.events)
    }

    private class FakeSink(override val name: String) : AnalyticsSink {
        val events = mutableListOf<String>()

        override fun track(event: String) {
            events += event
        }
    }
}
