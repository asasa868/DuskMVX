package com.lzq.dawn.init

import com.lzq.dawn.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 显式配置的事务、幂等与并发契约；故障由边界端口注入，不改全局静态字段。 */
class DawnInitializationStateTest {
    private class Backend : InitializationBackend<Any> {
        override var application: Any? = null
        override var debugEnabled = true
        override var logEnabled: Boolean? = null
        var registrations = 0
        var applies = 0
        var logApplies = 0
        var legacyCalls = 0
        var failPrepare = false
        var failApply = false
        var failUndo = false
        var duringPrepare: (() -> Unit)? = null
        var duringApply: (() -> Unit)? = null
        var duringUndo: (() -> Unit)? = null
        override fun prepare(host: Any, journal: InitializationJournal) {
            if (application === host) return
            val previous = application
            journal.onRollback { application = previous }
            application = host
            journal.onRollback { registrations--; duringUndo?.invoke(); if (failUndo) error("private rollback detail") }
            registrations++
            duringPrepare?.invoke()
            if (failPrepare) error("private preparation detail")
        }
        override fun apply(configuration: DawnConfiguration, journal: InitializationJournal) {
            val oldDebug = debugEnabled
            val oldLog = logEnabled
            journal.onRollback { debugEnabled = oldDebug; logEnabled = oldLog }
            debugEnabled = configuration.core.debug
            configuration.logging?.let { logEnabled = it.enabled; logApplies++ }
            applies++
            duringApply?.invoke()
            if (failApply) error("private log detail")
        }
        override fun legacy(host: Any, isDebug: Boolean) {
            legacyCalls++
            if (application == null) { application = host; registrations++; return }
            if (application === host) return
            application = host
            debugEnabled = isDebug
            logEnabled = isDebug
        }
        override fun processRole(host: Any) = DawnProcessRole.MAIN
    }

    @Test fun defaultsAreIndependentAndDisabled() {
        assertEquals(cfg(false, false), cfg())
        assertEquals(cfg(true, false), cfg(debugEnabled = true))
        assertEquals(cfg(false, true), cfg(logEnabled = true))
    }

    @Test fun freshSnapshotDoesNotPrepareOrReadHostServices() {
        val b = Backend(); val state = DawnInitializationState(b)
        val snapshot = state.snapshot()
        assertFalse(snapshot.bound); assertNull(snapshot.committedConfiguration)
        assertNull(snapshot.currentLogEnabled); assertNull(snapshot.lastResult)
        assertEquals(DawnInitializationSource.NONE, snapshot.source)
        assertEquals(DawnProcessRole.UNKNOWN, snapshot.processRole)
        assertEquals(0, b.registrations); assertEquals(0, b.applies); assertEquals(0, b.legacyCalls)
    }

