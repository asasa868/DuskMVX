/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 13:50
 * @version 2.11.0
 * @description: 能力重置登记表行为测试
 *
 * 验证登记顺序、重复登记替换、移除、重置后清空、异常隔离与重置期间重新登记的归属；
 * 使用局部键，不依赖相机与媒体运行时。
 */
package com.lzq.dusk.core.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class DuskCapabilityResetRegistryTest {
    @Before
    fun setUp() {
        DuskCapabilityResetRegistry.resetAll()
    }

    @Test
    fun registerRunsEachActionOnceInOrderAndClearsEntries() {
        val calls = mutableListOf<String>()
        val first = Any()
        val second = Any()
        DuskCapabilityResetRegistry.register(first) { calls += "first" }
        DuskCapabilityResetRegistry.register(second) { calls += "second" }
        assertEquals(2, DuskCapabilityResetRegistry.size)

        DuskCapabilityResetRegistry.resetAll()

        assertEquals(listOf("first", "second"), calls)
        assertEquals("重置后登记项必须清空", 0, DuskCapabilityResetRegistry.size)

        DuskCapabilityResetRegistry.resetAll()
        assertEquals("登记项清空后再次重置不再调用动作", listOf("first", "second"), calls)
    }

    @Test
    fun duplicateRegistrationReplacesActionWithoutAddingEntry() {
        val key = Any()
        var firstCalls = 0
        var secondCalls = 0
        DuskCapabilityResetRegistry.register(key) { firstCalls += 1 }
        DuskCapabilityResetRegistry.register(key) { secondCalls += 1 }
        assertEquals("同一键重复登记不得叠加条目", 1, DuskCapabilityResetRegistry.size)

        DuskCapabilityResetRegistry.resetAll()

        assertEquals(0, firstCalls)
        assertEquals("重复登记后只调用最后一次登记的动作", 1, secondCalls)
    }

    @Test
    fun unregisterRemovesEntryAndUnknownKeyIsIgnored() {
        val key = Any()
        var calls = 0
        DuskCapabilityResetRegistry.register(key) { calls += 1 }
        DuskCapabilityResetRegistry.unregister(key)
        DuskCapabilityResetRegistry.unregister(Any())

        assertEquals(0, DuskCapabilityResetRegistry.size)

        DuskCapabilityResetRegistry.resetAll()
        assertEquals(0, calls)
    }

    @Test
    fun resetWithoutEntriesIsNoOp() {
        assertEquals(0, DuskCapabilityResetRegistry.size)

        DuskCapabilityResetRegistry.resetAll()

        assertEquals(0, DuskCapabilityResetRegistry.size)
    }

    @Test
    fun failureDoesNotStopRemainingActionsAndFirstErrorIsRethrown() {
        val firstError = IllegalStateException("第一个动作失败")
        val secondError = IllegalArgumentException("第二个动作失败")
        val calls = mutableListOf<String>()
        DuskCapabilityResetRegistry.register(Any()) {
            calls += "failed-first"
            throw firstError
        }
        DuskCapabilityResetRegistry.register(Any()) {
            calls += "failed-second"
            throw secondError
        }
        DuskCapabilityResetRegistry.register(Any()) { calls += "after" }

        val thrown = runCatching { DuskCapabilityResetRegistry.resetAll() }.exceptionOrNull()

        assertSame("必须抛出首个异常", firstError, thrown)
        assertEquals("后续异常作为被抑制异常附上", listOf(secondError), thrown?.suppressed?.toList())
        assertEquals("单个动作失败不得阻断其余动作", listOf("failed-first", "failed-second", "after"), calls)
        assertEquals("失败后登记项同样清空", 0, DuskCapabilityResetRegistry.size)
    }

    @Test
    fun actionRegisteredDuringResetSurvivesToNextReset() {
        val lateCalls = mutableListOf<String>()
        val lateKey = Any()
        DuskCapabilityResetRegistry.register(Any()) {
            DuskCapabilityResetRegistry.register(lateKey) { lateCalls += "late" }
        }

        DuskCapabilityResetRegistry.resetAll()

        assertEquals("本次重置不得调用重置期间新登记的动作", 0, lateCalls.size)
        assertEquals(1, DuskCapabilityResetRegistry.size)
        DuskCapabilityResetRegistry.resetAll()
        assertEquals(listOf("late"), lateCalls)
        assertEquals(0, DuskCapabilityResetRegistry.size)
    }
}
