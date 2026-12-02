package com.example.duskmvx.catalog.architecture

import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.state.ViewStateException
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:32:00+08:00
 * @version 0.0.32
 * @description 通过公开消费者验证意图输入、输出、错误、无重放与销毁取消。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MviCatalogTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun installDispatcher() { Dispatchers.setMain(dispatcher) }
    @After fun restoreDispatcher() { Dispatchers.resetMain() }

    @Test
    fun inputCreatesRepositoryOnceAndDeliversEveryResultBeforeSuccess() = runTest(dispatcher) {
        val model = CatalogMviModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        val states = mutableListOf<Pair<BaseViewState, Any?>>()
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent { states += it.mViewState to it.mViewState.data }
        }
        try {
            model.inputIntent(BaseMviIntent())
            runCurrent()

            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Result, BaseViewState.Result, BaseViewState.Success),
                states.map { it.first })
            assertEquals(listOf(11, 22), states.filter { it.first == BaseViewState.Result }.map { it.second })
            assertEquals(1, model.repositoryCreations)
            assertTrue(model.viewStateFlow.replayCache.isEmpty())
        } finally { collector.cancel(); store.clear(); runCurrent() }
    }

    @Test
    fun businessAndUnexpectedErrorsUseDifferentCodesAndNeverEmitSuccess() = runTest(dispatcher) {
        val model = CatalogMviModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        val states = mutableListOf<BaseViewState>()
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent { states += it.mViewState }
        }
        try {
            model.flowResult(BaseMviIntent(), flow<Int> { throw ViewStateException("业务") }) { BaseMviIntent() }
            runCurrent()
            assertEquals(BaseViewState.Error(BaseViewState.Error.VIEW_STATE, "业务"), states.last())
            states.clear()
            model.flowResult(BaseMviIntent(), flow<Int> { error("未知") }) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Error(BaseViewState.Error.DEFAULT, "未知")), states)
        } finally { collector.cancel(); store.clear(); runCurrent() }
    }

    @Test
    fun cancellationAndStoreClearReleasePublishersWithoutSuccessOrError() = runTest(dispatcher) {
        val model = CatalogMviModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        val states = mutableListOf<BaseViewState>()
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent { states += it.mViewState }
        }
        try {
            model.flowResult(BaseMviIntent(), flow<Int> { throw CancellationException("取消") }) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf(BaseViewState.Loading), states)
            states.clear()
            model.flowResult(BaseMviIntent(), flow<Int> { awaitCancellation() }) { BaseMviIntent() }
            runCurrent()
            store.clear()
            runCurrent()
            assertEquals(listOf(BaseViewState.Loading), states)
        } finally { collector.cancel(); store.clear(); runCurrent() }
    }

    @Test
    fun absenceOfCollectorsDoesNotReplayOldEventsToANewSubscription() = runTest(dispatcher) {
        val model = CatalogMviModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        try {
            model.inputIntent(BaseMviIntent(BaseViewState.Empty))
            runCurrent()
            val states = mutableListOf<BaseViewState>()
            val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                model.viewStateFlow.collect { states += it.mViewState }
            }
            runCurrent()
            assertTrue(states.isEmpty())
            collector.cancel()
        } finally { store.clear(); runCurrent() }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:32:00+08:00
 * @version 0.0.32
 * @description 为意图模型提供按需创建的独立仓库。
 */
class CatalogMviRepository : BaseMviRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:32:00+08:00
 * @version 0.0.32
 * @description 将界面意图映射到两条可断言的数据结果。
 */
class CatalogMviModel : BaseMviViewModel<BaseMviIntent, CatalogMviRepository>() {
    var repositoryCreations = 0
        private set

    override fun createModel(): CatalogMviRepository {
        repositoryCreations++
        return CatalogMviRepository()
    }

    override fun handleIntent(intent: BaseMviIntent) {
        val first = mModel
        check(first === mModel)
        flowResult(intent, flowOf(11, 22)) { value ->
            BaseMviIntent(BaseViewState.Default).also { it.mViewState.data = value }
        }
    }
}
