/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:20
 * @version 2.0.0
 * @description: 初始化引擎行为测试
 *
 * 覆盖默认全装、宿主覆盖、整件替换、禁装、手动模式、冻结期校验、依赖排序、
 * 环依赖、事务回滚、两阶段隐私激活、并发幂等与多进程隔离。
 */
package com.lzq.dusk.core.plugin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.plugin.ProcessPolicy
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.support.RecordingPlugin
import com.lzq.dusk.support.TestConfig
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskInitializationEngineTest {
    private lateinit var application: Application
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNavigationRuntime.reset()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskNavigationRuntime.reset()
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun publicResolveFallsBackDuringDslBeforeCoreInstall() {
        val key = DuskErrorKey("dusk_text_action_cancel")
        val localized = DuskErrorText.resolve(application, key)
        val executor = Executors.newSingleThreadExecutor()
        try {
            assertEquals(key.value, DuskErrorText.resolve(key = key))
            val snapshot = DuskMVX.initialize(application) {
                autoInstallDefaults = false
                assertNotEquals(key.value, localized)
                assertEquals(localized, DuskErrorText.resolve(application, key))
                assertEquals(key.value, executor.submit<String> { DuskErrorText.resolve(key = key) }
                    .get(5, TimeUnit.SECONDS))
                assertEquals(key.value, DuskErrorText.resolve(key = key))
                install(CorePlugin)
            }
            assertTrue(snapshot.isInitialized)
            assertEquals(localized, DuskErrorText.resolve(key = key))
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun publicResolveFallsBackInPluginConfigFactoryAndHostConfigure() {
        val key = DuskErrorKey("dusk_text_action_cancel")
        val observed = mutableListOf<String>()
        val delegate = RecordingPlugin("configProbe", log = mutableListOf())
        val plugin = object : DuskPlugin<TestConfig> by delegate {
            override fun createConfig(): TestConfig {
                observed += DuskErrorText.resolve(key = key)
                return delegate.createConfig()
            }
        }
        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(plugin) { observed += DuskErrorText.resolve(key = key) }
        }
        assertEquals(listOf(key.value, key.value), observed)
    }

    @Test
    fun failedValidationKeepsDiagnosticIdsAndDoesNotLeakContextToEscapedBuilder() {
        val mismatch = DuskErrorKey("dusk_error_plugin_replace_id_mismatch")
        val dependency = DuskErrorKey("dusk_error_plugin_dependency_unregistered")
        val key = DuskErrorKey("dusk_text_action_cancel")
        val missing = RecordingPlugin("probe-owner", dependencies = setOf("probe-dependency"), log = mutableListOf())
        lateinit var escaped: DuskConfiguration.Builder
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                escaped = this
                autoInstallDefaults = false
                val immediate = assertThrows(IllegalArgumentException::class.java) { replace("probe-target", missing) }
                assertEquals("dusk_error_plugin_replace_id_mismatch: probe-target, probe-owner", immediate.message)
                val independent = assertThrows(IllegalArgumentException::class.java) {
                    DuskConfiguration.Builder().replace("probe-target", missing)
                }
                assertEquals(mismatch.value, independent.message)
                assertEquals(mismatch.value, DuskErrorText.resolve(null, mismatch, "probe-target", "probe-owner"))
                install(missing)
            }
        }
        assertEquals("dusk_error_plugin_dependency_unregistered: probe-owner, probe-dependency", error.message)
        assertFalse(DuskMVX.snapshot().isInitialized)
        assertEquals(key.value, DuskErrorText.resolve(key = key))
        val repeated = assertThrows(IllegalArgumentException::class.java) { escaped.build() }
        assertEquals(dependency.value, repeated.message)
        assertTrue(DuskMVX.initialize(application) {
            assertEquals(key.value, DuskErrorText.resolve(key = key))
            autoInstallDefaults = false
            install(CorePlugin)
        }.isInitialized)
    }

    @Test
    fun cycleDiagnosticKeepsTheWholeClosedPathWithoutItsLeadingDependent() {
        val dependent = RecordingPlugin("path-prefix", dependencies = setOf("cycle-a"), log = mutableListOf())
        val first = RecordingPlugin("cycle-a", dependencies = setOf("cycle-b"), log = mutableListOf())
        val second = RecordingPlugin("cycle-b", dependencies = setOf("cycle-a"), log = mutableListOf())
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(dependent)
                install(first)
                install(second)
            }
        }
        assertEquals("dusk_error_plugin_dependency_cycle: cycle-a -> cycle-b -> cycle-a", error.message)
    }

    @Test
    fun independentBuilderKeepsItsOwnResolutionBeforeAndAfterCoreInstall() {
        val mismatch = DuskErrorKey("dusk_error_plugin_replace_id_mismatch")
        val other = RecordingPlugin("violet-72", log = mutableListOf())
        val builder = DuskConfiguration.Builder()
        fun failedReplacement() = assertThrows(IllegalArgumentException::class.java) {
            builder.replace("amber-41", other)
        }.message

        assertEquals(mismatch.value, failedReplacement())
        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin)
        }
        val localized = DuskErrorText.resolve(application, mismatch, "amber-41", "violet-72")
        assertNotEquals(mismatch.value, localized)
        assertEquals(localized, failedReplacement())
    }

    @Test
    fun immediateFailureReleasesBuilderAndAllowsRetryOnTheSameThread() {
        lateinit var escaped: DuskConfiguration.Builder
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                escaped = this
                disable(" ")
            }
        }
        assertEquals("dusk_error_plugin_disable_id_required", error.message)
        val other = RecordingPlugin("violet-72", log = mutableListOf())
        val repeated = assertThrows(IllegalArgumentException::class.java) { escaped.replace("amber-41", other) }
        assertEquals("dusk_error_plugin_replace_id_mismatch", repeated.message)
        assertEquals(null, DuskErrorText.localizedApplicationContext())
        assertTrue(DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin)
        }.isInitialized)
    }

    @Test
    fun defaultInitializationInstallsAllBuiltInPlugins() {
        val snapshot = DuskMVX.initialize(application)

        assertTrue(snapshot.isInitialized)
        assertFalse(snapshot.isDeferredActivated)
        val builtIns = listOf(
            BuiltInPluginIds.CORE,
            BuiltInPluginIds.LOGGING,
            BuiltInPluginIds.CRASH,
            BuiltInPluginIds.NETWORK,
            BuiltInPluginIds.STORAGE,
            BuiltInPluginIds.WEBVIEW,
            BuiltInPluginIds.WORK,
            BuiltInPluginIds.NAVIGATION,
            BuiltInPluginIds.AUTH,
            BuiltInPluginIds.MEDIA,
            BuiltInPluginIds.CAMERA,
            BuiltInPluginIds.DEBUG,
        )
        builtIns.forEach { id ->
            val plugin = snapshot.plugins.getValue(id)
            assertEquals(PluginSource.DEFAULT, plugin.source)
            assertEquals(PluginInstallState.INSTALLED, plugin.state)
            assertEquals(InitStage.STARTUP, plugin.stage)
            assertTrue("耗时必须非负：$id", plugin.durationMs >= 0L)
        }
        assertEquals(12, snapshot.plugins.values.count { it.state == PluginInstallState.INSTALLED })
        assertRedacted(snapshot)
    }

    @Test
    fun hostInstallOverridesDefaultConfigurationAndKeepsOthers() {
        val snapshot = DuskMVX.initialize(application) {
            install(CorePlugin) {
                debug = true
                toastEnabled = false
            }
            install(LoggingPlugin) { globalTag = "宿主标签" }
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.CORE).source)
        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.LOGGING).source)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.CRASH).source)
        assertTrue(DuskContainer.current().isDebug)
        assertFalse(DuskContainer.current().toastEnabled)
    }

    @Test
    fun hostReplaceTakesOverBuiltInImplementation() {
        val log = mutableListOf<String>()
        val replacement = RecordingPlugin(BuiltInPluginIds.CORE, log = log)
        val snapshot = DuskMVX.initialize(application) {
            replace(CorePlugin, replacement) { label = "自定义内核" }
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.CORE).source)
        assertEquals(listOf("install:${BuiltInPluginIds.CORE}"), log)
    }

    @Test
    fun manualModeReplaceStillInstallsReplacement() {
        val log = mutableListOf<String>()
        val replacement = RecordingPlugin(BuiltInPluginIds.CORE, log = log)

        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            replace(CorePlugin, replacement)
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.CORE).source)
        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.CORE).state)
        assertEquals(listOf("install:${BuiltInPluginIds.CORE}"), log)
    }

    @Test
    fun manualModeDisableDoesNotRecordPhantomDisabledPlugin() {
        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            disable(CrashPlugin)
        }

        assertTrue("手动模式未安装默认插件，不得出现禁用快照", snapshot.plugins.isEmpty())
    }

    @Test
    fun hostDisableRemovesBuiltInPlugin() {
        val snapshot = DuskMVX.initialize(application) { disable(CrashPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.CRASH).state)
        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.CORE).state)
        assertFalse(snapshot.pluginIdsWithState(PluginInstallState.INSTALLED).contains(BuiltInPluginIds.CRASH))
    }

    @Test
    fun manualModeInstallsOnlyHostPlugins() {
        val log = mutableListOf<String>()
        val custom = RecordingPlugin("custom", log = log)
        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(custom)
        }

        assertEquals(listOf("custom"), snapshot.plugins.keys.toList())
        assertEquals(PluginSource.HOST_CUSTOM, snapshot.plugins.getValue("custom").source)
        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue("custom").state)
        assertEquals(listOf("install:custom"), log)
    }

    @Test
    fun duplicateHostInstallFailsDuringFreeze() {
        val first = RecordingPlugin("dup", log = mutableListOf())
        val second = RecordingPlugin("dup", log = mutableListOf())

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(first)
                install(second)
            }
        }

        assertTrue(error.message!!.contains("dup"))
        assertEquals("dusk_error_plugin_duplicate_install: dup", error.message)
        assertFalse(DuskMVX.snapshot().isInitialized)
    }

    @Test
    fun installAndDisableSamePluginFailsDuringFreeze() {
        val plugin = RecordingPlugin("conflict", log = mutableListOf())

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(plugin)
                disable(plugin)
            }
        }

        assertTrue(error.message!!.contains("conflict"))
        assertEquals("dusk_error_plugin_install_disable_conflict: conflict", error.message)
        assertFalse(DuskMVX.snapshot().isInitialized)
    }

    @Test
    fun replaceRequiresMatchingIdentifier() {
        val mismatched = RecordingPlugin("other", log = mutableListOf())

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) { replace(CorePlugin, mismatched) }
        }

        assertTrue(error.message!!.contains("replace"))
        assertEquals("dusk_error_plugin_replace_id_mismatch: ${CorePlugin.id}, other", error.message)
    }

    @Test
    fun missingDependencyIsRejected() {
        val plugin = RecordingPlugin("needsMissing", dependencies = setOf("missing"), log = mutableListOf())

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(plugin)
            }
        }

        assertTrue(error.message!!.contains("missing"))
        assertEquals("dusk_error_plugin_dependency_unregistered: needsMissing, missing", error.message)
    }

    @Test
    fun dependenciesExecuteInTopologicalOrder() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("a", log = log)
        val second = RecordingPlugin("b", dependencies = setOf("a"), log = log)
        val third = RecordingPlugin("c", dependencies = setOf("a", "b"), log = log)

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(third)
            install(second)
            install(first)
        }

        assertEquals(listOf("install:a", "install:b", "install:c"), log)
    }

    @Test
    fun cyclicDependencyIsReportedWithPluginIdentifiers() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("cycleA", dependencies = setOf("cycleB"), log = log)
        val second = RecordingPlugin("cycleB", dependencies = setOf("cycleA"), log = log)

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(first)
                install(second)
            }
        }

        assertTrue(error.message!!.contains("cycleA"))
        assertTrue(error.message!!.contains("cycleB"))
        assertEquals("dusk_error_plugin_dependency_cycle: cycleA -> cycleB -> cycleA", error.message)
        assertTrue(log.isEmpty())
    }

    @Test
    fun startupDependencyMustNotCrossDeferredStage() {
        val log = mutableListOf<String>()
        val deferred = RecordingPlugin("late", stage = InitStage.DEFERRED, log = log)
        val startup = RecordingPlugin("early", dependencies = setOf("late"), log = log)

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(startup)
                install(deferred)
            }
        }

        assertTrue(error.message!!.contains("late"))
        assertEquals("dusk_error_plugin_startup_depends_on_deferred: early, late", error.message)
    }

    @Test
    fun failureRollsBackWholeStageInReverseOrder() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("a", log = log)
        val second = RecordingPlugin("b", dependencies = setOf("a"), log = log)
        val failing = RecordingPlugin(
            "c",
            dependencies = setOf("b"),
            log = log,
            installFailure = IllegalStateException("安装失败"),
        )

        val error = assertThrows(IllegalStateException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(failing)
                install(second)
                install(first)
            }
        }

        assertEquals("安装失败", error.message)
        assertEquals(
            listOf("install:a", "install:b", "install:c", "rollback:c", "rollback:b", "rollback:a"),
            log,
        )
        assertFalse(DuskMVX.snapshot().isInitialized)
    }

    @Test
    fun rollbackFailureIsSuppressedWithoutBlockingOthers() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("a", log = log, rollbackFailure = IllegalStateException("回滚失败"))
        val failing = RecordingPlugin(
            "b",
            dependencies = setOf("a"),
            log = log,
            installFailure = IllegalArgumentException("安装失败"),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(failing)
                install(first)
            }
        }

        assertEquals("安装失败", error.message)
        assertEquals(listOf("install:a", "install:b", "rollback:b", "rollback:a"), log)
        assertEquals(1, error.suppressed.size)
        assertEquals("回滚失败", error.suppressed.first().message)
    }

    @Test
    fun deferredPluginActivatesOnlyWhenExplicitlyRequested() {
        val log = mutableListOf<String>()
        val deferred = RecordingPlugin("privacy", stage = InitStage.DEFERRED, log = log)

        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(deferred)
        }

        assertEquals(PluginInstallState.PENDING_DEFERRED, snapshot.plugins.getValue("privacy").state)
        assertFalse(snapshot.isDeferredActivated)
        assertTrue(log.isEmpty())

        val activated = DuskMVX.activateDeferred()
        assertTrue(activated.isDeferredActivated)
        assertEquals(PluginInstallState.INSTALLED, activated.plugins.getValue("privacy").state)
        assertEquals(listOf("install:privacy"), log)

        val repeated = DuskMVX.activateDeferred()
        assertTrue(repeated.isDeferredActivated)
        assertEquals(listOf("install:privacy"), log)
    }

    @Test
    fun deferredFailureRollsBackOnlyDeferredStage() {
        val log = mutableListOf<String>()
        val startup = RecordingPlugin("boot", log = log)
        val deferred = RecordingPlugin(
            "privacy",
            stage = InitStage.DEFERRED,
            dependencies = setOf("boot"),
            log = log,
            installFailure = IllegalStateException("隐私插件失败"),
        )

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(startup)
            install(deferred)
        }

        assertThrows(IllegalStateException::class.java) { DuskMVX.activateDeferred() }

        assertEquals(listOf("install:boot", "install:privacy", "rollback:privacy"), log)
        val snapshot = DuskMVX.snapshot()
        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue("boot").state)
        assertEquals(PluginInstallState.PENDING_DEFERRED, snapshot.plugins.getValue("privacy").state)
        assertFalse(snapshot.isDeferredActivated)
    }

    @Test
    fun deferredRetryReinstallsRolledBackPlugins() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("a", stage = InitStage.DEFERRED, log = log)
        val failing = RecordingPlugin(
            "b",
            stage = InitStage.DEFERRED,
            dependencies = setOf("a"),
            log = log,
            installFailure = IllegalStateException("首次失败"),
        )
        val last = RecordingPlugin("c", stage = InitStage.DEFERRED, dependencies = setOf("b"), log = log)

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(first)
            install(failing)
            install(last)
        }

        assertThrows(IllegalStateException::class.java) { DuskMVX.activateDeferred() }

        val failed = DuskMVX.snapshot()
        assertEquals("失败前已安装的插件必须标记回滚", PluginInstallState.ROLLED_BACK, failed.plugins.getValue("a").state)
        assertEquals(PluginInstallState.PENDING_DEFERRED, failed.plugins.getValue("b").state)
        assertFalse("回滚后不得标记延迟阶段已完成", failed.isDeferredActivated)
        assertEquals(listOf("install:a", "install:b", "rollback:b", "rollback:a"), log)

        failing.installFailure = null
        log.clear()

        val retried = DuskMVX.activateDeferred()

        assertTrue(retried.isDeferredActivated)
        assertEquals("被回滚的插件必须重装", PluginInstallState.INSTALLED, retried.plugins.getValue("a").state)
        assertEquals(PluginInstallState.INSTALLED, retried.plugins.getValue("b").state)
        assertEquals(PluginInstallState.INSTALLED, retried.plugins.getValue("c").state)
        assertEquals(listOf("install:a", "install:b", "install:c"), log)
    }

    @Test
    fun deferredRetryFailureKeepsRolledBackStateAndStaysInactive() {
        val log = mutableListOf<String>()
        val first = RecordingPlugin("a", stage = InitStage.DEFERRED, log = log)
        val failing = RecordingPlugin(
            "b",
            stage = InitStage.DEFERRED,
            dependencies = setOf("a"),
            log = log,
            installFailure = IllegalStateException("持续失败"),
        )

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(first)
            install(failing)
        }

        assertThrows(IllegalStateException::class.java) { DuskMVX.activateDeferred() }
        log.clear()
        assertThrows("重复失败仍必须向上抛出", IllegalStateException::class.java) { DuskMVX.activateDeferred() }

        assertEquals(listOf("install:a", "install:b", "rollback:b", "rollback:a"), log)
        val snapshot = DuskMVX.snapshot()
        assertEquals(PluginInstallState.ROLLED_BACK, snapshot.plugins.getValue("a").state)
        assertEquals(PluginInstallState.PENDING_DEFERRED, snapshot.plugins.getValue("b").state)
        assertFalse("仍有插件未安装时不得返回成功快照", snapshot.isDeferredActivated)
    }

    @Test
    fun concurrentInitializationRunsExactlyOnce() {
        val counter = AtomicInteger()
        val plugin = object : DuskPlugin<TestConfig> {
            override val id: String = "slow"
            override fun createConfig(): TestConfig = TestConfig()
            override fun install(context: DuskPluginContext, config: TestConfig) {
                counter.incrementAndGet()
                Thread.sleep(50)
            }
        }
        val executor = Executors.newFixedThreadPool(THREADS)
        val startGate = CountDownLatch(1)
        try {
            val futures = (1..THREADS).map {
                executor.submit<DuskInitializationSnapshot> {
                    startGate.await()
                    DuskMVX.initialize(application) {
                        autoInstallDefaults = false
                        install(plugin)
                    }
                }
            }
            startGate.countDown()
            val snapshots = futures.map { it.get(30, TimeUnit.SECONDS) }
            assertEquals(1, counter.get())
            assertTrue(snapshots.all { it.isInitialized })
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun concurrentSnapshotAndDeferredActivationStayConsistent() {
        val plugins = (0 until 6).map { index ->
            object : DuskPlugin<TestConfig> {
                override val id: String = "late-$index"
                override val stage: InitStage = InitStage.DEFERRED
                override fun createConfig(): TestConfig = TestConfig()
                override fun install(context: DuskPluginContext, config: TestConfig) {
                    Thread.sleep(5)
                }
            }
        }
        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            plugins.forEach { install(it) }
        }
        val failures = CopyOnWriteArrayList<Throwable>()
        val running = AtomicBoolean(true)
        val reader = Thread {
            while (running.get()) {
                try {
                    if (!DuskMVX.snapshot().isInitialized) {
                        failures += IllegalStateException("快照未初始化")
                    }
                } catch (error: Throwable) {
                    failures += error
                }
            }
        }
        reader.start()
        try {
            val activated = DuskMVX.activateDeferred()
            assertTrue(activated.isDeferredActivated)
            assertEquals(6, activated.plugins.values.count { it.state == PluginInstallState.INSTALLED })
        } finally {
            running.set(false)
            reader.join(10_000)
        }
        assertTrue("并发读取快照不得抛异常或看到不一致状态：${failures.firstOrNull()}", failures.isEmpty())
    }

    @Test
    fun nonMainProcessSkipsMainOnlyPlugins() {
        val log = mutableListOf<String>()
        val mainOnly = RecordingPlugin("mainOnly", log = log)
        val everyProcess = RecordingPlugin("everyProcess", processPolicy = ProcessPolicy.ALL, log = log)

        val config = CorePlugin.createConfig()
        config.processNameProvider = { "com.lzq.dusk:remote" }
        assertEquals("com.lzq.dusk:remote", CorePlugin.resolveProcessName(application, config))
        assertNotEquals(application.packageName, CorePlugin.resolveProcessName(application, config))

        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin) { processNameProvider = { "com.lzq.dusk:remote" } }
            install(mainOnly)
            install(everyProcess)
        }

        assertEquals(PluginInstallState.SKIPPED_PROCESS, snapshot.plugins.getValue("mainOnly").state)
        assertEquals(PluginInstallState.SKIPPED_PROCESS, snapshot.plugins.getValue(BuiltInPluginIds.CORE).state)
        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue("everyProcess").state)
        assertEquals(listOf("install:everyProcess"), log)
    }

    @Test
    fun mainProcessInstallsMainOnlyDependenciesBeforeAllProcessPlugins() {
        val log = mutableListOf<String>()
        val dependency = RecordingPlugin("mainOnly", processPolicy = ProcessPolicy.MAIN_ONLY, log = log)
        val dependent = RecordingPlugin(
            "allProcesses",
            dependencies = setOf(dependency.id),
            processPolicy = ProcessPolicy.ALL,
            log = log,
        )

        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(dependent)
            install(dependency)
        }

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(dependent.id).state)
        assertEquals(listOf("install:mainOnly", "install:allProcesses"), log)
    }

    @Test
    fun childProcessRejectsStartupDependencyOnAnInheritedMainOnlyPluginBeforeInstallingAnything() {
        val log = mutableListOf<String>()
        val unrelated = RecordingPlugin("unrelated", processPolicy = ProcessPolicy.ALL, log = log)
        val dependency = RecordingPlugin("inherited", log = log)
        val dependent = RecordingPlugin(
            "allProcesses",
            dependencies = setOf(dependency.id),
            processPolicy = ProcessPolicy.ALL,
            log = log,
        )

        val failure = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(CorePlugin) { processNameProvider = { app -> "${app.packageName}:remote" } }
                install(unrelated)
                install(dependent)
                install(dependency)
            }
        }

        assertTrue(failure.message.orEmpty().contains(dependent.id))
        assertTrue(failure.message.orEmpty().contains(dependency.id))
        assertTrue(log.isEmpty())
        assertFalse(DuskMVX.snapshot().isInitialized)

        val retried = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin) {
                processNameProvider = { app -> "${app.packageName}:remote" }
                processPolicy = ProcessPolicy.ALL
            }
            install(dependent)
            install(dependency)
        }

        assertTrue(retried.isInitialized)
        assertEquals(listOf("install:inherited", "install:allProcesses"), log)
    }

    @Test
    fun childProcessRejectsInheritedDeferredPluginDependingOnExplicitMainOnlyPlugin() {
        val log = mutableListOf<String>()
        val dependency = RecordingPlugin("explicitMain", processPolicy = ProcessPolicy.MAIN_ONLY, log = log)
        val dependent = RecordingPlugin(
            "inheritedDeferred",
            stage = InitStage.DEFERRED,
            dependencies = setOf(dependency.id),
            log = log,
        )

        val failure = assertThrows(IllegalArgumentException::class.java) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(CorePlugin) {
                    processNameProvider = { app -> "${app.packageName}:remote" }
                    processPolicy = ProcessPolicy.ALL
                }
                install(dependent)
                install(dependency)
            }
        }

        assertTrue(failure.message.orEmpty().contains(dependent.id))
        assertTrue(failure.message.orEmpty().contains(dependency.id))
        assertFalse(DuskMVX.snapshot().isInitialized)
        assertTrue(log.isEmpty())
    }

    @Test
    fun childProcessSkipsMainOnlyDependencyChainAndInstallsEligibleDeferredPluginsInOrder() {
        val log = mutableListOf<String>()
        val skippedStartup = RecordingPlugin("skippedStartup", processPolicy = ProcessPolicy.MAIN_ONLY, log = log)
        val skippedDeferred = RecordingPlugin(
            "skippedDeferred",
            stage = InitStage.DEFERRED,
            dependencies = setOf(skippedStartup.id),
            processPolicy = ProcessPolicy.MAIN_ONLY,
            log = log,
        )
        val startup = RecordingPlugin("startup", log = log)
        val deferred = RecordingPlugin("deferred", InitStage.DEFERRED, setOf(startup.id), log = log)
        val dependent = RecordingPlugin("dependent", InitStage.DEFERRED, setOf(deferred.id), ProcessPolicy.ALL, log)

        val initialized = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin) {
                processNameProvider = { app -> "${app.packageName}:remote" }
                processPolicy = ProcessPolicy.ALL
            }
            listOf(skippedDeferred, dependent, deferred, startup, skippedStartup).forEach { install(it) }
        }

        assertEquals(PluginInstallState.SKIPPED_PROCESS, initialized.plugins.getValue(skippedStartup.id).state)
        assertEquals(PluginInstallState.SKIPPED_PROCESS, initialized.plugins.getValue(skippedDeferred.id).state)
        assertEquals(PluginInstallState.PENDING_DEFERRED, initialized.plugins.getValue(dependent.id).state)
        assertEquals(listOf("install:startup"), log)

        val activated = DuskMVX.activateDeferred()

        assertEquals(PluginInstallState.SKIPPED_PROCESS, activated.plugins.getValue(skippedDeferred.id).state)
        assertEquals(PluginInstallState.INSTALLED, activated.plugins.getValue(dependent.id).state)
        assertEquals(listOf("install:startup", "install:deferred", "install:dependent"), log)
    }

    @Test
    fun processNameFallsBackToPackageNameWhenCmdlineIsForeign() {
        // Linux CI 上 /proc/self/cmdline 存在，但内容是测试 JVM 的启动路径；
        // 它不属于本应用，必须回退为包名（主进程），否则默认插件会被整体跳过。
        assertEquals(application.packageName, CorePlugin.resolveProcessName(application, null))
        assertEquals(
            application.packageName,
            CorePlugin.resolveProcessName(application, CorePlugin.createConfig()),
        )
    }

    @Test
    fun processNamePrefersHostProvider() {
        val config = CorePlugin.createConfig()
        config.processNameProvider = { "host-injected-process" }

        assertEquals("host-injected-process", CorePlugin.resolveProcessName(application, config))
    }

    @Test
    fun ownProcessNameAcceptsOnlyPackageNameOrSubProcessSuffix() {
        val packageName = application.packageName

        assertTrue(CorePlugin.isOwnProcessName(packageName, packageName))
        assertTrue(CorePlugin.isOwnProcessName(packageName, "$packageName:push"))
        assertFalse(CorePlugin.isOwnProcessName(packageName, "$packageName.other"))
        assertFalse(CorePlugin.isOwnProcessName(packageName, "com.other.app"))
        assertFalse(CorePlugin.isOwnProcessName(packageName, "/opt/java/bin/java"))
    }

    @Test
    fun repeatedInitializationReturnsSameSnapshotWithoutReinstalling() {
        val log = mutableListOf<String>()
        val plugin = RecordingPlugin("once", log = log)

        val first = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(plugin)
        }
        val second = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(plugin)
        }

        assertEquals(first, second)
        assertEquals(listOf("install:once"), log)
    }

    @Test
    fun containerResetAllowsFreshInitialization() {
        val log = mutableListOf<String>()
        val plugin = RecordingPlugin("again", log = log)

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(plugin)
        }
        DuskContainer.reset()
        assertFalse(DuskMVX.snapshot().isInitialized)

        DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(plugin)
        }

        assertEquals(listOf("install:again", "install:again"), log)
        assertNotNull(DuskMVX.snapshot().plugins["again"])
    }

    /** 断言快照不携带应用实例、磁盘路径或异常消息。 */
    private fun assertRedacted(snapshot: DuskInitializationSnapshot) {
        val text = snapshot.toString()
        assertFalse(text.contains(application.packageName))
        assertFalse(text.contains("Application"))
        snapshot.plugins.values.forEach { plugin ->
            assertTrue(plugin.durationMs >= 0L)
            assertFalse(plugin.id.contains('/'))
        }
    }

    private fun DuskInitializationSnapshot.pluginIdsWithState(state: PluginInstallState): List<String> =
        plugins.values.filter { it.state == state }.map { it.id }

    private companion object {
        /** 并发初始化测试的线程数。 */
        const val THREADS = 8
    }
}
