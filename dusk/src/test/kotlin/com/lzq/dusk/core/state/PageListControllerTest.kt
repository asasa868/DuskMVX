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
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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

    @Test
    fun closingTwiceCancelsOnlyOwnedWorkInSharedScope() = runTest(dispatcher) {
        val host = CoroutineScope(Job() + dispatcher)
        val unrelated = host.launch { awaitCancellation() }
        val gate = CompletableDeferred<Unit>()
        val first = PageListController<Int>(1, dispatchers, host) { _, _ -> awaitCancellation() }
        val second = PageListController(1, dispatchers, host) { page, _ ->
            gate.await()
            listOf(page)
        }
        val cancelled = checkNotNull(first.refresh())
        val running = checkNotNull(second.refresh())

        first.close()
        first.close()
        cancelled.join()

        assertTrue(cancelled.isCancelled)
        assertFalse(first.state.value.isRefreshing)
        assertNull(first.state.value.error)
        assertNull(first.refresh())
        assertTrue(host.isActive)
        assertTrue(unrelated.isActive)
        assertTrue(running.isActive)
        gate.complete(Unit)
        running.join()
        checkNotNull(second.loadMore()).join()
        assertEquals(listOf(1, 2), second.state.value.items)
        second.close()
        assertTrue(host.isActive)
        host.cancel()
    }

    @Test
    fun cancellingHostStopsAppendAndKeepsLastPage() = runTest(dispatcher) {
        val host = CoroutineScope(Job() + dispatcher)
        val controller = PageListController(1, dispatchers, host) { page, _ ->
            if (page > 1) awaitCancellation()
            listOf(page)
        }
        checkNotNull(controller.refresh()).join()
        val previous = controller.state.value
        val append = checkNotNull(controller.loadMore())
        assertTrue(controller.state.value.isLoadingMore)

        host.cancel()
        append.join()

        assertTrue(append.isCancelled)
        assertEquals(previous, controller.state.value)
        assertNull(controller.loadMore())
        assertNull(controller.refresh())
        controller.close()
    }

    @Test
    fun cancellationBeforeDispatchReleasesRefreshAndAppend() = runTest {
        val requested = mutableListOf<Int>()
        val controller = PageListController(1, TestDispatchers(StandardTestDispatcher(testScheduler))) { page, _ ->
            requested += page
            listOf(page)
        }
        val refresh = checkNotNull(controller.refresh())
        assertTrue(controller.state.value.isRefreshing)
        refresh.cancel()
        refresh.join()
        assertEquals(PageListState<Int>(), controller.state.value)
        assertTrue(requested.isEmpty())

        checkNotNull(controller.refresh()).join()
        val previous = controller.state.value
        val append = checkNotNull(controller.loadMore())
        assertTrue(controller.state.value.isLoadingMore)
        append.cancel()
        append.join()
        assertEquals(previous, controller.state.value)
        assertEquals(listOf(1), requested)

        checkNotNull(controller.loadMore()).join()
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf(1, 2), controller.state.value.items)
        controller.close()
    }

    @Test
    fun throwingDispatcherReleasesBusyStateForNextRequest() = runTest(dispatcher) {
        var reject = true
        val rejecting = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                if (reject) error("调度失败")
                block.run()
            }
        }
        val host = CoroutineScope(Job() + rejecting)
        val requested = mutableListOf<Int>()
        val controller = PageListController(1, dispatchers, host) { page, _ ->
            requested += page
            listOf(page)
        }

        for (page in 1..2) {
            reject = true
            val failure = runCatching {
                if (page == 1) controller.refresh() else controller.loadMore()
            }.exceptionOrNull()
            assertEquals("调度失败", failure?.message)
            assertEquals("调度失败", controller.state.value.error?.message)
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.isLoadingMore)
            assertEquals(page - 1, requested.size)
            assertTrue(host.isActive)

            reject = false
            checkNotNull(controller.retry()).join()
            assertNull(controller.state.value.error)
            assertEquals(page, controller.state.value.page)
        }
        assertEquals(listOf(1, 2), requested)
        controller.close()
        host.cancel()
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
