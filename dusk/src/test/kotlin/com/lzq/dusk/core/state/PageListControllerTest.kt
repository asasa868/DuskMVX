/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:05
 * @version 2.0.0
 * @description: 分页控制器测试
 *
 * 覆盖刷新、加载更多、并发防重入、失败恢复与取消穿透。
 */
package com.lzq.dusk.core.state

import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.core.state.PageListController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PageListControllerTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = TestDispatchers(dispatcher)

    @Test
    fun refreshReplacesItemsAndLoadMoreAppends() = runTest(dispatcher) {
        val firstPage = (1..PAGE_SIZE).map { "a$it" }
        val controller = PageListController(
            pageSize = PAGE_SIZE,
            dispatchers = dispatchers,
            loader = { page, _ -> if (page == 1) firstPage else listOf("b1") },
        )

        controller.refresh()?.join()

        assertEquals(PAGE_SIZE, controller.state.value.items.size)
        assertEquals(1, controller.state.value.page)
        assertTrue(controller.state.value.hasMore)
        assertFalse(controller.state.value.isRefreshing)

        controller.loadMore()?.join()

        assertEquals(PAGE_SIZE + 1, controller.state.value.items.size)
        assertEquals(2, controller.state.value.page)
        assertFalse(controller.state.value.hasMore)
        controller.close()
    }

    @Test
    fun restoreIsAtomicRetriesAndContinuesAtSavedCursor() = runTest(dispatcher) {
        var fail = true
        val controller = PageListController(1, dispatchers) { page, _ ->
            if (page == 2 && fail) error("离线")
            listOf(page)
        }
        controller.restoreThrough(3)?.join()
        assertTrue(controller.state.value.items.isEmpty())
        assertNotNull(controller.state.value.error)
        fail = false
        controller.retry()?.join()
        assertEquals(listOf(1, 2, 3), controller.state.value.items)
        assertNull(controller.restoreThrough(2))
        controller.loadMore()?.join()
        assertEquals(4, controller.state.value.page)
        controller.close()
    }

    @Test
    fun restoreBoundsCursorAndStopsAtShortPage() = runTest(dispatcher) {
        for (cursor in listOf(-1, 0, 3, Int.MAX_VALUE)) {
            val controller = PageListController(1, dispatchers) { page, _ ->
                if (page == 1) listOf(page) else emptyList()
            }
            controller.restoreThrough(cursor)?.join()
            assertEquals(if (cursor == 3) 2 else 1, controller.state.value.page)
            controller.close()
        }
    }

    @Test
    fun concurrentTriggersAreIgnoredWhileBusy() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val controller = PageListController<String>(
            pageSize = PAGE_SIZE,
            dispatchers = dispatchers,
            loader = { _, _ ->
                gate.await()
                listOf("only")
            },
        )

        val first = controller.refresh()
        assertNotNull(first)
        assertNull(controller.refresh())
        assertEquals(PluginBusyState.REFRESHING, controller.state.value.let {
            if (it.isRefreshing) PluginBusyState.REFRESHING else PluginBusyState.IDLE
        })

        gate.complete(Unit)
        first?.join()
        assertFalse(controller.state.value.isRefreshing)
        controller.close()
    }

    @Test
    fun loadMoreRequiresExistingPage() = runTest(dispatcher) {
        val controller = PageListController<String>(pageSize = PAGE_SIZE, dispatchers = dispatchers) { _, _ ->
            listOf("x")
        }

        assertNull(controller.loadMore())
        controller.close()
    }

    @Test
    fun failureIsRecordedAndRetryRecovers() = runTest(dispatcher) {
        var attempts = 0
        val controller = PageListController<String>(pageSize = PAGE_SIZE, dispatchers = dispatchers) { _, _ ->
            attempts += 1
            if (attempts == 1) throw IllegalStateException("网络失败")
            listOf("ok")
        }

        controller.refresh()?.join()
        assertEquals("网络失败", controller.state.value.error?.message)
        assertTrue(controller.state.value.items.isEmpty())
        assertFalse(controller.state.value.isRefreshing)

        controller.retry()?.join()
        assertNull(controller.state.value.error)
        assertEquals(listOf("ok"), controller.state.value.items)
        controller.close()
    }

    /** 并发状态标记，避免测试里写复杂的条件表达式。 */
    private enum class PluginBusyState { IDLE, REFRESHING }

    /** 测试用调度器集合。 */
    private class TestDispatchers(private val dispatcher: CoroutineDispatcher) : DuskDispatchers {
        override val main: CoroutineDispatcher get() = dispatcher
        override val mainImmediate: CoroutineDispatcher get() = dispatcher
        override val io: CoroutineDispatcher get() = dispatcher
        override val default: CoroutineDispatcher get() = dispatcher
    }

    private companion object {
        /** 每页条数。 */
        const val PAGE_SIZE = 20
    }
}
