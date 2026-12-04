package com.lzq.dusk.statetask

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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

/** 新策略对照旧场景，并验证组合到两种既有模型时不改旧入口。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ManagedScenariosTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private var number = 0

    @Before fun installMain() { Dispatchers.setMain(dispatcher) }
    @After fun releaseModels() { store.clear(); dispatcher.scheduler.runCurrent(); Dispatchers.resetMain() }

    @Test fun searchLatestCancelsSlowAAndKeepsFastB() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        val old = model.search("A")
        drainMain()

        val fresh = model.search("B")
        drainMain()
        advanceTimeBy(1_501)
        drainMain()

        assertTrue(old.job.isCancelled)
        assertTrue(fresh.job.isCompleted)
        assertEquals("B", model.state.value.query)
        assertEquals(SearchResult("B", "结果：B"), model.state.value.searchResult)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun searchFailurePreservesOldResultAndRetryUpdatesIt() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        model.search("B")
        advanceTimeBy(151)
        drainMain()

        model.search("")
        drainMain()

        assertEquals("请输入关键词", model.state.value.searchError)
        assertEquals("B", model.state.value.searchResult?.query)
        model.search("重试")
        advanceTimeBy(151)
        drainMain()
        assertEquals("重试", model.state.value.searchResult?.query)
        assertNull(model.state.value.searchError)
    }

    @Test fun refreshDuplicateStartsExactlyOneCollectionAndCanRunAgainAfterFinish() = runTest(dispatcher) {
        val repository = ScenarioRepository()
        val model = own(ManagedScenariosViewModel(repository))
        val first = model.refresh()
        drainMain()

        val ignored = model.refresh()
        ignored.cancel()
        drainMain()

        assertTrue(first.accepted)
        assertFalse(ignored.accepted)
        assertEquals(1, repository.refreshRequests)
        assertTrue(first.job.isActive)
        advanceTimeBy(1_001)
        drainMain()
        assertEquals("第 1 次刷新完成", model.state.value.refreshValue)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        model.refresh()
        drainMain()
        assertEquals(2, repository.refreshRequests)
    }

    @Test fun refreshFailureKeepsLastContentInsteadOfClearingIt() = runTest(dispatcher) {
        val repository = object : ScenarioRepository() {
            override fun refresh() = flow {
                if (++refreshRequests == 1) emit("缓存内容") else throw IllegalStateException("离线")
            }
        }
        val model = own(ManagedScenariosViewModel(repository))
        model.refresh()
        drainMain()

        model.refresh()
        drainMain()

        assertEquals("缓存内容", model.state.value.refreshValue)
        assertEquals("离线", model.state.value.refreshError)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun parallelFastRegionDoesNotEndOtherRegionsLoadingAndCancellationIsIndependent() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        val (left, right) = model.loadRegions()
        drainMain()
        assertEquals(mapOf("region:left" to 1, "region:right" to 1), model.tasks.value.activeByKey)

        advanceTimeBy(1_001)
        drainMain()

        assertTrue(right.job.isCompleted)
        assertTrue(left.job.isActive)
        assertEquals(mapOf("region:left" to 1), model.tasks.value.activeByKey)
        assertEquals("右区数据", model.state.value.regions.right.data)
        left.cancel()
        drainMain()
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        assertNull(model.state.value.regions.left.error)
        assertEquals("右区数据", model.state.value.regions.right.data)
    }

    @Test fun parallelRegionErrorSurvivesOtherRegionsSuccessWithoutCorruptingLoading() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        model.loadRegions(failRight = true)

        advanceTimeBy(1_001)
        drainMain()
        assertEquals("右区离线", model.state.value.regions.right.error)
        assertEquals(mapOf("region:left" to 1), model.tasks.value.activeByKey)
        advanceTimeBy(2_000)
        drainMain()

        assertEquals("左区数据", model.state.value.regions.left.data)
        assertEquals("右区离线", model.state.value.regions.right.error)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun newStateSubscriberImmediatelyReceivesPreviousResult() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        model.search("B")
        advanceTimeBy(151)
        drainMain()
        val states = mutableListOf<ManagedPageState>()

        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.state.collect { states += it } }

        assertEquals("B", states.single().searchResult?.query)
    }

    @Test fun refreshEffectIsNotReplayedAfterSubscriberReturns() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        val effects = mutableListOf<String>()
        val subscriber = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.effects.collect { effects += it } }
        model.refresh()
        advanceTimeBy(1_001)
        drainMain()
        assertEquals(listOf("刷新完成"), effects)
        subscriber.cancel()
        drainMain()
        model.refresh()
        advanceTimeBy(1_001)
        drainMain()

        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.effects.collect { effects += it } }
        drainMain()

        assertEquals(listOf("刷新完成"), effects)
        assertEquals("第 2 次刷新完成", model.state.value.refreshValue)
    }

    @Test fun inheritedOldMvvmEntryRemainsConcurrentAndIsNotInNewTaskRegistry() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        val gate = CompletableDeferred<Unit>()
        var requests = 0
        val oldFlow = flow { requests++; gate.await(); emit(1) }

        repeat(2) { model.launchCallBackFlow(oldFlow, IViewModelResultCallBack.OnSuccess {}) }
        drainMain()

        assertEquals(2, requests)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        gate.complete(Unit)
        drainMain()
    }

    @Test fun newControllerCanBeComposedIntoExistingMviModel() = runTest(dispatcher) {
        val model = own(CompatibleMviModel())
        val oldEvents = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { model.outputIntent { oldEvents += "旧输出" } }

        model.inputIntent(SearchIntent("A"))
        drainMain()
        model.inputIntent(SearchIntent("B"))
        advanceTimeBy(1_501)
        drainMain()

        assertEquals("结果：B", model.page.state.value)
        assertTrue(oldEvents.isEmpty())
        model.flowResult(BaseMviIntent(), flow { emit(1) }) { BaseMviIntent() }
        drainMain()
        assertEquals(listOf("旧输出", "旧输出", "旧输出"), oldEvents)
    }

    @Test fun clearingModelCancelsSearchRefreshAndRegionsTogether() = runTest(dispatcher) {
        val model = own(ManagedScenariosViewModel())
        val search = model.search("A")
        val refresh = model.refresh()
        val regions = model.loadRegions()
        drainMain()

        store.clear()
        drainMain()

        assertTrue(listOf(search, refresh, regions.first, regions.second).all { it.job.isCancelled })
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        assertNull(model.state.value.searchError)
        assertNull(model.state.value.refreshError)
    }

    private fun <T : ViewModel> own(model: T) = model.also { store.put("模型-" + number++, it) }
    private fun TestScope.drainMain() { repeat(4) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() } }

    private class CompatibleMviModel : BaseMviViewModel<BaseMviIntent, ScenarioRepository>() {
        val page = PageController<String, String>("", viewModelScope)
        override fun createModel() = ScenarioRepository()
        override fun handleIntent(intent: BaseMviIntent) {
            val query = (intent as SearchIntent).query
            page.launchTask("search", TaskPolicy.LATEST, TaskFailure { _, error -> throw error }, PageTask { task ->
                mModel.search(query).collect { value -> task.updateState { value } }
            })
        }
    }
}
