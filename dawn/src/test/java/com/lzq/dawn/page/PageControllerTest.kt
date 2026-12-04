package com.lzq.dawn.page

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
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
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 覆盖状态、输出、按键策略和宿主清理的公开行为及竞争边界。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PageControllerTest {
    private val dispatcher = StandardTestDispatcher()
    private val parents = mutableListOf<CompletableJob>()
    private val uncaught = mutableListOf<Throwable>()

    @Before fun installMain() { Dispatchers.setMain(dispatcher) }

    @After fun releaseOwnedScopes() {
        parents.forEach { it.cancel() }
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test fun initialStateIsReadableAndEqualUpdatesAreConflated() = runTest(dispatcher) {
        val controller = controller()
        val values = mutableListOf<Int>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.state.collect { values += it } }
        assertEquals(0, controller.state.value)

        controller.updateState { 1 }
        runCurrent()
        controller.updateState { 1 }
        runCurrent()

        assertEquals(listOf(0, 1), values)
    }

    @Test fun slowStateSubscriberReceivesLatestValueWithoutBlockingWriter() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val values = mutableListOf<Int>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.state.collect { values += it; if (it == 0) gate.await() }
        }

        repeat(3) { controller.updateState { value -> value + 1 } }
        assertEquals(3, controller.state.value)
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(0, 3), values)
    }

    @Test fun directReducerFailureDoesNotCommitAndLaterUpdatesStillWork() = runTest(dispatcher) {
        val controller = controller()
        val expected = IllegalStateException("归约失败")

        assertSame(expected, assertThrows(IllegalStateException::class.java) {
            controller.updateState { throw expected }
        })

        assertEquals(0, controller.state.value)
        controller.updateState { 2 }
        assertEquals(2, controller.state.value)
    }

    @Test fun nestedReducerUpdateIsRejectedWithoutPartialCommit() = runTest(dispatcher) {
        val controller = controller()

        assertThrows(IllegalStateException::class.java) {
            controller.updateState { controller.updateState { 4 }; 3 }
        }

        assertEquals(0, controller.state.value)
        controller.updateState { 1 }
        assertEquals(1, controller.state.value)
    }

    @Test fun taskCanCommitSeveralStatesAndFinishesWithoutRetainingItsKey() = runTest(dispatcher) {
        val controller = controller()
        val handle = controller.submit {
            assertTrue(it.updateState { old -> old + 1 })
            assertTrue(it.updateState { old -> old + 2 })
        }
        assertTrue(handle.accepted)
        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)

        runCurrent()

        assertEquals(3, controller.state.value)
        assertTrue(handle.job.isCompleted)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun latestCancelsOldWorkAndOnlyFastNewResultCommits() = runTest(dispatcher) {
        val controller = controller()
        val first = controller.submit(policy = TaskPolicy.LATEST) { delay(100); it.updateState { 1 } }
        runCurrent()

        val second = controller.submit(policy = TaskPolicy.LATEST) { it.updateState { 2 } }
        runCurrent()
        advanceTimeBy(101)
        runCurrent()

        assertTrue(first.job.isCancelled)
        assertTrue(second.job.isCompleted)
        assertEquals(2, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun latestRejectsUncooperativeOldCommitAndCountsItsPhysicalLifetime() = runTest(dispatcher) {
        val controller = controller()
        val releaseOld = CompletableDeferred<Unit>()
        val decisions = mutableListOf<Boolean>()
        val first = controller.submit(policy = TaskPolicy.LATEST) { task ->
            withContext(NonCancellable) {
                releaseOld.await()
                decisions += task.updateState { 99 }
                task.emitEffect("过期输出")
            }
        }
        runCurrent()
        val effects = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { effects += it } }

        controller.submit(policy = TaskPolicy.LATEST) { it.updateState { 2 } }
        runCurrent()
        assertTrue(first.job.isCancelled)
        assertFalse(first.job.isCompleted)
        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
        releaseOld.complete(Unit)
        runCurrent()

        assertEquals(listOf(false), decisions)
        assertEquals(2, controller.state.value)
        assertTrue(effects.isEmpty())
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun finishingOldGenerationCannotRemoveNewGenerationRegistration() = runTest(dispatcher) {
        val controller = controller()
        val oldGate = CompletableDeferred<Unit>()
        val newGate = CompletableDeferred<Unit>()
        controller.submit(policy = TaskPolicy.LATEST) { withContext(NonCancellable) { oldGate.await() } }
        runCurrent()
        controller.submit(policy = TaskPolicy.LATEST) { newGate.await(); it.updateState { 8 } }
        runCurrent()

        oldGate.complete(Unit)
        runCurrent()

        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
        newGate.complete(Unit)
        runCurrent()
        assertEquals(8, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun staleOrdinaryFailureDoesNotEnterBusinessMapper() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        var mapped = 0
        controller.submit(policy = TaskPolicy.LATEST, onFailure = { mapped++ }) {
            withContext(NonCancellable) { gate.await(); error("过期失败") }
        }
        runCurrent()
        controller.submit(policy = TaskPolicy.LATEST) { it.updateState { 7 } }
        runCurrent()

        gate.complete(Unit)
        runCurrent()

        assertEquals(0, mapped)
        assertEquals(7, controller.state.value)
        assertTrue(uncaught.isEmpty())
    }

    @Test fun ignoredDuplicateDoesNotStartAndItsCancellationCannotCancelOriginal() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        var requests = 0
        val first = controller.submit(policy = TaskPolicy.IGNORE_WHILE_RUNNING) { requests++; gate.await() }
        runCurrent()

        val ignored = controller.submit(policy = TaskPolicy.IGNORE_WHILE_RUNNING) { requests++ }
        ignored.cancel()
        runCurrent()

        assertFalse(ignored.accepted)
        assertTrue(ignored.job.isCompleted)
        assertNotSame(first.job, ignored.job)
        assertTrue(first.job.isActive)
        assertEquals(1, requests)
        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
        gate.complete(Unit)
        runCurrent()
        controller.submit(policy = TaskPolicy.IGNORE_WHILE_RUNNING) { requests++ }
        runCurrent()
        assertEquals(2, requests)
    }

    @Test fun parallelTasksHaveIndependentHandlesAndAccurateCounts() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val first = controller.submit { awaitCancellation() }
        val second = controller.submit { gate.await(); it.updateState { 4 } }
        runCurrent()
        assertEquals(mapOf("work" to 2), controller.tasks.value.activeByKey)

        first.cancel()
        runCurrent()

        assertTrue(first.job.isCancelled)
        assertTrue(second.job.isActive)
        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
        gate.complete(Unit)
        runCurrent()
        assertEquals(4, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun separateKeysDoNotCancelOrIgnoreEachOther() = runTest(dispatcher) {
        val controller = controller()
        val left = controller.submit("left", TaskPolicy.LATEST) { awaitCancellation() }
        val right = controller.submit("right", TaskPolicy.IGNORE_WHILE_RUNNING) { awaitCancellation() }
        runCurrent()

        left.cancel()
        runCurrent()

        assertTrue(right.job.isActive)
        assertEquals(mapOf("right" to 1), controller.tasks.value.activeByKey)
    }

    @Test fun policyCannotChangeUntilEverySameKeyTaskHasFinished() = runTest(dispatcher) {
        val controller = controller()
        val first = controller.submit { awaitCancellation() }
        runCurrent()
        var invoked = false

        assertThrows(IllegalArgumentException::class.java) {
            controller.submit(policy = TaskPolicy.LATEST) { invoked = true }
        }

        assertFalse(invoked)
        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
        first.cancel()
        runCurrent()
        controller.submit(policy = TaskPolicy.LATEST) { invoked = true }
        runCurrent()
        assertTrue(invoked)
    }

    @Test fun cancellationBeforeFirstDispatchDoesNotExecuteOrLeaveAKey() = runTest(dispatcher) {
        val controller = controller()
        var invoked = false
        val handle = controller.submit { invoked = true }

        handle.cancel()
        runCurrent()

        assertFalse(invoked)
        assertTrue(handle.job.isCancelled)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun blankKeysAreRejectedWithoutCreatingWork() = runTest(dispatcher) {
        val controller = controller()

        assertThrows(IllegalArgumentException::class.java) { controller.submit("  ") {} }

        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun completedSnapshotCannotBeMutatedByAConsumer() = runTest(dispatcher) {
        val controller = controller()
        controller.submit { awaitCancellation() }
        runCurrent()

        assertThrows(UnsupportedOperationException::class.java) {
            (controller.tasks.value.activeByKey as MutableMap)["injected"] = 7
        }

        assertEquals(mapOf("work" to 1), controller.tasks.value.activeByKey)
    }

    @Test fun ordinaryFailureIsMappedOnceAndKeyIsReleased() = runTest(dispatcher) {
        val controller = controller()
        val expected = IllegalStateException("离线")
        var mapped = 0
        controller.launchTask("load", TaskPolicy.PARALLEL, TaskFailure { task, error ->
            assertSame(expected, error)
            mapped++
            task.updateState { -1 }
        }, PageTask { throw expected })

        runCurrent()

        assertEquals(1, mapped)
        assertEquals(-1, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun mapperFailureEscapesWithoutRecursiveMapping() = runTest(dispatcher) {
        val controller = controller()
        val expected = IllegalStateException("映射器失败")
        var mapped = 0
        controller.submit(onFailure = { mapped++; throw expected }) { error("请求失败") }

        runCurrent()

        assertEquals(1, mapped)
        assertEquals(listOf(expected), uncaught)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun taskReducerFailureIsInfrastructureFailureInsteadOfBusinessFailure() = runTest(dispatcher) {
        val controller = controller()
        val expected = IllegalArgumentException("归约失败")
        var mapped = 0
        controller.submit(onFailure = { mapped++ }) { it.updateState { throw expected } }

        runCurrent()

        assertEquals(0, mapped)
        assertEquals(0, controller.state.value)
        assertEquals(listOf(expected), uncaught)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun cancellationAndLocalTimeoutAreNeutral() = runTest(dispatcher) {
        val controller = controller()
        var mapped = 0
        val cancelled = controller.submit("cancel", onFailure = { mapped++ }) { awaitCancellation() }
        val timed = controller.submit("timeout", onFailure = { mapped++ }) {
            withTimeout(50) { awaitCancellation() }
        }
        runCurrent()

        cancelled.cancel()
        advanceTimeBy(51)
        runCurrent()

        assertTrue(cancelled.job.isCancelled)
        assertTrue(timed.job.isCancelled)
        assertEquals(0, mapped)
        assertEquals(0, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun cancelledContextDoesNotEvenExecuteItsReducer() = runTest(dispatcher) {
        val controller = controller()
        lateinit var context: TaskContext<Int, String>
        val handle = controller.submit { context = it; awaitCancellation() }
        runCurrent()
        handle.cancel()
        runCurrent()
        var invoked = false

        assertFalse(context.updateState { invoked = true; 3 })

        assertFalse(invoked)
    }

    @Test fun effectsWithoutSubscriberAreDroppedAndResubscriptionDoesNotReplay() = runTest(dispatcher) {
        val controller = controller()
        controller.submit { it.emitEffect("无人订阅") }
        runCurrent()
        val values = mutableListOf<String>()
        val first = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { values += it }
        }
        assertTrue(values.isEmpty())
        controller.submit { it.emitEffect("当前输出") }
        runCurrent()
        assertEquals(listOf("当前输出"), values)
        first.cancel()
        runCurrent()

        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { values += it } }
        runCurrent()

        assertEquals(listOf("当前输出"), values)
        assertTrue(controller.effects.replayCache.isEmpty())
    }

    @Test fun effectBroadcastBackpressuresSlowSubscriberWithoutAcknowledgingProcessing() = runTest(dispatcher) {
        val controller = controller()
        val fast = mutableListOf<String>()
        val slow = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { fast += it } }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { slow += it; if (it == "一") gate.await() }
        }
        val first = controller.submit { it.emitEffect("一") }
        runCurrent()
        assertTrue(first.job.isCompleted)
        assertFalse(gate.isCompleted)

        val second = controller.submit { it.emitEffect("二") }
        runCurrent()
        assertFalse(second.job.isCompleted)
        gate.complete(Unit)
        runCurrent()

        assertTrue(second.job.isCompleted)
        assertEquals(listOf("一", "二"), fast)
        assertEquals(listOf("一", "二"), slow)
    }

    @Test fun effectBroadcastReachesFastSubscriberWhenSlowSubscriberRegisteredFirst() = runTest(dispatcher) {
        val controller = controller()
        val slow = mutableListOf<String>()
        val fast = mutableListOf<String>()
        val slowReceivedFirst = CompletableDeferred<Unit>()
        val releaseSlow = CompletableDeferred<Unit>()
        val fastReceivedSecond = CompletableDeferred<Unit>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect {
                slow += it
                if (it == "一") {
                    slowReceivedFirst.complete(Unit)
                    releaseSlow.await()
                }
            }
        }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect {
                fast += it
                if (it == "二") fastReceivedSecond.complete(Unit)
            }
        }
        val first = controller.submit { it.emitEffect("一") }
        runCurrent()
        assertTrue(slowReceivedFirst.isCompleted)
        assertTrue(first.job.isCompleted)
        assertFalse(releaseSlow.isCompleted)

        val second = controller.submit { it.emitEffect("二"); it.emitEffect("三") }
        runCurrent()

        assertTrue(fastReceivedSecond.isCompleted)
        assertEquals(listOf("一", "二"), fast)
        assertEquals(listOf("一"), slow)
        assertFalse(releaseSlow.isCompleted)
        assertFalse(second.job.isCompleted)
        releaseSlow.complete(Unit)
        runCurrent()
        assertTrue(second.job.isCompleted)
        assertEquals(listOf("一", "二", "三"), fast)
        assertEquals(listOf("一", "二", "三"), slow)
    }

    @Test fun cancellingAnEmitterReleasesItsKeyAndDropsPendingEffect() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val values = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { values += it; gate.await() }
        }
        val handle = controller.submit { it.emitEffect("一"); it.emitEffect("二") }
        runCurrent()
        assertFalse(handle.job.isCompleted)

        handle.cancel()
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("一"), values)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun latestReplacementCancelsAnEmitterWaitingForASlowSubscriber() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val values = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { values += it; if (it == "一") gate.await() }
        }
        val previous = controller.submit(policy = TaskPolicy.LATEST) { it.emitEffect("一"); it.emitEffect("二") }
        runCurrent()

        val latest = controller.submit(policy = TaskPolicy.LATEST) { it.emitEffect("三") }
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertTrue(previous.job.isCancelled)
        withTimeout(1_000) { latest.job.join() }
        assertTrue(latest.job.isCompleted)
        assertEquals(listOf("一", "三"), values)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun cancelledTaskInterruptsEffectEvenInsideUncooperativeBusinessContext() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val received = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { received += it; gate.await() }
        }
        var observedCancellation = false
        val handle = controller.submit { task ->
            withContext(NonCancellable) {
                try {
                    task.emitEffect("一")
                    task.emitEffect("二")
                } catch (_: CancellationException) {
                    observedCancellation = true
                }
            }
        }
        runCurrent()

        handle.cancel()
        withTimeout(1_000) { handle.job.join() }

        assertTrue(observedCancellation)
        assertEquals(listOf("一"), received)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun callerTimeoutInterruptsEffectAndCanRecoverWithoutCancellingWholeTask() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val received = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            controller.effects.collect { received += it; gate.await() }
        }
        var timedOut = false
        val handle = controller.submit { task ->
            task.emitEffect("一")
            try {
                withTimeout(50) { task.emitEffect("二") }
            } catch (_: TimeoutCancellationException) {
                timedOut = true
            }
            task.updateState { 8 }
        }
        runCurrent()

        advanceTimeBy(51)
        withTimeout(1_000) { handle.job.join() }

        assertTrue(timedOut)
        assertFalse(handle.job.isCancelled)
        assertEquals(8, controller.state.value)
        assertEquals(listOf("一"), received)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun leavingEffectSubscriberDoesNotCancelThePublisherOrOtherSubscribers() = runTest(dispatcher) {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        val slow = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { gate.await() } }
        val received = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { received += it } }
        val publisher = controller.submit { it.emitEffect("一"); it.emitEffect("二") }
        runCurrent()

        slow.cancel()
        withTimeout(1_000) { publisher.job.join() }

        assertFalse(publisher.job.isCancelled)
        assertEquals(listOf("一", "二"), received)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun throwingEffectSubscriberDoesNotBecomePublisherBusinessFailure() = runTest(dispatcher) {
        val controller = controller()
        val expected = IllegalStateException("页面消费失败")
        scope(newParent()).launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { throw expected } }
        val received = mutableListOf<String>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.effects.collect { received += it } }
        val publisher = controller.submit { it.emitEffect("一"); it.emitEffect("二") }

        withTimeout(1_000) { publisher.job.join() }
        runCurrent()

        assertFalse(publisher.job.isCancelled)
        assertEquals(listOf(expected), uncaught)
        assertEquals(listOf("一", "二"), received)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun oneControllersSlowEffectDoesNotBlockAnotherController() = runTest(dispatcher) {
        val first = controller()
        val second = controller()
        val gate = CompletableDeferred<Unit>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { first.effects.collect { gate.await() } }
        val pending = first.submit { it.emitEffect("一"); it.emitEffect("二") }
        runCurrent()

        second.submit { it.updateState { 9 }; it.emitEffect("无订阅也可结束") }
        runCurrent()

        assertEquals(9, second.state.value)
        assertFalse(pending.job.isCompleted)
        first.close()
        runCurrent()
        assertTrue(pending.job.isCancelled)
    }

    @Test fun closeIsIdempotentAndDoesNotCancelBorrowedParentOrOtherWork() = runTest(dispatcher) {
        val parent = newParent()
        val controller = PageController<Int, String>(0, scope(parent))
        val unrelated = scope(parent).launch { awaitCancellation() }
        val owned = controller.submit { awaitCancellation() }
        runCurrent()

        controller.close()
        controller.close()
        runCurrent()

        assertTrue(parent.isActive)
        assertTrue(unrelated.isActive)
        assertTrue(owned.job.isCancelled)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
        assertThrows(IllegalStateException::class.java) { controller.submit {} }
        assertThrows(IllegalStateException::class.java) { controller.updateState { 1 } }
    }

    @Test fun parentCancellationClearsKeysBeforeUncooperativeTaskFinishes() = runTest(dispatcher) {
        val parent = newParent()
        val controller = PageController<Int, String>(0, scope(parent))
        val gate = CompletableDeferred<Unit>()
        var committed = true
        val handle = controller.submit { task ->
            withContext(NonCancellable) { gate.await(); committed = task.updateState { 5 } }
        }
        runCurrent()

        withContext(Dispatchers.Default) { parent.cancel() }
        runCurrent()

        assertTrue(controller.tasks.value.activeByKey.isEmpty())
        assertFalse(handle.job.isCompleted)
        gate.complete(Unit)
        runCurrent()
        assertFalse(committed)
        assertEquals(0, controller.state.value)
    }

    @Test fun constructionWithCancelledParentStartsClosedWithoutRetainingChildren() = runTest(dispatcher) {
        val parent = newParent().also { it.cancel() }

        val controller = PageController<Int, String>(1, scope(parent))

        assertEquals(1, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
        assertThrows(IllegalStateException::class.java) { controller.submit {} }
        assertFalse(parent.children.any())
    }

    @Test fun constructionRequiresAParentJob() = runTest(dispatcher) {
        val parentless = object : CoroutineScope { override val coroutineContext = EmptyCoroutineContext }

        assertThrows(IllegalArgumentException::class.java) { PageController<Int, String>(0, parentless) }
    }

    @Test fun mainThreadOperationsRejectBackgroundCallsButHandleCancellationWorks() = runTest(dispatcher) {
        val controller = controller()
        val handle = controller.submit { awaitCancellation() }
        runCurrent()

        val failures = withContext(Dispatchers.Default) {
            val values = listOf(
                runCatching { PageController<Int, String>(0, scope(newParent())) }.exceptionOrNull(),
                runCatching { controller.updateState { 1 } }.exceptionOrNull(),
                runCatching { controller.submit {} }.exceptionOrNull(),
                runCatching { controller.close() }.exceptionOrNull(),
            )
            handle.cancel()
            values
        }
        runCurrent()

        assertTrue(failures.all { it is IllegalStateException })
        assertTrue(handle.job.isCancelled)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun closingDuringTaskReductionPreventsLateCommit() = runTest(dispatcher) {
        val controller = controller()
        var accepted = true
        controller.submit { accepted = it.updateState { controller.close(); 3 } }

        runCurrent()

        assertFalse(accepted)
        assertEquals(0, controller.state.value)
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun manyCompletedShortLivedKeysDoNotAppearInFutureSnapshots() = runTest(dispatcher) {
        val controller = controller()
        repeat(200) { index -> controller.submit("key-$index") {} }
        runCurrent()

        assertTrue(controller.tasks.value.activeByKey.isEmpty())
        val next = controller.submit("next") { awaitCancellation() }
        runCurrent()
        assertEquals(mapOf("next" to 1), controller.tasks.value.activeByKey)
        next.cancel()
        runCurrent()
        assertTrue(controller.tasks.value.activeByKey.isEmpty())
    }

    @Test fun clearingActualViewModelStoreClosesControllerAndCancelsItsTasks() = runTest(dispatcher) {
        val owner = Owner()
        val store = ViewModelStore().also { it.put("page", owner) }
        val handle = owner.controller.submit { awaitCancellation() }
        runCurrent()

        store.clear()
        runCurrent()

        assertTrue(handle.job.isCancelled)
        assertTrue(owner.controller.tasks.value.activeByKey.isEmpty())
        assertThrows(IllegalStateException::class.java) { owner.controller.submit {} }
    }

    private fun controller() = PageController<Int, String>(0, scope(newParent()))

    private fun newParent() = SupervisorJob().also { parents += it }

    private fun scope(parent: Job) = CoroutineScope(parent + dispatcher + CoroutineExceptionHandler { _, error -> uncaught += error })

    private fun PageController<Int, String>.submit(
        key: String = "work",
        policy: TaskPolicy = TaskPolicy.PARALLEL,
        onFailure: (Exception) -> Unit = { throw AssertionError("非预期业务失败", it) },
        block: suspend (TaskContext<Int, String>) -> Unit,
    ) = launchTask(key, policy, TaskFailure { _, error -> onFailure(error) }, PageTask { block(it) })

    private class Owner : ViewModel() {
        val controller = PageController<Int, String>(0, viewModelScope)
    }
}
