package com.lzq.dusk.statetask

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 断言迁移前的真实行为；暴露缺口的断言应持续保留。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class StateTaskLegacyBehaviorTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private var nextModel = 0

    @Before fun installDispatcher() { Dispatchers.setMain(dispatcher) }

    @After fun releaseModels() {
        store.clear()
        dispatcher.scheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        Dispatchers.resetMain()
    }

    @Test fun searchSlowAOverwritesFastBWhileInputStillB() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(SearchScenarioViewModel(repository))
        val page = SearchPageState()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.outputIntent(page::accept) }
        page.inputChanged("A")
        model.inputIntent(SearchIntent("A"))
        drainMain()
        page.inputChanged("B")
        model.inputIntent(SearchIntent("B"))
        drainMain()

        repository.searches.getValue("B").complete("快 B")
        drainMain()
        assertEquals(SearchResult("B", "快 B"), page.snapshot.result)
        assertFalse(repository.searches.getValue("A").isCompleted)
        repository.searches.getValue("A").complete("慢 A")
        drainMain()

        assertEquals(listOf("A", "B"), repository.searchCalls)
        assertEquals("B", page.snapshot.input)
        assertEquals(SearchResult("A", "慢 A"), page.snapshot.result)
        assertNull(page.snapshot.error)
    }

    @Test fun searchSingleRequestRendersItsResult() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(SearchScenarioViewModel(repository))
        val page = SearchPageState()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.outputIntent(page::accept) }

        model.inputIntent(SearchIntent("单次"))
        drainMain()
        repository.searches.getValue("单次").complete("单次结果")
        drainMain()

        assertEquals(SearchResult("单次", "单次结果"), page.snapshot.result)
    }

    @Test fun searchBlankInputProducesBusinessErrorAndRetryCanSucceed() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(SearchScenarioViewModel(repository))
        val page = SearchPageState()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.outputIntent(page::accept) }
        model.inputIntent(SearchIntent(""))
        drainMain()
        repository.searches.getValue("").completeExceptionally(IllegalArgumentException("请输入关键词"))
        drainMain()
        assertEquals("请输入关键词", page.snapshot.error)
        assertNull(page.snapshot.result)

        model.inputIntent(SearchIntent("重试"))
        drainMain()
        repository.searches.getValue("重试").complete("重试结果")
        drainMain()

        assertEquals(2, repository.searchCalls.size)
        assertEquals("重试结果", page.snapshot.result?.text)
        assertNull(page.snapshot.error)
    }

    @Test fun searchNewPageDoesNotReplayPreviouslyDisplayedResult() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(SearchScenarioViewModel(repository))
        val firstPage = SearchPageState()
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent(firstPage::accept)
        }
        model.inputIntent(SearchIntent("A"))
        drainMain()
        repository.searches.getValue("A").complete("已显示结果")
        drainMain()
        assertEquals("已显示结果", firstPage.snapshot.result?.text)
        collector.cancel()
        drainMain()

        val recreatedPage = SearchPageState()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.outputIntent(recreatedPage::accept) }
        drainMain()

        assertNull(recreatedPage.snapshot.result)
        assertTrue(model.viewStateFlow.replayCache.isEmpty())
    }

    @Test fun refreshRepeatedClickStartsTwoRealCollections() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(RefreshScenarioViewModel(repository))
        model.refresh()
        drainMain()
        assertEquals(1, repository.refreshRequests)

        model.refresh()
        drainMain()

        assertEquals(2, repository.refreshRequests)
        assertEquals(2, repository.refreshPending.count { !it.isCompleted })
        repository.refreshPending[1].complete("第二次结果")
        drainMain()
        assertEquals("第二次结果", model.content.value)
        assertFalse(repository.refreshPending[0].isCompleted)
        repository.refreshPending[0].complete("第一次结果")
        drainMain()
        assertEquals("第一次结果", model.content.value)
    }

    @Test fun refreshSingleRequestStoresContentAndCompletion() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(RefreshScenarioViewModel(repository))

        model.refresh()
        drainMain()
        assertEquals(BaseViewState.Loading, model.getViewState().value)
        repository.refreshPending.single().complete("新内容")
        drainMain()

        assertEquals("新内容", model.content.value)
        assertEquals(BaseViewState.Success, model.getViewState().value)
    }

    @Test fun refreshFailureRetainsPreviousContentAndAllowsManualRetry() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(RefreshScenarioViewModel(repository))
        model.content.value = "缓存"
        model.refresh()
        drainMain()

        repository.refreshPending.single().completeExceptionally(IllegalStateException("离线"))
        drainMain()

        assertEquals("缓存", model.content.value)
        assertEquals(BaseViewState.Error(msg = "离线"), model.getViewState().value)
        model.refresh()
        drainMain()
        repository.refreshPending[1].complete("恢复")
        drainMain()
        assertEquals("恢复", model.content.value)
        assertEquals(2, repository.refreshRequests)
    }

    @Test fun parallelFirstSuccessEndsGlobalLoadingWhileOtherRegionStillPending() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(ParallelScenarioViewModel(repository))
        model.load()
        drainMain()
        assertEquals(BaseViewState.Loading, model.getViewState().value)
        assertEquals(setOf("left", "right"), repository.regions.keys)

        repository.regions.getValue("left").complete("左区完成")
        drainMain()

        assertEquals(BaseViewState.Success, model.getViewState().value)
        assertFalse(repository.regions.getValue("right").isCompleted)
        assertEquals("左区完成", model.content.value?.left?.data)
        assertNull(model.content.value?.right?.data)
        repository.regions.getValue("right").complete("右区完成")
        drainMain()
        assertEquals("右区完成", model.content.value?.right?.data)
    }

    @Test fun parallelRegionErrorIsBusinessOwnedAndGlobalErrorCanBeOverwritten() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(ParallelScenarioViewModel(repository))
        model.load(failRight = true)
        drainMain()

        repository.regions.getValue("right-error").completeExceptionally(IllegalStateException("右区离线"))
        drainMain()
        assertEquals(BaseViewState.Error(msg = "右区离线"), model.getViewState().value)
        assertFalse(repository.regions.getValue("left").isCompleted)
        assertEquals("右区离线", model.content.value?.right?.error)
        repository.regions.getValue("left").complete("左区完成")
        drainMain()

        assertEquals(BaseViewState.Success, model.getViewState().value)
        assertEquals("左区完成", model.content.value?.left?.data)
        assertEquals("右区离线", model.content.value?.right?.error)
    }

    @Test fun parallelSourceCancellationIsNeutralButResetsGlobalLoadingWithSiblingRunning() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(ParallelScenarioViewModel(repository))
        model.load()
        drainMain()

        model.cancelLeftAtSource()
        drainMain()

        assertTrue(repository.regions.getValue("left").isCancelled)
        assertFalse(repository.regions.getValue("right").isCompleted)
        assertEquals(BaseViewState.Default, model.getViewState().value)
        assertNull(model.content.value?.left?.error)
        assertNull(model.content.value?.right?.error)
        repository.regions.getValue("right").complete("右区继续完成")
        drainMain()
        assertEquals("右区继续完成", model.content.value?.right?.data)
    }

    @Test fun clearingHostCancelsBothRegionCollectionsWithoutBusinessError() = runTest(dispatcher) {
        val repository = ControlledRepository()
        val model = own(ParallelScenarioViewModel(repository))
        model.load()
        drainMain()

        store.clear()
        drainMain()

        assertEquals(setOf("left", "right"), repository.finishedRegions)
        assertEquals(BaseViewState.Default, model.getViewState().value)
        assertEquals(ParallelSnapshot(), model.content.value)
    }

    private fun <T : ViewModel> own(model: T): T = model.also { store.put("模型 "+ nextModel++, it) }

    private fun TestScope.drainMain() {
        repeat(4) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() }
    }

    private class ControlledRepository : ScenarioRepository() {
        val searches = mutableMapOf<String, CompletableDeferred<String>>()
        val searchCalls = mutableListOf<String>()
        val refreshPending = mutableListOf<CompletableDeferred<String>>()
        val regions = mutableMapOf<String, CompletableDeferred<String>>()
        val finishedRegions = mutableSetOf<String>()

        override fun search(query: String): Flow<String> = flow {
            searchCalls += query
            emit(searches.getOrPut(query) { CompletableDeferred() }.await())
        }

        override fun refresh(): Flow<String> = flow {
            refreshRequests++
            val pending = CompletableDeferred<String>().also { refreshPending += it }
            emit(pending.await())
        }

        override fun region(key: String): Flow<String> = flow {
            try {
                emit(regions.getOrPut(key) { CompletableDeferred() }.await())
            } finally {
                finishedRegions += key
            }
        }

        override fun cancelRegion(key: String) {
            regions.getValue(key).cancel(CancellationException("用户取消"))
        }
    }
}
