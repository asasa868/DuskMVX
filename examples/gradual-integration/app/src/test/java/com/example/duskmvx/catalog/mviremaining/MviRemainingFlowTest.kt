package com.example.duskmvx.catalog.mviremaining

import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.i.IMviFlowResult
import com.lzq.dawn.mvi.view.i.IMviViewStateFlowResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 外部候选消费者；源码采用后仍须编译并取得实际执行结果。 */
@OptIn(ExperimentalCoroutinesApi::class)
class MviRemainingFlowTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun installMain() { Dispatchers.setMain(dispatcher) }
    @After fun restoreMain() { Dispatchers.resetMain(); BaseViewState.Result.data = null }

    @Test fun javaNoArgConstructorAndStateAccessorsPreserveExactInstances() {
        val intent = MviConsumerBridge.defaultIntent()
        assertSame(BaseViewState.Default, MviConsumerBridge.readState(intent))
        MviConsumerBridge.writeState(intent, BaseViewState.Empty)
        assertSame(BaseViewState.Empty, MviConsumerBridge.readState(intent))
        val repository = MviConsumerBridge.repository()
        assertEquals(MviConsumerBridge.Repository::class.java, repository.javaClass)
        assertNotSame(repository, MviConsumerBridge.repository())
    }

    @Test fun bothSuspendResultInterfacesReceiveFixedPayloadsAndPropagateSuspension() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val returned = BaseMviIntent(BaseViewState.Empty)
        val seen = mutableListOf<String>()
        val converter = IMviFlowResult<BaseMviIntent, String> { value ->
            seen += value
            release.await()
            returned
        }
        var actual: BaseMviIntent? = null
        val call = launch {
            actual = suspendCoroutineUninterceptedOrReturn { continuation ->
                MviConsumerBridge.convert(converter, "fixed-input-31", continuation)
            }
        }
        runCurrent()
        assertEquals(listOf("fixed-input-31"), seen)
        assertFalse(call.isCompleted)
        release.complete(Unit)
        runCurrent()
        assertSame(returned, actual)
        val results = mutableListOf<BaseMviIntent>()
        val consumer = IMviViewStateFlowResult<BaseMviIntent> { results += it }
        suspendCoroutineUninterceptedOrReturn<Unit> { continuation ->
            MviConsumerBridge.consume(consumer, returned, continuation)
        }
        assertEquals(listOf(returned), results)
    }

    @Test fun acknowledgedJavaFlowDropsOldEventsAndHasNoReplay() = runTest(dispatcher) {
        val events = MviConsumerBridge.Acknowledgements<Int>()
        events.emitExternal(7)
        assertTrue(events.replayCache().isEmpty())
        val values = mutableListOf<Int>()
        val collector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectExternal { values += it }
        }
        try {
            runCurrent()
            assertTrue(values.isEmpty())
            events.emitExternal(41)
            assertEquals(listOf(41), values)
            assertTrue(events.replayCache().isEmpty())
        } finally { collector.cancel(); runCurrent() }
    }

    @Test fun acknowledgedJavaFlowWaitsForEveryConsumerAndCancellationReleasesPublisher() = runTest(dispatcher) {
        val events = MviConsumerBridge.Acknowledgements<Int>()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val fastValues = mutableListOf<Int>()
        val slowValues = mutableListOf<Int>()
        val slow = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectExternal { value -> entered.complete(Unit); release.await(); slowValues += value }
        }
        val fast = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectExternal { fastValues += it }
        }
        val publisher = launch { events.emitExternal(53) }
        try {
            runCurrent()
            assertTrue(entered.isCompleted)
            assertEquals(listOf(53), fastValues)
            assertTrue(slowValues.isEmpty())
            assertFalse(publisher.isCompleted)
            release.complete(Unit)
            runCurrent()
            assertTrue(publisher.isCompleted)
            assertEquals(listOf(53), slowValues)
        } finally { slow.cancel(); fast.cancel(); publisher.cancel(); runCurrent() }

        val blockedCollector = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectExternal { awaitCancellation() }
        }
        val next = launch { events.emitExternal(67) }
        runCurrent()
        assertFalse(next.isCompleted)
        blockedCollector.cancel()
        runCurrent()
        assertTrue(next.isCompleted)
        assertFalse(next.isCancelled)
        assertTrue(events.replayCache().isEmpty())
    }

    @Test fun cancellingAcknowledgedPublisherPropagatesCancellationAndDoesNotPoisonLaterEmission() = runTest(dispatcher) {
        val events = MviConsumerBridge.Acknowledgements<Int>()
        val blocked = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectExternal { awaitCancellation() }
        }
        val sender = launch { events.emitExternal(71) }
        runCurrent()
        assertFalse(sender.isCompleted)
        sender.cancel()
        runCurrent()
        assertTrue(sender.isCancelled)
        blocked.cancel()
        runCurrent()
        events.emitExternal(73)
        assertTrue(events.replayCache().isEmpty())
    }

    @Test fun protectedAbstractDispatchAndLazyRepositoryRemainExternalAndLoadingResetsOnClear() = runTest(dispatcher) {
        val model = MviConsumerBridge.CountingModel()
        val store = ViewModelStore().also { it.put("draft", model) }
        try {
            val intent = BaseMviIntent(BaseViewState.Empty)
            model.dispatchProtected(intent)
            assertEquals(listOf(intent), model.inputs)
            assertEquals(0, model.repositoryCreations)
            val repository = model.repositoryFromBase()
            assertSame(repository, model.repositoryFromBase())
            assertEquals(1, model.repositoryCreations)
            val loading = MviConsumerBridge.loadingState(model)
            assertFalse(loading.value)
            model.flowResult(BaseMviIntent(), flow<Int> { awaitCancellation() }) { BaseMviIntent() }
            runCurrent()
            assertTrue(loading.value)
            store.clear()
            runCurrent()
            assertFalse(loading.value)
        } finally { store.clear(); runCurrent() }
    }

    @Test fun interfaceTypedInputAndOutputDeliverExactIntentAndCancelWithoutReplay() = runTest(dispatcher) {
        val model = MviConsumerBridge.CountingModel()
        val store = ViewModelStore().also { it.put("interface", model) }
        val intent = BaseMviIntent(BaseViewState.Empty)
        MviConsumerBridge.interfaceInput(model, intent)
        assertEquals(listOf(intent), model.inputs)
        val states = mutableListOf<BaseViewState>()
        val callback = IMviViewStateFlowResult<BaseMviIntent> { states += it.mViewState }
        val observer = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            suspendCoroutineUninterceptedOrReturn<Unit> { continuation ->
                MviConsumerBridge.interfaceObserve(model, callback, continuation)
            }
        }
        try {
            model.flowResult(BaseMviIntent(), flowOf(89)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Result, BaseViewState.Success), states)
            observer.cancel()
            runCurrent()
            states.clear()
            model.flowResult(BaseMviIntent(), flowOf(97)) { BaseMviIntent() }
            runCurrent()
            assertTrue(states.isEmpty())
            assertFalse(MviConsumerBridge.loadingState(model).value)
        } finally { observer.cancel(); store.clear(); runCurrent() }
    }
}

private suspend fun <T> MviConsumerBridge.Acknowledgements<T>.emitExternal(value: T): Unit =
    emitFromJava(value)

private suspend fun <T> MviConsumerBridge.Acknowledgements<T>.collectExternal(block: suspend (T) -> Unit): Nothing =
    suspendCoroutineUninterceptedOrReturn { continuation ->
        collect(object : FlowCollector<T> { override suspend fun emit(value: T) { block(value) } }, continuation)
    }
