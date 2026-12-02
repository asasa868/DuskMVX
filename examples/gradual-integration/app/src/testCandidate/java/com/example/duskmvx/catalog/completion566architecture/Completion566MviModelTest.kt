package com.example.duskmvx.catalog.completion566architecture

import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.i.IMviFlowResult
import com.lzq.dawn.mvi.view.i.IMviViewStateFlowResult
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvi.view.v.IBaseMviViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经公开 MVI 接口与外部子类直接调用核对意图、结果与状态发布；未编译未执行。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Completion566MviModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restoreMainDispatcher() {
        Dispatchers.resetMain()
        BaseViewState.Result.data = null
    }

    private class MviModelRepository : BaseMviRepository()

    private class MviModelUnderTest :
        BaseMviViewModel<BaseMviIntent, MviModelRepository>() {
        val inputs = mutableListOf<BaseMviIntent>()
        val outputs = mutableListOf<BaseViewState>()
        private val repository = MviModelRepository()

        override fun createModel(): MviModelRepository = repository

        public override fun handleIntent(intent: BaseMviIntent) {
            inputs += intent
        }
    }

    /**
     * BaseMviViewModel 可作为声明类型使用，公开子类构造器可直接调用。
     */
    @Test
    fun baseMviViewModelTypeIsUsableAsDeclaredSupertype() {
        val model: BaseMviViewModel<BaseMviIntent, MviModelRepository> = MviModelUnderTest()

        assertTrue(model is BaseMviViewModel<*, *>)
    }

    /**
     * 匿名外部子类直接调用 BaseMviViewModel 构造器，构造期不创建仓库。
     */
    @Test
    fun baseMviViewModelConstructorKeepsRepositoryLazy() {
        val model = object : BaseMviViewModel<BaseMviIntent, MviModelRepository>() {
            var creations = 0

            override fun createModel(): MviModelRepository {
                creations++
                return MviModelRepository()
            }

            public override fun handleIntent(intent: BaseMviIntent) = Unit
        }

        assertEquals(0, model.creations)
        assertNotNull(model.createModel())
        assertEquals(1, model.creations)
    }

    /**
     * 抽象 handleIntent 由外部子类实现为公开方法，直接调用收到精确意图实例。
     */
    @Test
    fun handleIntentReceivesExactIntentThroughConcreteOverride() {
        val model = MviModelUnderTest()
        val intent = BaseMviIntent(BaseViewState.Empty)

        model.handleIntent(intent)

        assertEquals(listOf(intent), model.inputs)
    }

    /**
     * flowResult 在活动观察者存在时按 Loading、Result、Success 顺序发布。
     */
    @Test
    fun flowResultPublishesLoadingResultAndSuccessInOrder() = runTest(dispatcher) {
        val model = MviModelUnderTest()
        val store = ViewModelStore().also { it.put("completion-566-flow", model) }
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent { model.outputs += it.mViewState }
        }
        try {
            model.flowResult(BaseMviIntent(), flowOf(11)) { value ->
                BaseMviIntent(BaseViewState.Default).also { it.mViewState.data = value }
            }
            runCurrent()

            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Result, BaseViewState.Success), model.outputs)
        } finally {
            collector.cancel()
            store.clear()
            runCurrent()
        }
    }

    /**
     * outputIntent 把每条已发布意图交给回调，结果载荷保留在 Result 上。
     */
    @Test
    fun outputIntentDeliversEveryPublishedIntentToItsCallback() = runTest(dispatcher) {
        val model = MviModelUnderTest()
        val store = ViewModelStore().also { it.put("completion-566-output", model) }
        val received = mutableListOf<Pair<BaseViewState, Any?>>()
        val observer = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            model.outputIntent { received += it.mViewState to it.mViewState.data }
        }
        try {
            model.flowResult(BaseMviIntent(), flowOf(21)) { value ->
                BaseMviIntent(BaseViewState.Default).also { it.mViewState.data = value }
            }
            runCurrent()

            assertEquals(
                listOf(BaseViewState.Loading, BaseViewState.Result, BaseViewState.Success),
                received.map { it.first },
            )
            assertEquals(listOf(21), received.filter { it.first == BaseViewState.Result }.map { it.second })
        } finally {
            observer.cancel()
            store.clear()
            runCurrent()
        }
    }

    /**
     * IBaseMviViewModel 作为静态接收者时，inputIntent 分发到具体实现。
     */
    @Test
    fun interfaceInputIntentDispatchesToConcreteHandler() {
        val fixture = MviModelUnderTest()
        val contract: IBaseMviViewModel<BaseMviIntent, MviModelRepository> = fixture
        val intent = BaseMviIntent(BaseViewState.Empty)

        contract.inputIntent(intent)

        assertEquals(listOf(intent), fixture.inputs)
    }

    /**
     * IBaseMviViewModel 的 outputIntent 由接口接收者调用，回调收到已发布状态。
     */
    @Test
    fun interfaceOutputIntentDeliversPublishedStates() = runTest(dispatcher) {
        val fixture = MviModelUnderTest()
        val contract: IBaseMviViewModel<BaseMviIntent, MviModelRepository> = fixture
        val store = ViewModelStore().also { it.put("completion-566-interface", fixture) }
        val states = mutableListOf<BaseViewState>()
        val observer = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            contract.outputIntent { states += it.mViewState }
        }
        try {
            fixture.flowResult(BaseMviIntent(), flowOf(31)) { BaseMviIntent() }
            runCurrent()

            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Result, BaseViewState.Success), states)
        } finally {
            observer.cancel()
            store.clear()
            runCurrent()
        }
    }

    /**
     * IMviFlowResult 可作为声明类型使用，挂起 onResult 返回映射后的意图实例。
     */
    @Test
    fun mviFlowResultTypeAndSuspendCallReturnTheMappedIntent() = runTest(dispatcher) {
        val mapped = BaseMviIntent(BaseViewState.Empty)
        val converter: IMviFlowResult<BaseMviIntent, Int> = IMviFlowResult { value ->
            mapped.also { it.mViewState.data = value }
        }

        assertTrue(converter is IMviFlowResult<*, *>)
        val produced = converter.onResult(41)
        assertSame(mapped, produced)
    }

    /**
     * IMviViewStateFlowResult 可作为声明类型使用，挂起 onResult 收到精确意图。
     */
    @Test
    fun mviViewStateFlowResultTypeAndSuspendCallReceiveTheExactIntent() = runTest(dispatcher) {
        val received = mutableListOf<BaseMviIntent>()
        val consumer: IMviViewStateFlowResult<BaseMviIntent> = IMviViewStateFlowResult { received += it }

        assertTrue(consumer is IMviViewStateFlowResult<*>)
        val intent = BaseMviIntent(BaseViewState.Success)
        consumer.onResult(intent)
        assertEquals(listOf(intent), received)
    }
}
