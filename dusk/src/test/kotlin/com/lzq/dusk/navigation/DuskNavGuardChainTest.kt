/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 守卫链测试
 *
 * 覆盖顺序放行、取消、重定向重入、重定向上限与守卫异常按取消处理的可观测事件。
 */
package com.lzq.dusk.navigation

import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.guard.DuskNavGuard
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.guard.DuskNavGuardResult
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
data object GuardHome : DuskRoute

@Serializable
data class GuardDetail(val id: String) : DuskRoute

@Serializable
data object GuardOther : DuskRoute

class DuskNavGuardChainTest {
    @Test
    fun proceedsThroughGuardsInOrder() = runTest {
        val visited = mutableListOf<String>()
        val chain = DuskNavGuardChain(
            listOf(
                guard { target, _ -> visited += "a:${(target as GuardDetail).id}"; DuskNavGuardResult.Proceed },
                guard { target, from ->
                    visited += "b:${from === GuardHome}:${(target as GuardDetail).id}"
                    DuskNavGuardResult.Proceed
                },
            ),
        )

        val resolved = chain.resolve(GuardDetail("1"), GuardHome)

        assertEquals(GuardDetail("1"), resolved)
        assertEquals(listOf("a:1", "b:true:1"), visited)
    }

    @Test
    fun cancelStopsChainWithoutResolving() = runTest {
        val visited = mutableListOf<String>()
        val chain = DuskNavGuardChain(
            listOf(
                guard { _, _ -> visited += "first"; DuskNavGuardResult.Cancel },
                guard { _, _ -> visited += "second"; DuskNavGuardResult.Proceed },
            ),
        )

        assertNull(chain.resolve(GuardDetail("1"), GuardHome))
        assertEquals(listOf("first"), visited)
    }

    @Test
    fun redirectRestartsChainWithNewTarget() = runTest {
        val visited = mutableListOf<String>()
        val chain = DuskNavGuardChain(
            listOf(
                guard { target, _ ->
                    visited += "guard:${(target as? GuardDetail)?.id ?: "other"}"
                    if (target is GuardDetail) DuskNavGuardResult.Redirect(GuardOther) else DuskNavGuardResult.Proceed
                },
            ),
        )

        val resolved = chain.resolve(GuardDetail("1"), GuardHome)

        assertEquals(GuardOther, resolved)
        assertEquals(listOf("guard:1", "guard:other"), visited)
    }

    @Test
    fun redirectBeyondLimitCancelsAndEmitsEvent() = runTest {
        val events = mutableListOf<DuskNavEvent>()
        val chain = DuskNavGuardChain(
            guards = listOf(guard { _, _ -> DuskNavGuardResult.Redirect(GuardOther) }),
            maxRedirects = 2,
            onEvent = { events += it },
        )

        assertNull(chain.resolve(GuardDetail("1"), GuardHome))
        val event = events.single() as DuskNavEvent.RedirectLimitExceeded
        assertEquals(2, event.limit)
    }

    @Test
    fun guardExceptionCancelsAndEmitsEvent() = runTest {
        val failure = IllegalStateException("boom")
        val events = mutableListOf<DuskNavEvent>()
        val chain = DuskNavGuardChain(
            guards = listOf(guard { _, _ -> throw failure }),
            onEvent = { events += it },
        )

        assertNull(chain.resolve(GuardDetail("1"), GuardHome))
        val event = events.single() as DuskNavEvent.GuardFailed
        assertEquals(failure, event.cause)
        assertEquals(GuardDetail("1"), event.target)
    }

    @Test
    fun cancellationIsRethrownInsteadOfSwallowed() = runTest {
        val chain = DuskNavGuardChain(guards = listOf(guard { _, _ -> throw CancellationException("stop") }))

        val result = runCatching { chain.resolve(GuardDetail("1"), GuardHome) }

        assertTrue(result.exceptionOrNull() is CancellationException)
    }

    @Test
    fun emptyChainResolvesImmediately() = runTest {
        val chain = DuskNavGuardChain()

        assertTrue(chain.isEmpty)
        assertEquals(GuardDetail("1"), chain.resolve(GuardDetail("1"), null))
    }

    private fun guard(block: suspend (DuskRoute, DuskRoute?) -> DuskNavGuardResult) = object : DuskNavGuard {
        override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult = block(target, from)
    }
}