    @Test fun firstExplicitCallAppliesWholeConfigurationOnce() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(host, cfg(true, false)))
        val s = state.snapshot()
        assertTrue(s.bound); assertTrue(s.debugEnabled); assertEquals(false, s.currentLogEnabled)
        assertEquals(cfg(true, false), s.committedConfiguration)
        assertEquals(DawnInitializationSource.EXPLICIT, s.source)
        assertEquals(DawnProcessRole.MAIN, s.processRole)
        assertEquals(true, s.lifecycleRegistered); assertEquals(1, b.registrations); assertEquals(1, b.applies)
    }

    @Test fun sameConfigurationIsIdempotent() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg())
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, state.initialize(host, cfg()))
        assertEquals(1, b.registrations); assertEquals(1, b.applies)
    }

    @Test fun externalLogWriteIsObservedAndNotUndoneByIdempotence() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg(false, false)); b.logEnabled = true
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, state.initialize(host, cfg()))
        assertEquals(cfg(), state.snapshot().committedConfiguration)
        assertEquals(true, state.snapshot().currentLogEnabled); assertEquals(1, b.applies)
    }

    @Test fun sameHostDifferentConfigurationConflictsWithoutMutation() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg())
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, state.initialize(host, cfg(true, true)))
        assertFalse(b.debugEnabled); assertEquals(false, b.logEnabled); assertEquals(1, b.applies)
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, state.snapshot().lastResult)
    }

    @Test fun differentHostUsesReferenceIdentity() {
        data class Host(val key: String)
        val b = Backend(); val state = DawnInitializationState(b); val first = Host("same")
        state.initialize(first, cfg())
        assertEquals(DawnInitializationResult.HOST_CONFLICT, state.initialize(Host("same"), cfg()))
        assertSame(first, b.application); assertEquals(1, b.applies)
    }

    @Test fun automaticThenExplicitKeepsRegistration() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.legacy(host, true, DawnInitializationSource.AUTOMATIC)
        assertEquals(DawnInitializationSource.AUTOMATIC, state.snapshot().source)
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(host, cfg()))
        assertEquals(1, b.registrations); assertEquals(DawnInitializationSource.EXPLICIT, state.snapshot().source)
    }

    @Test fun explicitThenAutomaticCannotOverwriteIt() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg())
        state.legacy(host, true, DawnInitializationSource.AUTOMATIC)
        assertFalse(b.debugEnabled); assertEquals(false, b.logEnabled); assertEquals(0, b.legacyCalls)
        assertEquals(DawnInitializationSource.EXPLICIT, state.snapshot().source)
    }

    @Test fun oldEntryDifferentHostAfterExplicitReturnsWithoutThrowing() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg())
        state.legacy(Any(), true, DawnInitializationSource.LEGACY)
        assertSame(host, b.application); assertEquals(DawnInitializationResult.HOST_CONFLICT, state.snapshot().lastResult)
        assertEquals(0, b.legacyCalls)
    }

    @Test fun legacyOnlyKeepsFirstRepeatedAndChangedHostBranches() {
        val b = Backend(); val state = DawnInitializationState(b); val first = Any(); val second = Any()
        state.legacy(first, false, DawnInitializationSource.LEGACY); assertTrue(b.debugEnabled)
        state.legacy(first, false, DawnInitializationSource.LEGACY); assertTrue(b.debugEnabled)
        state.legacy(second, false, DawnInitializationSource.LEGACY); assertFalse(b.debugEnabled)
        assertSame(second, b.application); assertNull(state.snapshot().committedConfiguration)
    }

    @Test fun explicitCannotReplaceAnAutomaticallyBoundHost() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.legacy(host, true, DawnInitializationSource.AUTOMATIC)
        assertEquals(DawnInitializationResult.HOST_CONFLICT, state.initialize(Any(), cfg()))
        assertSame(host, b.application); assertEquals(0, b.applies)
    }

    @Test fun preparationFailureRollsBackNewBindingAndRegistration() {
        val b = Backend().apply { failPrepare = true }; val state = DawnInitializationState(b)
        assertEquals(DawnInitializationResult.INITIALIZATION_FAILED, state.initialize(Any(), cfg()))
        assertNull(b.application); assertEquals(0, b.registrations); assertNull(b.logEnabled); assertTrue(b.debugEnabled)
        assertFalse(state.snapshot().bound); assertNull(state.snapshot().committedConfiguration)
    }

    @Test fun logFailureRollsBackAllAttemptOwnedChanges() {
        val b = Backend().apply { failApply = true }; val state = DawnInitializationState(b)
        assertEquals(DawnInitializationResult.INITIALIZATION_FAILED, state.initialize(Any(), cfg()))
        assertNull(b.application); assertEquals(0, b.registrations); assertNull(b.logEnabled); assertTrue(b.debugEnabled)
        assertNull(state.snapshot().committedConfiguration)
    }

    @Test fun failurePreservesPriorAutomaticBindingAndSettings() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.legacy(host, true, DawnInitializationSource.AUTOMATIC); b.logEnabled = true; b.failApply = true
        assertEquals(DawnInitializationResult.INITIALIZATION_FAILED, state.initialize(host, cfg()))
        assertSame(host, b.application); assertEquals(1, b.registrations); assertEquals(true, b.logEnabled)
        assertTrue(b.debugEnabled); assertEquals(DawnInitializationSource.AUTOMATIC, state.snapshot().source)
    }

    @Test fun rollbackRunsAllActionsAndFailureIsStickyAndSanitized() {
        val b = Backend().apply { failPrepare = true; failUndo = true }; val state = DawnInitializationState(b)
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, state.initialize(Any(), cfg()))
        assertNull(b.application); assertTrue(state.snapshot().rollbackFailed)
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, state.initialize(Any(), cfg()))
        assertFalse(state.snapshot().toString().contains("private"))
    }

    @Test fun aCompletelyRolledBackFailureCanBeRetried() {
        val b = Backend().apply { failApply = true }; val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg()); b.failApply = false
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(host, cfg()))
        assertEquals(1, b.registrations)
    }

    @Test fun snapshotDuringPreparationDoesNotAnnounceSuccess() {
        val b = Backend(); val state = DawnInitializationState(b)
        b.duringApply = { val s = state.snapshot(); assertTrue(s.initializationInProgress); assertNull(s.committedConfiguration) }
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(Any(), cfg()))
        assertFalse(state.snapshot().initializationInProgress)
    }

    @Test fun preparationAndRollbackRunWithoutHoldingTheStateLock() {
        val b = Backend(); val state = DawnInitializationState(b); val pool = Executors.newSingleThreadExecutor()
        try {
            b.duringPrepare = { assertTrue(pool.submit<Boolean> { state.snapshot().initializationInProgress }.get(5, TimeUnit.SECONDS)) }
            b.duringUndo = { assertTrue(pool.submit<Boolean> { state.snapshot().initializationInProgress }.get(5, TimeUnit.SECONDS)) }
            b.failPrepare = true
            assertEquals(DawnInitializationResult.INITIALIZATION_FAILED, state.initialize(Any(), cfg()))
        } finally { pool.shutdownNow() }
    }

    @Test fun reentrantInitializationReturnsInProgressWithoutDeadlockOrFalseSuccess() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        b.duringPrepare = { assertEquals(DawnInitializationResult.IN_PROGRESS, state.initialize(host, cfg())) }
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(host, cfg()))
        assertEquals(DawnInitializationResult.APPLIED, state.snapshot().lastResult)
    }

    @Test fun sameConfigurationRaceAppliesOnce() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any(); val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(8)
        try {
            val results = (1..8).map { pool.submit<DawnInitializationResult> { start.await(); state.initialize(host, cfg()) } }
            start.countDown(); val values = results.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1, values.count { it == DawnInitializationResult.APPLIED })
            assertEquals(7, values.count { it == DawnInitializationResult.ALREADY_APPLIED })
            assertEquals(1, b.registrations); assertEquals(1, b.applies)
        } finally { pool.shutdownNow() }
    }

    @Test fun conflictingConfigurationRaceHasOneCompleteWinner() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any(); val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val configurations = listOf(cfg(false, true), cfg(true, false))
            val results = configurations.map { c -> pool.submit<DawnInitializationResult> { start.await(); state.initialize(host, c) } }
            start.countDown(); val values = results.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(setOf(DawnInitializationResult.APPLIED, DawnInitializationResult.CONFIGURATION_CONFLICT), values.toSet())
            val winner = configurations[values.indexOf(DawnInitializationResult.APPLIED)]
            assertEquals(winner, state.snapshot().committedConfiguration)
            assertEquals(winner.core.debug, b.debugEnabled); assertEquals(winner.logging?.enabled, b.logEnabled)
        } finally { pool.shutdownNow() }
    }

    @Test fun automaticAndExplicitRaceKeepsExplicitConfigurationAndSingleRegistration() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any(); val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val automatic = pool.submit { start.await(); state.legacy(host, true, DawnInitializationSource.AUTOMATIC) }
            val explicit = pool.submit<DawnInitializationResult> { start.await(); state.initialize(host, cfg()) }
            start.countDown(); automatic.get(10, TimeUnit.SECONDS)
            assertEquals(DawnInitializationResult.APPLIED, explicit.get(10, TimeUnit.SECONDS))
            assertEquals(1, b.registrations); assertFalse(b.debugEnabled); assertEquals(false, b.logEnabled)
        } finally { pool.shutdownNow() }
    }

    @Test fun coreOnlyDoesNotApplyLoggingOrOverwriteAnExistingLogSwitch() {
        val b = Backend().apply { logEnabled = true }; val state = DawnInitializationState(b); val host = Any()
        assertEquals(DawnInitializationResult.APPLIED, state.initialize(host, coreOnly()))
        assertEquals(0, b.logApplies); assertEquals(true, b.logEnabled)
        assertNull(state.snapshot().committedConfiguration!!.logging)
        assertEquals(true, state.snapshot().currentLogEnabled)
    }
    @Test fun addingLoggingToCommittedCoreOnlyIsAConflictBeforeEffects() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, coreOnly())
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, state.initialize(host, cfg()))
        assertEquals(0, b.logApplies); assertNull(b.logEnabled)
        assertEquals(coreOnly(), state.snapshot().committedConfiguration)
    }
    @Test fun removingInstalledLoggingIsAlsoAConfigurationConflict() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any()
        state.initialize(host, cfg())
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, state.initialize(host, coreOnly()))
        assertEquals(1, b.logApplies); assertEquals(cfg(), state.snapshot().committedConfiguration)
    }
    @Test fun pluginSetRaceHasOneCompleteWinner() {
        val b = Backend(); val state = DawnInitializationState(b); val host = Any(); val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val configurations = listOf(coreOnly(), cfg())
            val results = configurations.map { c -> pool.submit<DawnInitializationResult> { start.await(); state.initialize(host, c) } }
            start.countDown(); val values = results.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(setOf(DawnInitializationResult.APPLIED, DawnInitializationResult.CONFIGURATION_CONFLICT), values.toSet())
            val winner = configurations[values.indexOf(DawnInitializationResult.APPLIED)]
            assertEquals(winner, state.snapshot().committedConfiguration)
            assertEquals(if (winner.logging == null) 0 else 1, b.logApplies)
            assertEquals(1, b.registrations)
        } finally { pool.shutdownNow() }
    }
}
