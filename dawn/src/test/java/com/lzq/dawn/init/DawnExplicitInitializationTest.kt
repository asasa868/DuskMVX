package com.lzq.dawn.init

import android.app.Application
import android.content.Context
import com.lzq.dawn.*
import com.lzq.dawn.util.log.LogClass
import com.lzq.dawn.util.log.LogUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 真实 Application、日志监听器与临时文件上的契约，不以调试字段代替日志行为。 */
@RunWith(FreshInitializationTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = DawnExplicitInitializationTest.RecordingApplication::class)
class DawnExplicitInitializationTest {
    class RecordingApplication : Application() {
        var registrations = 0
        var removals = 0
        var failRegistration = false
        var failRemoval = false
        override fun registerActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks) {
            super.registerActivityLifecycleCallbacks(callback); registrations++
            if (failRegistration) error("host private registration detail")
        }
        override fun unregisterActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks) {
            super.unregisterActivityLifecycleCallbacks(callback); removals++
            if (failRemoval) error("host private removal detail")
        }
    }
    private class AttachedApplication(context: Context) : Application() {
        init { attachBaseContext(context) }
    }
    private class BrokenLogApplication(context: Context) : Application() {
        init { attachBaseContext(context) }
        override fun getFilesDir(): File = error("private directory failure")
        override fun getExternalFilesDir(type: String?): File? = null
    }
    private val host get() = RuntimeEnvironment.getApplication() as RecordingApplication

    @Test fun firstExplicitDefaultsAreFalseAndDoNotInstallCrashHandler() {
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host))
        assertSame(host, DawnBridge.app); assertFalse(DawnBridge.isDebug)
        assertNull(DuskMVX.snapshot().currentLogEnabled)
        assertSame(handler, Thread.getDefaultUncaughtExceptionHandler()); assertEquals(1, host.registrations)
    }

    @Test fun legacyFirstRepeatedAndSwitchBehaviorIsUnchanged() {
        DawnBridge.init(host, false); assertTrue(DawnBridge.isDebug)
        DawnBridge.init(host, false); assertTrue(DawnBridge.isDebug); assertEquals(1, host.registrations)
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        try {
            val next = AttachedApplication(host); DawnBridge.init(next, false)
            assertSame(next, DawnBridge.app); assertFalse(DawnBridge.isDebug); assertEquals(1, host.removals)
        } finally { Thread.setDefaultUncaughtExceptionHandler(handler) }
    }

    @Test fun legacyNullStillReturnsAndDoesNotConfigure() {
        val before = DuskMVX.snapshot()
        DawnBridge.init(null)
        assertEquals(before, DuskMVX.snapshot())
    }

    @Test fun automaticBindingThenExplicitDoesNotRegisterAgain() {
        DawnInitializationRuntime.bindAutomatically(host)
        assertEquals(DawnInitializationSource.AUTOMATIC, DuskMVX.snapshot().source)
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host, cfg(true, false)))
        assertEquals(1, host.registrations); assertTrue(DawnBridge.isDebug)
        assertEquals(false, DuskMVX.snapshot().currentLogEnabled)
    }

    @Test fun explicitThenAutomaticAndLegacyDoNotOverwriteOrInstallHandler() {
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        DuskMVX.initialize(host)
        DawnInitializationRuntime.bindAutomatically(host); DawnBridge.init(host, true); DawnBridge.init(Application(), true)
        assertSame(host, DawnBridge.app); assertFalse(DawnBridge.isDebug); assertEquals(1, host.registrations)
        assertSame(handler, Thread.getDefaultUncaughtExceptionHandler())
        assertEquals(DawnInitializationResult.HOST_CONFLICT, DuskMVX.snapshot().lastResult)
    }

    @Test fun preparationFailureUndoesPartialPlatformRegistration() {
        host.failRegistration = true
        assertEquals(DawnInitializationResult.INITIALIZATION_FAILED, DuskMVX.initialize(host))
        assertFalse(DuskMVX.snapshot().bound); assertEquals(1, host.removals)
        assertNull(DuskMVX.snapshot().committedConfiguration)
        host.failRegistration = false
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host))
        assertEquals(2, host.registrations)
    }

    @Test fun platformRollbackFailureIsSanitizedAndPreventsUnsafeRetry() {
        host.failRegistration = true; host.failRemoval = true
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, DuskMVX.initialize(host))
        val snapshot = DuskMVX.snapshot()
        assertTrue(snapshot.rollbackFailed); assertNull(snapshot.lifecycleRegistered)
        assertFalse(snapshot.toString().contains("private"))
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, DuskMVX.initialize(host))
    }

    @Test fun failedLogClassPreparationIsNotReportedAsRecoverableOrSuccessful() {
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, DuskMVX.initialize(BrokenLogApplication(host), cfg()))
        val snapshot = DuskMVX.snapshot()
        assertTrue(snapshot.rollbackFailed); assertFalse(snapshot.bound); assertNull(snapshot.committedConfiguration)
        assertFalse(snapshot.toString().contains("private"))
        assertEquals(DawnInitializationResult.ROLLBACK_FAILED, DuskMVX.initialize(host))
    }

    @Test fun snapshotBeforeInitializationHasNoLogsPathsRegistrationsOrCrashChanges() {
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        val logs = ShadowLog.getLogs().size
        val files = host.filesDir.walkTopDown().map { it.relativeTo(host.filesDir).path }.toList()
        repeat(3) {
            val s = DuskMVX.snapshot()
            assertFalse(s.bound); assertNull(s.currentLogEnabled); assertNull(s.committedConfiguration)
            assertEquals(DawnProcessRole.UNKNOWN, s.processRole)
            val value = s.toString()
            assertFalse(value.contains(host.packageName)); assertFalse(value.contains(host.filesDir.path))
            assertFalse(value.contains(host.javaClass.name))
        }
        assertEquals(0, host.registrations); assertSame(handler, Thread.getDefaultUncaughtExceptionHandler())
        assertEquals(logs, ShadowLog.getLogs().size)
        assertEquals(files, host.filesDir.walkTopDown().map { it.relativeTo(host.filesDir).path }.toList())
    }

    @Test fun logEnableAndDisableAreIndependentOfDebugAndPreserveConfiguration() {
        DawnBridge.init(host)
        val messages = mutableListOf<String>()
        val directory = File(host.filesDir, "explicit-logging")
        val configuration = LogUtils.Config().setDir(directory).setGlobalTag("kept-tag")
            .setLogHeadSwitch(false).setBorderSwitch(false).setSingleTagSwitch(false)
            .setOnConsoleOutputListener(object : LogClass.OnConsoleOutputListener {
                override fun onConsoleOutput(type: Int, tag: String?, content: String?) {
                    assertEquals("kept-tag", tag); messages.add(content.orEmpty())
                }
            })
        LogUtils.init(configuration)
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host, cfg(false, true)))
        LogUtils.d("before-disable-unique")
        assertTrue(messages.any { it.contains("before-disable-unique") }); assertFalse(DawnBridge.isDebug)
        configuration.setLogSwitch(false)
        LogUtils.d("after-disable-unique")
        assertFalse(messages.any { it.contains("after-disable-unique") })
        assertEquals(cfg(false, true), DuskMVX.snapshot().committedConfiguration)
        assertEquals(false, DuskMVX.snapshot().currentLogEnabled)
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, DuskMVX.initialize(host, cfg(false, true)))
        assertFalse(configuration.isLogSwitch); assertEquals(directory.path + File.separator, configuration.dir)
    }

    @Test fun explicitDisableStopsConsoleOrdinaryFileAndExplicitFileSubmissions() {
        DawnBridge.init(host)
        val messages = mutableListOf<String>()
        val directory = File(host.filesDir, "file-observation")
        val observed = CountDownLatch(2)
        val config = LogUtils.Config().setDir(directory).setLogHeadSwitch(false).setBorderSwitch(false)
            .setSingleTagSwitch(false).setLog2FileSwitch(true)
            .setOnConsoleOutputListener(object : LogClass.OnConsoleOutputListener {
                override fun onConsoleOutput(type: Int, tag: String?, content: String?) { messages.add(content.orEmpty()) }
            }).setOnFileOutputListener(object : LogClass.OnFileOutputListener {
                override fun onFileOutput(filePath: String?, content: String?) { observed.countDown() }
            })
        LogUtils.init(config)
        // 本例只观测日志总开关；预建日志文件，不把 ROM 头信息探测混入异步完成条件。
        File(LogUtils.currentLogFilePath).apply { parentFile!!.mkdirs(); writeText("") }
        LogUtils.d("accepted-console-and-file-unique"); LogUtils.file("accepted-explicit-file-unique")
        assertTrue("file callbacks missing: " + ShadowLog.getLogs().takeLast(8), observed.await(10, TimeUnit.SECONDS))
        drainLogExecutor()
        val before = directory.walkTopDown().filter { it.isFile }.associate { it.name to it.readBytes().toList() }
        assertTrue(before.isNotEmpty()); assertTrue(messages.any { it.contains("accepted-console-and-file-unique") })
        val accepted = directory.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertTrue(accepted.contains("accepted-console-and-file-unique"))
        assertTrue(accepted.contains("accepted-explicit-file-unique"))
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host, cfg(true, false)))
        LogUtils.d("denied-console-and-file-unique"); LogUtils.file("denied-explicit-file-unique")
        drainLogExecutor()
        assertFalse(messages.any { it.contains("denied-") })
        assertEquals(before, directory.walkTopDown().filter { it.isFile }.associate { it.name to it.readBytes().toList() })
        assertTrue(DawnBridge.isDebug); assertEquals(false, DuskMVX.snapshot().currentLogEnabled)
    }

    @Test fun snapshotCopiesDoNotModifyCommittedStateAndDoNotEmitLogs() {
        DuskMVX.initialize(host)
        val logs = ShadowLog.getLogs().size
        val original = DuskMVX.snapshot()
        val altered = original.copy(committedConfiguration = cfg(true, true))
        assertNotEquals(altered, original); assertEquals(original, DuskMVX.snapshot())
        assertEquals(logs, ShadowLog.getLogs().size)
    }

    @Test fun scopedLogRollbackRestoresOnlyItsOwnChange() {
        DawnBridge.init(host)
        val config = LogUtils.Config(); LogUtils.init(config)
        val undo = LogUtils.applyInitializationSwitch(false)
        assertFalse(config.isLogSwitch); undo(); assertTrue(config.isLogSwitch)
        val secondUndo = LogUtils.applyInitializationSwitch(false)
        config.setLogSwitch(false)
        secondUndo()
        assertFalse(config.isLogSwitch)
    }

    @Test fun scopedRollbackDoesNotReplaceExternallyInstalledLogConfiguration() {
        DawnBridge.init(host)
        val original = LogUtils.Config(); LogUtils.init(original)
        val undo = LogUtils.applyInitializationSwitch(false)
        val replacement = LogUtils.Config().setGlobalTag("external-config"); LogUtils.init(replacement)
        undo()
        assertEquals(replacement.isLogSwitch, DuskMVX.snapshot().currentLogEnabled)
        assertEquals("external-config", replacement.globalTag)
    }

    private fun drainLogExecutor() {
        // 只排空已知异步日志队列；不靠睡眠推断“没有日志”。
        val field = LogUtils::class.java.getDeclaredField("EXECUTOR").apply { isAccessible = true }
        (field.get(null) as java.util.concurrent.ExecutorService).submit {}.get(10, TimeUnit.SECONDS)
    }

    @Test fun coreOnlySucceedsWithAHostThatWouldFailLogPreparation() {
        val application = BrokenLogApplication(host)
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(application) { install(Core) { debug = false } })
        val snapshot = DuskMVX.snapshot()
        assertTrue(snapshot.bound); assertNull(snapshot.currentLogEnabled); assertNull(snapshot.committedConfiguration!!.logging)
        assertEquals(setOf(DawnPluginKey.CORE), snapshot.committedConfiguration!!.pluginKeys)
    }
    @Test fun coreOnlyDoesNotChangeAlreadyPreparedLogging() {
        DawnBridge.init(host)
        val messages = mutableListOf<String>()
        val logConfig = LogUtils.Config().setLogHeadSwitch(false).setGlobalTag("kept").setBorderSwitch(false)
            .setOnConsoleOutputListener(object : LogClass.OnConsoleOutputListener {
                override fun onConsoleOutput(type: Int, tag: String?, content: String?) { messages.add(content.orEmpty()) }
            })
        LogUtils.init(logConfig)
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host) { install(Core) { debug = false } })
        LogUtils.d("existing-log-still-enabled")
        assertTrue(messages.any { it.contains("existing-log-still-enabled") })
        assertTrue(logConfig.isLogSwitch); assertFalse(DawnBridge.isDebug)
        assertNull(DuskMVX.snapshot().committedConfiguration!!.logging)
        assertEquals(true, DuskMVX.snapshot().currentLogEnabled)
    }
    @Test fun duplicatePluginConfigurationHasNoRuntimeSideEffects() {
        val before = DuskMVX.snapshot(); var secondRan = false
        assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(host) { install(Logging) { enabled = true }; install(Logging) { secondRan = true } }
        }
        assertFalse(secondRan); assertEquals(before, DuskMVX.snapshot()); assertEquals(0, host.registrations)
    }
    @Test fun theWholeConfigurationBlockFinishesBeforeAnyCoreOrLogInstallation() {
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host) {
            install(Logging) { enabled = false }
            assertFalse(DuskMVX.snapshot().bound); assertNull(DuskMVX.snapshot().currentLogEnabled)
            assertEquals(0, host.registrations)
            install(Core) { debug = true }
        })
        assertTrue(DawnBridge.isDebug); assertEquals(false, DuskMVX.snapshot().currentLogEnabled)
    }
    @Test fun equalValuesFromDifferentDslBlocksAreIdempotent() {
        assertEquals(DawnInitializationResult.APPLIED, DuskMVX.initialize(host) { install(Logging) { enabled = true } })
        assertEquals(DawnInitializationResult.ALREADY_APPLIED, DuskMVX.initialize(host) { install(Logging) { enabled = true } })
        assertEquals(1, host.registrations)
    }
    @Test fun addingLoggingAfterCoreOnlyConflictsWithoutPreparingIt() {
        DuskMVX.initialize(host)
        assertEquals(DawnInitializationResult.CONFIGURATION_CONFLICT, DuskMVX.initialize(host) { install(Logging) { enabled = false } })
        assertNull(DuskMVX.snapshot().currentLogEnabled); assertNull(DuskMVX.snapshot().committedConfiguration!!.logging)
    }
}
