/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.12.0
 * @description: 返回栈与结果回传测试
 *
 * 覆盖压栈、替换、弹出、回退、清栈的边界，以及结果投递、单次消费、旧条目丢弃与重建隔离。
 */
package com.lzq.dusk.navigation

import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavResultStore
import com.lzq.dusk.navigation.guard.DuskNavGuard
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.guard.DuskNavGuardResult
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable
data object TestHome : DuskRoute

@Serializable
data class TestDetail(val id: String) : DuskRoute

@Serializable
data object TestOther : DuskRoute

@Serializable
data class TestPayload(val value: String)

@OptIn(ExperimentalCoroutinesApi::class)
class DuskNavControllerTest {
    private fun controller(vararg routes: DuskRoute, store: DuskNavResultStore = DuskNavResultStore()) =
        DuskNavController(NavBackStack(*routes), store)

    @Test
    fun navigateAppendsToStackAndCurrentFollowsTop() {
        val controller = controller(TestHome)

        controller.navigate(TestDetail("1"))

        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("1")), controller.stack)
        assertEquals(TestDetail("1"), controller.current)
    }

    @Test
    fun replacePushesWhenStackEmptyAndReplacesTopOtherwise() {
        val empty = controller()
        empty.replace(TestHome)
        assertEquals(listOf<DuskRoute>(TestHome), empty.stack)

        empty.navigate(TestDetail("1"))
        empty.replace(TestDetail("2"))
        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("2")), empty.stack)
    }

    @Test
    fun popReturnsFalseOnEmptyStackAndRemovesTopOtherwise() {
        val controller = controller()
        assertFalse(controller.pop())

        controller.reset(TestHome)
        controller.navigate(TestOther)
        assertTrue(controller.pop())
        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun popToKeepsTargetByDefault() {
        val controller = controller(TestHome)
        controller.navigate(TestDetail("1"))
        controller.navigate(TestOther)

        assertTrue(controller.popTo(TestDetail("1")))
        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("1")), controller.stack)
    }

    @Test
    fun popToInclusiveRemovesTarget() {
        val controller = controller(TestHome)
        controller.navigate(TestDetail("1"))
        controller.navigate(TestOther)

        assertTrue(controller.popTo(TestDetail("1"), inclusive = true))
        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun popToHandlesMissingTargetAndEmptyResult() {
        val controller = controller(TestHome, TestDetail("1"))

        assertFalse(controller.popTo(TestOther))
        assertFalse("根目的地不能被包含式回退清空", controller.popTo(TestHome, inclusive = true))
        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("1")), controller.stack)
    }

    @Test
    fun resetClearsStackAndInstallsRoot() {
        val controller = controller(TestHome, TestDetail("1"), TestOther)

        controller.reset(TestOther)

        assertEquals(listOf<DuskRoute>(TestOther), controller.stack)
    }

    @Test
    fun finishPublishesResultToPreviousDestination() = runTest {
        val controller = controller(TestHome)
        controller.navigate(TestDetail("1"))

        controller.finish(DuskRouteResult("saved", """{"value":"ok"}"""))

        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)
        val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }
        assertEquals(TestPayload("ok"), received)
    }

    @Test
    fun resultsAreDeliveredInOrderAndConsumedOnce() = runTest {
        val controller = controller(TestHome)
        controller.navigate(TestDetail("1"))
        controller.finish(DuskRouteResult("first", """{"value":"a"}"""))
        controller.navigate(TestDetail("2"))
        controller.finish(DuskRouteResult("second", """{"value":"b"}"""))

        val received = withTimeout(5_000) {
            controller.results(TestPayload.serializer()).take(2).toList()
        }
        assertEquals(listOf(TestPayload("a"), TestPayload("b")), received)
        val extra = withTimeoutOrNull(100) { controller.results(TestPayload.serializer()).first() }
        assertNull("结果消费后不得重复投递", extra)
    }

    @Test
    fun duplicateRouteInstancesDoNotShareResultMailbox() = runTest {
        val controller = controller(TestHome)
        controller.navigate(TestDetail("1"))
        val older = backgroundScope.async { controller.results(TestPayload.serializer()).toList() }
        runCurrent()

        controller.navigate(TestDetail("1"))
        controller.navigate(TestOther)
        controller.finish(DuskRouteResult("second", """{"value":"second"}"""))
        runCurrent()

        assertFalse("旧同值路由不得截走新条目的结果", older.isCompleted)
        val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }
        assertEquals(TestPayload("second"), received)
        assertFalse("旧条目仍在返回栈内，收集流应保持挂起", older.isCompleted)
        older.cancel()
    }

    @Test
    fun oldCollectorAfterPopDoesNotStealSameRouteResultForNewInstance() = runTest {
        val controller = controller(TestHome, TestDetail("1"))
        val oldCollector = backgroundScope.async { controller.results(TestPayload.serializer()).toList() }
        runCurrent()

        assertTrue(controller.pop())
        runCurrent()
        assertTrue("pop 后旧收集流应结束", oldCollector.isCompleted)
        assertTrue("pop 后未消费结果应丢弃", oldCollector.await().isEmpty())

        controller.navigate(TestDetail("1"))
        controller.navigate(TestOther)
        controller.finish(DuskRouteResult("new", """{"value":"new"}"""))
        val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }
        assertEquals(TestPayload("new"), received)
    }

    @Test
    fun popDropsPendingResultBeforeSameRouteIsPushedAgain() = runTest {
        val controller = controller(TestHome, TestDetail("1"), TestOther)
        controller.finish(DuskRouteResult("old", """{"value":"old"}"""))
        assertTrue(controller.pop())

        controller.navigate(TestDetail("1"))

        assertNull(withTimeoutOrNull(100) { controller.results(TestPayload.serializer()).first() })
    }

    @Test
    fun resetDropsPendingResultAndCompletesOldCollector() = runTest {
        val controller = controller(TestHome)
        val oldCollector = backgroundScope.async { controller.results(TestPayload.serializer()).toList() }
        runCurrent()

        controller.reset(TestHome)
        runCurrent()
        assertTrue("reset 后旧收集流应结束", oldCollector.isCompleted)

        controller.navigate(TestDetail("1"))
        controller.finish(DuskRouteResult("new", """{"value":"new"}"""))
        val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }

        assertEquals(TestPayload("new"), received)
        assertTrue("reset 前收集者不得截走新实例结果", oldCollector.await().isEmpty())
    }

    @Test
    fun replaceDropsPendingResultForRemovedTop() = runTest {
        val controller = controller(TestHome, TestDetail("1"), TestOther)
        controller.finish(DuskRouteResult("old", """{"value":"old"}"""))

        controller.replace(TestDetail("1"))

        assertNull(withTimeoutOrNull(100) { controller.results(TestPayload.serializer()).first() })
    }

    @Test
    fun closeDropsPendingResult() = runTest {
        val controller = controller(TestHome, TestDetail("1"))
        controller.finish(DuskRouteResult("pending", """{"value":"pending"}"""))

        controller.close()

        val collected = withTimeout(1_000) { controller.results(TestPayload.serializer()).toList() }
        assertTrue("关闭控制器后未消费结果不得再投递", collected.isEmpty())
    }

    @Test
    fun closeCompletesWaitingCollector() = runTest {
        val controller = controller(TestHome, TestDetail("1"))
        val waiting = backgroundScope.async { controller.results(TestPayload.serializer()).toList() }
        runCurrent()

        controller.close()
        runCurrent()

        assertTrue("关闭控制器后等待中的收集流应结束", waiting.isCompleted)
        assertTrue(waiting.await().isEmpty())
    }

    @Test
    fun recreatedControllerDoesNotDeliverOldResults() = runTest {
        val store = DuskNavResultStore()
        val origin = DuskNavController(NavBackStack<DuskRoute>(TestHome), store)
        origin.navigate(TestDetail("1"))
        origin.finish(DuskRouteResult("old", """{"value":"old"}"""))

        val restored = DuskNavController(NavBackStack<DuskRoute>(TestHome), store)
        assertNull(withTimeoutOrNull(100) { restored.results(TestPayload.serializer()).first() })

        restored.navigate(TestDetail("1"))
        restored.finish(DuskRouteResult("new", """{"value":"new"}"""))
        val received = withTimeout(5_000) { restored.results(TestPayload.serializer()).first() }

        assertEquals(TestPayload("new"), received)
    }

    @Test
    fun finishWithoutPreviousDestinationHasNoEffect() = runTest {
        val controller = controller(TestHome)

        controller.finish(DuskRouteResult("ignored", """{"value":"x"}"""))

        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)
        assertNull(withTimeoutOrNull(100) { controller.results(TestPayload.serializer()).first() })
    }

    @Test
    fun concurrentGuardedNavigationsRunSeriallyAndKeepSubmissionOrder() = runTest {
        val firstGate = CompletableDeferred<Unit>()
        val entered = mutableListOf<String>()
        val fromSeen = mutableMapOf<String, String?>()
        val guard = object : DuskNavGuard {
            override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult {
                val id = (target as TestDetail).id
                entered += id
                if (id == "1") firstGate.await()
                fromSeen[id] = (from as? TestDetail)?.id ?: "home"
                return DuskNavGuardResult.Proceed
            }
        }
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome),
            guardChain = DuskNavGuardChain(listOf(guard)),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        controller.navigate(TestDetail("2"))
        runCurrent()

        assertEquals("前一个守卫未完成时后一个导航不得开始", listOf("1"), entered)
        firstGate.complete(Unit)
        runCurrent()

        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("1"), TestDetail("2")), controller.stack)
        assertEquals(listOf("1", "2"), entered)
        assertEquals("首次导航应看到初始栈顶", "home", fromSeen["1"])
        assertEquals("串行化后第二次导航应看到第一次入栈结果", "1", fromSeen["2"])
    }

    @Test
    fun stackMutationDuringGuardDiscardsLateResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome, TestOther),
            guardChain = DuskNavGuardChain(listOf(suspendingGuard(gate))),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        assertTrue("守卫挂起期间允许 pop", controller.pop())
        gate.complete(Unit)
        runCurrent()

        assertEquals("pop 后迟到的守卫结果不得写回", listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun resetDuringGuardDiscardsLateResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome, TestOther),
            guardChain = DuskNavGuardChain(listOf(suspendingGuard(gate))),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        controller.reset(TestOther)
        gate.complete(Unit)
        runCurrent()

        assertEquals("reset 后迟到的守卫结果不得写回", listOf<DuskRoute>(TestOther), controller.stack)
    }

    @Test
    fun finishDuringGuardDiscardsLateResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome, TestOther),
            guardChain = DuskNavGuardChain(listOf(suspendingGuard(gate))),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        controller.finish(DuskRouteResult("done", null))
        gate.complete(Unit)
        runCurrent()

        assertEquals("finish 后迟到的守卫结果不得写回", listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun closeCancelsPendingGuardAndIgnoresFurtherGuardedNavigation() = runTest {
        val gate = CompletableDeferred<Unit>()
        var cancelled = false
        val guard = object : DuskNavGuard {
            override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult {
                try {
                    gate.await()
                } catch (cancellation: CancellationException) {
                    cancelled = true
                    throw cancellation
                }
                return DuskNavGuardResult.Proceed
            }
        }
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome),
            guardChain = DuskNavGuardChain(listOf(guard)),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        controller.close()
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertTrue("关闭控制器必须取消在途守卫协程", cancelled)
        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)

        controller.navigate(TestDetail("2"))
        runCurrent()
        assertEquals("关闭后的守卫导航不得再修改返回栈", listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun cancelPendingNavigationsDropsInFlightAndAllowsFutureNavigation() = runTest {
        val gate = CompletableDeferred<Unit>()
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome),
            guardChain = DuskNavGuardChain(listOf(suspendingGuard(gate))),
            providedScope = backgroundScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        controller.cancelPendingNavigations()
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)

        controller.navigate(TestDetail("2"))
        runCurrent()
        assertEquals(listOf<DuskRoute>(TestHome, TestDetail("2")), controller.stack)
    }

    @Test
    fun cancellingProvidedScopeCancelsPendingGuard() = runTest {
        val gate = CompletableDeferred<Unit>()
        val parentJob = SupervisorJob()
        val externalScope = CoroutineScope(parentJob + StandardTestDispatcher(testScheduler))
        val controller = DuskNavController(
            NavBackStack<DuskRoute>(TestHome),
            guardChain = DuskNavGuardChain(listOf(suspendingGuard(gate))),
            providedScope = externalScope,
        )

        controller.navigate(TestDetail("1"))
        runCurrent()
        parentJob.cancel()
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals("宿主作用域取消后迟到守卫不得写栈", listOf<DuskRoute>(TestHome), controller.stack)
    }

    @Test
    fun resultDecodeFailureIsReportedSkippedAndStreamContinues() = runTest {
        val errors = mutableListOf<Pair<String, Throwable>>()
        DuskNavigationRuntime.install(
            DuskNavigationOptions(
                onDecodeError = { payload, error ->
                    errors += payload to error
                    null
                },
            ),
            null,
        )
        try {
            val controller = controller(TestHome)
            controller.navigate(TestDetail("1"))
            controller.finish(DuskRouteResult("bad", "not-json"))
            controller.navigate(TestDetail("2"))
            controller.finish(DuskRouteResult("good", """{"value":"ok"}"""))

            val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }

            assertEquals(TestPayload("ok"), received)
            assertEquals("坏载荷必须消费一次并上报明确失败", listOf("not-json"), errors.map { it.first })
            assertTrue(errors.single().second is IllegalArgumentException)
        } finally {
            DuskNavigationRuntime.reset()
        }
    }

    @Test
    fun throwingDecodeErrorCallbackDoesNotTerminateResultStream() = runTest {
        DuskNavigationRuntime.install(
            DuskNavigationOptions(onDecodeError = { _, _ -> throw IllegalStateException("宿主回调异常") }),
            null,
        )
        try {
            val controller = controller(TestHome)
            controller.navigate(TestDetail("1"))
            controller.finish(DuskRouteResult("bad", "not-json"))
            controller.navigate(TestDetail("2"))
            controller.finish(DuskRouteResult("good", """{"value":"ok"}"""))

            val received = withTimeout(5_000) { controller.results(TestPayload.serializer()).first() }

            assertEquals("宿主回调抛错时坏载荷仍被跳过", TestPayload("ok"), received)
        } finally {
            DuskNavigationRuntime.reset()
        }
    }

    private fun suspendingGuard(gate: CompletableDeferred<Unit>) = object : DuskNavGuard {
        override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult {
            gate.await()
            return DuskNavGuardResult.Proceed
        }
    }
}
