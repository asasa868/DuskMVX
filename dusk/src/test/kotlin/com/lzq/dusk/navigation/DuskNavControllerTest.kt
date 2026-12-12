/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 返回栈与结果回传测试
 *
 * 覆盖压栈、替换、弹出、回退、清栈的边界，以及结果投递、单次消费与 SavedState 重建后的可读性。
 */
package com.lzq.dusk.navigation

import androidx.compose.runtime.saveable.SaverScope
import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavResultStore
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.navigation.route.DuskRouteResult
import com.lzq.dusk.navigation.route.routeKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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
    fun finishWithoutPreviousDestinationHasNoEffect() = runTest {
        val controller = controller(TestHome)

        controller.finish(DuskRouteResult("ignored", """{"value":"x"}"""))

        assertEquals(listOf<DuskRoute>(TestHome), controller.stack)
        assertNull(withTimeoutOrNull(100) { controller.results(TestPayload.serializer()).first() })
    }

    @Test
    fun resultsRemainReadableAfterSavedStateRecreation() = runTest {
        val stack = NavBackStack<DuskRoute>(TestHome)
        val store = DuskNavResultStore()
        val origin = DuskNavController(stack, store)
        origin.navigate(TestDetail("1"))
        origin.finish(DuskRouteResult("saved", """{"value":"restored"}"""))

        // 模拟进程重建：只保留返回栈与结果快照，控制器实例重新创建。
        val restored = DuskNavController(stack, DuskNavResultStore(store.snapshot()))

        val received = withTimeout(5_000) { restored.results(TestPayload.serializer()).first() }
        assertEquals(TestPayload("restored"), received)
    }

    @Test
    fun saverRoundTripKeepsPendingResults() = runTest {
        val store = DuskNavResultStore()
        store.publish(TestHome.routeKey(), DuskRouteResult("k", """{"value":"saved"}"""))
        store.publish(TestHome.routeKey(), DuskRouteResult("empty", null))
        val scope = SaverScope { true }

        val saved = with(DuskNavResultStore.Saver) { with(scope) { save(store) } }
        val restored = with(DuskNavResultStore.Saver) { restore(saved!!) }

        val queue = restored!!.snapshot().getValue(TestHome.routeKey())
        assertEquals(2, queue.size)
        assertEquals("k", queue[0].key)
        assertEquals("""{"value":"saved"}""", queue[0].payload)
        assertNull(queue[1].payload)
    }
}
