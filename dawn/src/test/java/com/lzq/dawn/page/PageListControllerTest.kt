/**
 * @projectName com.lzq.dawn.page
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:22
 * @version 1.6.0
 * @description: 分页列表控制器单元测试套件
 *
 * 在主线程标准测试调度器与模拟运行环境下覆盖页码与游标正常流转、条目去重及全部十项负向边界；
 * 验证线程约束、宿主取消隔离、错误保留重试不跳页、最新获胜代次守卫与显式关闭安全性。
 */
package com.lzq.dawn.page

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 覆盖分页列表控制器的页码与游标模式、防重、取消、竞态与生命周期清理边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PageListControllerTest {
    private val dispatcher = StandardTestDispatcher()
    private val parents = mutableListOf<CompletableJob>()
    private val uncaught = mutableListOf<Throwable>()

    @Before fun installMain() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun releaseOwnedScopes() {
        parents.forEach { it.cancel() }
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
        assertTrue("不应存在未捕获协程异常：$uncaught", uncaught.isEmpty())
    }

    @Test fun indexedModeLoadsFirstPageAppendsNextAndStopsAtEnd() = runTest(dispatcher) {
        val requestedPages = mutableListOf<Int>()
        val controller = PageListController.indexed(scope()) { page ->
            requestedPages += page
            when (page) {
                0 -> PageResult(items = listOf("第零页一", "第零页二"), nextKey = 1, endReached = false)
                1 -> PageResult(items = listOf("第一页一"), nextKey = 2, endReached = true)
                else -> error("不应请求超出末页的页码：$page")
            }
        }

        val initial = controller.state.value
        assertFalse(initial.hasLoaded)
        assertFalse(initial.isEmpty)
        assertFalse(initial.canLoadMore)
        assertEquals(PageLoadStatus.Idle, initial.refreshStatus)

        val firstHandle = controller.refresh()
        assertTrue(firstHandle.accepted)
        assertTrue(controller.state.value.isRefreshing)
        runCurrent()

        val afterFirst = controller.state.value
        assertTrue(afterFirst.hasLoaded)
        assertFalse(afterFirst.isEmpty)
        assertFalse(afterFirst.endReached)
        assertTrue(afterFirst.canLoadMore)
        assertEquals(listOf("第零页一", "第零页二"), afterFirst.items)
        assertEquals(1, afterFirst.nextKey)

        val secondHandle = controller.loadMore()
        assertTrue(secondHandle.accepted)
        runCurrent()

        val afterSecond = controller.state.value
        assertEquals(listOf(0, 1), requestedPages)
        assertEquals(listOf("第零页一", "第零页二", "第一页一"), afterSecond.items)
        assertTrue(afterSecond.endReached)
        assertFalse(afterSecond.canLoadMore)
        assertEquals(PageLoadStatus.Idle, afterSecond.appendStatus)
    }

    @Test fun indexedModeRespectsCustomStartPageOne() = runTest(dispatcher) {
        val requestedPages = mutableListOf<Int>()
        val controller = PageListController.indexed(scope(), startPage = 1) { page ->
            requestedPages += page
            PageResult(
                items = listOf("文章$page"),
                nextKey = page + 1,
                endReached = page >= 2,
            )
        }

        controller.refresh()
        runCurrent()
        controller.loadMore()
        runCurrent()

        assertEquals(listOf(1, 2), requestedPages)
        assertEquals(listOf("文章1", "文章2"), controller.state.value.items)
        assertTrue(controller.state.value.endReached)
    }

    @Test fun emptyFirstPageMarksHasLoadedAndIsEmptyWithoutAllowingLoadMore() = runTest(dispatcher) {
        val controller = PageListController.indexed<String>(scope()) {
            PageResult(items = emptyList(), nextKey = null, endReached = true)
        }

        controller.refresh()
        runCurrent()

        val current = controller.state.value
        assertTrue(current.hasLoaded)
        assertTrue(current.isEmpty)
        assertTrue(current.endReached)
        assertFalse(current.canLoadMore)
        assertTrue(current.items.isEmpty())
    }

    @Test fun cursorModeSupportsNullInitialAndEndsWhenNextCursorIsNullOrEndReached() = runTest(dispatcher) {
        val cursors = mutableListOf<String?>()
        val controller = PageListController.cursor<String, String>(scope()) { cursor ->
            cursors += cursor
            when (cursor) {
                null -> PageResult(items = listOf("甲"), nextKey = "游标二")
                "游标二" -> PageResult(items = listOf("乙"), nextKey = null)
                else -> error("未知游标：$cursor")
            }
        }

        controller.refresh()
        runCurrent()
        assertTrue(controller.state.value.canLoadMore)
        assertEquals("游标二", controller.state.value.nextKey)

        controller.loadMore()
        runCurrent()

        assertEquals(listOf(null, "游标二"), cursors)
        assertEquals(listOf("甲", "乙"), controller.state.value.items)
        assertNull(controller.state.value.nextKey)
        assertTrue(controller.state.value.endReached)
        assertFalse(controller.state.value.canLoadMore)

        val explicitEndController = PageListController.cursor(
            scope(),
            initialCursor = "起点",
        ) { cursor ->
            assertEquals("起点", cursor)
            PageResult(items = listOf("唯一页"), nextKey = "残余游标", endReached = true)
        }
        explicitEndController.refresh()
        runCurrent()
        assertTrue(explicitEndController.state.value.endReached)
        assertFalse(explicitEndController.state.value.canLoadMore)
        assertFalse(explicitEndController.loadMore().accepted)
    }

    @Test fun itemKeyDeduplicatesWithinAndAcrossPagesPreservingFirstOccurrence() = runTest(dispatcher) {
        data class ArticleRow(val id: Int, val title: String)

        val dedupController = PageListController.indexed(
            parentScope = scope(),
            itemKey = { it.id },
        ) { page ->
            when (page) {
                0 -> PageResult(
                    items = listOf(ArticleRow(1, "首版一"), ArticleRow(1, "重复一"), ArticleRow(2, "首版二")),
                    nextKey = 1,
                    endReached = false,
                )
                else -> PageResult(
                    items = listOf(ArticleRow(2, "覆盖二"), ArticleRow(3, "新增三")),
                    nextKey = 2,
                    endReached = true,
                )
            }
        }

        dedupController.refresh()
        runCurrent()
        dedupController.loadMore()
        runCurrent()

        assertEquals(
            listOf(ArticleRow(1, "首版一"), ArticleRow(2, "首版二"), ArticleRow(3, "新增三")),
            dedupController.state.value.items,
        )

        val rawController = PageListController.indexed(scope()) { page ->
            if (page == 0) {
                PageResult(listOf(ArticleRow(1, "甲"), ArticleRow(1, "乙")), nextKey = 1, endReached = false)
            } else {
                PageResult(listOf(ArticleRow(1, "丙")), nextKey = 2, endReached = true)
            }
        }
        rawController.refresh()
        runCurrent()
        rawController.loadMore()
        runCurrent()
        assertEquals(3, rawController.state.value.items.size)
    }

    @Test fun defaultRefreshAndLoadMoreIgnoreInFlightDuplicatesAndRejectedCancellationDoesNotCancelRunningWork() = runTest(dispatcher) {
        val refreshGate = CompletableDeferred<Unit>()
        val appendGate = CompletableDeferred<Unit>()
        var refreshCalls = 0
        var appendCalls = 0
        val controller = PageListController.indexed(scope()) { page ->
            if (page == 0) {
                refreshCalls++
                refreshGate.await()
                PageResult(listOf("首条"), nextKey = 1, endReached = false)
            } else {
                appendCalls++
                appendGate.await()
                PageResult(listOf("次条"), nextKey = 2, endReached = true)
            }
        }

        val runningRefresh = controller.refresh()
        runCurrent()
        val ignoredRefresh = controller.refresh()
        ignoredRefresh.cancel()
        runCurrent()

        assertTrue(runningRefresh.accepted)
        assertFalse(ignoredRefresh.accepted)
        assertTrue(ignoredRefresh.job.isCompleted)
        assertTrue(runningRefresh.job.isActive)
        assertEquals(1, refreshCalls)

        refreshGate.complete(Unit)
        runCurrent()
        assertEquals(listOf("首条"), controller.state.value.items)

        val runningAppend = controller.loadMore()
        runCurrent()
        val ignoredAppend = controller.loadMore()
        ignoredAppend.cancel()
        runCurrent()

        assertTrue(runningAppend.accepted)
        assertFalse(ignoredAppend.accepted)
        assertTrue(ignoredAppend.job.isCompleted)
        assertTrue(runningAppend.job.isActive)
        assertEquals(1, appendCalls)

        appendGate.complete(Unit)
        runCurrent()
        assertEquals(listOf("首条", "次条"), controller.state.value.items)
    }

    @Test fun resetCancelsInFlightWorkAndRestoresInitialUnloadedState() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var callCount = 0
        val controller = PageListController.indexed(scope()) {
            callCount++
            if (callCount == 1) {
                withContext(NonCancellable) {
                    gate.await()
                    PageResult(listOf("旧数据"), nextKey = 1, endReached = false)
                }
            } else {
                PageResult(listOf("新数据"), nextKey = 1, endReached = false)
            }
        }

        controller.refresh()
        runCurrent()
        controller.reset()
        gate.complete(Unit)
        runCurrent()

        val afterReset = controller.state.value
        assertFalse(afterReset.hasLoaded)
        assertTrue(afterReset.items.isEmpty())
        assertNull(afterReset.nextKey)
        assertEquals(PageLoadStatus.Idle, afterReset.refreshStatus)
        assertEquals(PageLoadStatus.Idle, afterReset.appendStatus)

        controller.refresh()
        runCurrent()
        assertEquals(listOf("新数据"), controller.state.value.items)
        assertTrue(controller.state.value.hasLoaded)
    }

    @Test fun clearingViewModelStoreClosesControllerAndCancelsPendingWork() = runTest(dispatcher) {
        val owner = Owner()
        val store = ViewModelStore().also { it.put("list", owner) }
        val handle = owner.listController.refresh()
        runCurrent()

        store.clear()
        runCurrent()

        assertTrue(handle.job.isCancelled)
        assertThrows(IllegalStateException::class.java) { owner.listController.refresh() }
    }

    @Test fun neg01MainThreadOperationsRejectBackgroundCallsWhileHandleCancelWorksFromAnyThread() = runTest(dispatcher) {
        val controller = PageListController.indexed<String>(scope()) {
            awaitCancellation()
        }
        val handle = controller.refresh()
        runCurrent()

        val failures = withContext(Dispatchers.Default) {
            val caught = listOf(
                runCatching { PageListController.indexed<String>(scope()) { PageResult(emptyList()) } }.exceptionOrNull(),
                runCatching { PageListController.cursor<String, String>(scope()) { PageResult(emptyList()) } }.exceptionOrNull(),
                runCatching { controller.refresh() }.exceptionOrNull(),
                runCatching { controller.loadMore() }.exceptionOrNull(),
                runCatching { controller.retry() }.exceptionOrNull(),
                runCatching { controller.cancel() }.exceptionOrNull(),
                runCatching { controller.reset() }.exceptionOrNull(),
                runCatching { controller.close() }.exceptionOrNull(),
            )
            handle.cancel()
            caught
        }
        runCurrent()

        assertTrue(failures.all { it is IllegalStateException })
        assertTrue(handle.job.isCancelled)
        assertEquals(PageLoadStatus.Cancelled, controller.state.value.refreshStatus)
    }

    @Test fun neg02ParentScopeRequiresActiveJobAndCancelledParentStartsClosedWithoutChildren() = runTest(dispatcher) {
        val parentless = object : CoroutineScope {
            override val coroutineContext = EmptyCoroutineContext
        }
        assertThrows(IllegalArgumentException::class.java) {
            PageListController.indexed<String>(parentless) { PageResult(emptyList()) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            PageListController.cursor<String, String>(parentless) { PageResult(emptyList()) }
        }

        val cancelledParent = newParent().also { it.cancel() }
        val controller = PageListController.indexed<String>(scope(cancelledParent)) {
            PageResult(emptyList())
        }
        assertFalse(cancelledParent.children.any())
        assertThrows(IllegalStateException::class.java) { controller.refresh() }
        assertThrows(IllegalStateException::class.java) { controller.loadMore() }
        assertThrows(IllegalStateException::class.java) { controller.retry() }
        assertThrows(IllegalStateException::class.java) { controller.reset() }
    }

    @Test fun neg03RefreshFailurePreservesExistingItemsAndCursorWhileRetryRecovers() = runTest(dispatcher) {
        var stage = 0
        val firstError = IllegalStateException("首次离线")
        val secondError = IllegalStateException("刷新超时")
        val controller = PageListController.indexed(scope()) { page ->
            stage++
            when (stage) {
                1 -> throw firstError
                2 -> PageResult(listOf("首页一", "首页二"), nextKey = 1, endReached = false)
                3 -> throw secondError
                else -> PageResult(listOf("刷新后一"), nextKey = page + 1, endReached = true)
            }
        }

        controller.refresh()
        runCurrent()
        val afterFirstFailure = controller.state.value
        assertFalse(afterFirstFailure.hasLoaded)
        assertFalse(afterFirstFailure.isEmpty)
        assertEquals(PageLoadStatus.Error(firstError), afterFirstFailure.refreshStatus)

        controller.retry()
        runCurrent()
        assertEquals(listOf("首页一", "首页二"), controller.state.value.items)
        assertEquals(1, controller.state.value.nextKey)
        assertTrue(controller.state.value.hasLoaded)

        controller.refresh()
        runCurrent()
        val afterSecondFailure = controller.state.value
        assertEquals(listOf("首页一", "首页二"), afterSecondFailure.items)
        assertEquals(1, afterSecondFailure.nextKey)
        assertFalse(afterSecondFailure.endReached)
        assertTrue(afterSecondFailure.hasLoaded)
        assertFalse(afterSecondFailure.canLoadMore)
        assertEquals(PageLoadStatus.Error(secondError), afterSecondFailure.refreshStatus)

        controller.retry()
        runCurrent()
        assertEquals(listOf("刷新后一"), controller.state.value.items)
        assertEquals(PageLoadStatus.Idle, controller.state.value.refreshStatus)
        assertTrue(controller.state.value.endReached)
    }

    @Test fun neg04AppendFailurePreservesNextKeyAndRetryRepeatsSamePageWithoutSkipping() = runTest(dispatcher) {
        val requestedPages = mutableListOf<Int>()
        var failSecondPage = true
        val appendError = IllegalStateException("追加失败")
        val controller = PageListController.indexed(scope()) { page ->
            requestedPages += page
            when (page) {
                0 -> PageResult(listOf("零"), nextKey = 1, endReached = false)
                1 -> {
                    if (failSecondPage) throw appendError
                    PageResult(listOf("一"), nextKey = 2, endReached = false)
                }
                else -> PageResult(listOf("二"), nextKey = 3, endReached = true)
            }
        }

        controller.refresh()
        runCurrent()
        controller.loadMore()
        runCurrent()

        val afterFailure = controller.state.value
        assertEquals(listOf("零"), afterFailure.items)
        assertEquals(1, afterFailure.nextKey)
        assertEquals(PageLoadStatus.Error(appendError), afterFailure.appendStatus)
        assertFalse(afterFailure.canLoadMore)
        assertFalse(controller.loadMore().accepted)

        failSecondPage = false
        val retried = controller.retry()
        assertTrue(retried.accepted)
        runCurrent()

        assertEquals(listOf(0, 1, 1), requestedPages)
        assertEquals(listOf("零", "一"), controller.state.value.items)
        assertEquals(2, controller.state.value.nextKey)
        assertEquals(PageLoadStatus.Idle, controller.state.value.appendStatus)
    }

    @Test fun neg05SlowAWithFastBLatestWinsEvenUnderNonCancellableResultOrError() = runTest(dispatcher) {
        val slowSuccessGate = CompletableDeferred<Unit>()
        var round = 0
        val controller = PageListController.indexed(scope()) {
            round++
            when (round) {
                1 -> withContext(NonCancellable) {
                    slowSuccessGate.await()
                    PageResult(listOf("慢甲结果"), nextKey = 9, endReached = true)
                }
                else -> {
                    delay(10)
                    PageResult(listOf("快乙结果"), nextKey = 1, endReached = false)
                }
            }
        }

        // 先按默认策略启动慢请求，再显式以最新策略打断，验证不会触发同键切换策略异常
        val handleA = controller.refresh()
        runCurrent()
        val handleB = controller.refresh(RefreshPolicy.LATEST)
        assertTrue(handleB.accepted)
        assertTrue(handleA.job.isCancelled)

        // 最新刷新进行中再次调用默认忽略策略仍正确忽略
        assertFalse(controller.refresh(RefreshPolicy.IGNORE_WHILE_RUNNING).accepted)

        runCurrent()
        delay(20)
        runCurrent()
        assertEquals(listOf("快乙结果"), controller.state.value.items)

        slowSuccessGate.complete(Unit)
        runCurrent()
        assertEquals(listOf("快乙结果"), controller.state.value.items)
        assertEquals(1, controller.state.value.nextKey)
        assertFalse(controller.state.value.endReached)
        assertEquals(PageLoadStatus.Idle, controller.state.value.refreshStatus)

        // 再验证慢旧请求延迟抛错同样不得覆盖新成功态
        val slowErrorGate = CompletableDeferred<Unit>()
        var errorRound = 0
        val errorRaceController = PageListController.indexed(scope()) {
            errorRound++
            if (errorRound == 1) {
                withContext(NonCancellable) {
                    slowErrorGate.await()
                    throw IllegalStateException("慢旧异常")
                }
            } else {
                PageResult(listOf("新成功"), nextKey = 1, endReached = true)
            }
        }
        errorRaceController.refresh()
        runCurrent()
        errorRaceController.refresh(RefreshPolicy.LATEST)
        runCurrent()
        slowErrorGate.complete(Unit)
        runCurrent()

        assertEquals(listOf("新成功"), errorRaceController.state.value.items)
        assertEquals(PageLoadStatus.Idle, errorRaceController.state.value.refreshStatus)
    }

    @Test fun neg06RefreshCancelsInFlightAppendAndStaleAppendCannotCorruptNewList() = runTest(dispatcher) {
        val staleAppendGate = CompletableDeferred<Unit>()
        var refreshRound = 0
        val controller = PageListController.indexed(scope()) { page ->
            if (page == 0) {
                refreshRound++
                PageResult(listOf("刷新第${refreshRound}版"), nextKey = 1, endReached = false)
            } else {
                withContext(NonCancellable) {
                    staleAppendGate.await()
                    PageResult(listOf("过期第二页"), nextKey = 2, endReached = true)
                }
            }
        }

        controller.refresh()
        runCurrent()
        val appendHandle = controller.loadMore()
        runCurrent()

        val refreshHandle = controller.refresh(RefreshPolicy.LATEST)
        assertTrue(appendHandle.job.isCancelled)
        assertTrue(refreshHandle.accepted)
        runCurrent()
        assertEquals(listOf("刷新第2版"), controller.state.value.items)

        staleAppendGate.complete(Unit)
        runCurrent()

        assertEquals(listOf("刷新第2版"), controller.state.value.items)
        assertEquals(1, controller.state.value.nextKey)
        assertFalse(controller.state.value.endReached)
        assertEquals(PageLoadStatus.Idle, controller.state.value.appendStatus)
    }

    @Test fun neg07CancellationTransitionsToNeutralCancelledStateAndAllowsRecovery() = runTest(dispatcher) {
        var throwTimeout = false
        val controller = PageListController.indexed(scope()) { page ->
            if (throwTimeout) {
                withTimeout<Unit>(10) {
                    delay(100)
                }
            }
            if (page == 0) {
                delay(100)
                PageResult(listOf("首页数据"), nextKey = 1, endReached = false)
            } else {
                delay(100)
                PageResult(listOf("次页数据"), nextKey = 2, endReached = true)
            }
        }

        // 1. 首载主动取消
        controller.refresh()
        runCurrent()
        controller.cancel()
        runCurrent()
        assertFalse(controller.state.value.hasLoaded)
        assertEquals(PageLoadStatus.Cancelled, controller.state.value.refreshStatus)

        // 2. 重试恢复首载成功，接着刷新通过句柄取消，原有数据保持完整
        controller.retry()
        runCurrent()
        advanceTimeBy(110)
        runCurrent()
        assertEquals(listOf("首页数据"), controller.state.value.items)

        val refreshHandle = controller.refresh()
        runCurrent()
        refreshHandle.cancel()
        runCurrent()
        assertEquals(listOf("首页数据"), controller.state.value.items)
        assertEquals(PageLoadStatus.Cancelled, controller.state.value.refreshStatus)

        // 3. 加载更多取消后仍可再次触发加载更多
        val appendHandle = controller.loadMore()
        runCurrent()
        appendHandle.cancel()
        runCurrent()
        assertEquals(PageLoadStatus.Cancelled, controller.state.value.appendStatus)
        assertTrue(controller.state.value.canLoadMore)

        // 4. 协程超时取消同样保持中性状态，不进入错误态
        throwTimeout = true
        controller.refresh()
        runCurrent()
        advanceTimeBy(20)
        runCurrent()
        assertEquals(PageLoadStatus.Cancelled, controller.state.value.refreshStatus)
        assertEquals(listOf("首页数据"), controller.state.value.items)
    }

    @Test fun neg08LoadMoreAndIdleRetryRespectPreconditionsWithoutInvokingLoader() = runTest(dispatcher) {
        var loadCalls = 0
        val gate = CompletableDeferred<Unit>()
        var failRefresh = false
        var reachEnd = false
        val controller = PageListController.indexed(scope()) {
            loadCalls++
            if (failRefresh) throw IllegalStateException("刷新出错")
            gate.await()
            PageResult(listOf("条目"), nextKey = 1, endReached = reachEnd)
        }

        // 未首载时不可加载更多
        assertFalse(controller.loadMore().accepted)
        assertEquals(0, loadCalls)

        // 正在刷新时不可加载更多
        controller.refresh()
        runCurrent()
        assertFalse(controller.loadMore().accepted)
        assertEquals(1, loadCalls)

        // 首载成功后空闲态调用重试无副作用
        gate.complete(Unit)
        runCurrent()
        assertFalse(controller.retry().accepted)
        assertEquals(1, loadCalls)

        // 刷新失败未恢复时不可加载更多
        failRefresh = true
        controller.refresh()
        runCurrent()
        assertFalse(controller.loadMore().accepted)
        assertEquals(2, loadCalls)

        // 已到达末页时不可加载更多
        failRefresh = false
        reachEnd = true
        controller.refresh()
        runCurrent()
        assertFalse(controller.loadMore().accepted)
        assertEquals(3, loadCalls)
    }

    @Test fun neg09PublishedItemsAreImmutableSnapshotsIsolatedFromCallerListMutation() = runTest(dispatcher) {
        val backingPage0 = mutableListOf("甲")
        val backingPage1 = mutableListOf("乙")
        val controller = PageListController.indexed(scope()) { page ->
            if (page == 0) {
                PageResult(backingPage0, nextKey = 1, endReached = false)
            } else {
                PageResult(backingPage1, nextKey = 2, endReached = true)
            }
        }

        controller.refresh()
        runCurrent()
        backingPage0 += "篡改甲"
        assertEquals(listOf("甲"), controller.state.value.items)
        assertThrows(UnsupportedOperationException::class.java) {
            @Suppress("UNCHECKED_CAST")
            (controller.state.value.items as MutableList<String>).add("非法注入")
        }

        controller.loadMore()
        runCurrent()
        backingPage1 += "篡改乙"
        assertEquals(listOf("甲", "乙"), controller.state.value.items)
        assertThrows(UnsupportedOperationException::class.java) {
            @Suppress("UNCHECKED_CAST")
            (controller.state.value.items as MutableList<String>).add("非法追加")
        }
    }

    @Test fun neg10CloseIsIdempotentPreservesParentAndRejectsSubsequentMutations() = runTest(dispatcher) {
        val parent = newParent()
        val sibling = scope(parent).launch { awaitCancellation() }
        val controller = PageListController.indexed(scope(parent)) { page ->
            if (page == 0) {
                PageResult(listOf("已留存快照"), nextKey = 1, endReached = false)
            } else {
                awaitCancellation()
            }
        }

        controller.refresh()
        runCurrent()
        val pendingAppend = controller.loadMore()
        runCurrent()

        controller.close()
        controller.close()
        controller.cancel()
        runCurrent()

        assertTrue(parent.isActive)
        assertTrue(sibling.isActive)
        assertTrue(pendingAppend.job.isCancelled)
        assertEquals(listOf("已留存快照"), controller.state.value.items)

        assertThrows(IllegalStateException::class.java) { controller.refresh() }
        assertThrows(IllegalStateException::class.java) { controller.loadMore() }
        assertThrows(IllegalStateException::class.java) { controller.retry() }
        assertThrows(IllegalStateException::class.java) { controller.reset() }
    }

    private fun newParent() = SupervisorJob().also { parents += it }

    private fun scope(parent: Job = newParent()) =
        CoroutineScope(parent + dispatcher + CoroutineExceptionHandler { _, error -> uncaught += error })

    private class Owner : ViewModel() {
        val listController = PageListController.indexed<String>(viewModelScope) {
            awaitCancellation()
        }
    }
}
