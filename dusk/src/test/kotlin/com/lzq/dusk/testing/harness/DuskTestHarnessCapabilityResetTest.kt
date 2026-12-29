/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 13:54
 * @version 2.11.0
 * @description: 测试基座重置能力运行时验证
 *
 * 相机与媒体运行时在安装时登记到内核重置表，基座的 reset 与 close 必须把它们恢复为未安装初态；
 * 两者都未安装时重置不得报错，登记表也必须保持为空。
 */
package com.lzq.dusk.testing.harness

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.camera.plugin.DuskCameraRuntime
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.media.config.DuskMediaRuntime
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.push.plugin.PushRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.jank.DEBUG_TOOLS
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import com.lzq.dusk.work.plugin.WorkPlugin
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskTestHarnessCapabilityResetTest {
    private lateinit var application: Application
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        DuskContainer.reset()
        DuskCameraRuntime.reset()
        DuskMediaRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        DuskNetworkRuntime.reset()
        DuskStorageRuntime.reset()
        DuskWebViewRuntime.reset()
        DuskNavigationRuntime.reset()
        DuskContainer.reset()
        DuskCameraRuntime.reset()
        DuskMediaRuntime.reset()
        DuskCapabilityResetRegistry.resetAll()
    }

    @Test
    fun optOutPreservesBothDirectAndRegisteredCapabilitiesUntilNextDefaultHarness() {
        val harness = DuskTestHarness(resetCapabilityRuntimes = false)
        try {
            val snapshot = DuskMVX.initialize(application)
            assertEquals(snapshot, harness.snapshot())
            harness.container().di.put(String::class, "旧绑定")
            val registered = DuskCapabilityResetRegistry.size
            assertTrue(registered > 0)
            fun assertRetained() {
                assertFalse(DuskMVX.snapshot().isInitialized)
                assertNull(DuskContainer.current().di.findOrNull(String::class))
                assertTrue(DuskNetworkRuntime.isInstalled)
                assertTrue(DuskStorageRuntime.isInstalled)
                assertTrue(DuskWebViewRuntime.isInstalled)
                assertTrue(DuskNavigationRuntime.isInstalled)
                assertTrue(DuskCameraRuntime.isInstalled)
                assertEquals(registered, DuskCapabilityResetRegistry.size)
            }
            harness.reset()
            assertRetained()
            harness.close()
            assertRetained()
        } finally {
            harness.close()
        }

        val next = DuskTestHarness()
        try {
            assertFalse(DuskNetworkRuntime.isInstalled)
            assertFalse(DuskStorageRuntime.isInstalled)
            assertFalse(DuskWebViewRuntime.isInstalled)
            assertFalse(DuskNavigationRuntime.isInstalled)
            assertFalse(DuskCameraRuntime.isInstalled)
            assertReleased()
        } finally {
            next.close()
        }
    }

    @Test
    fun frameworkTestingMessagesFollowLocaleAndKeepDynamicValues() {
        DuskMVX.initialize(application)
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val zhSequence = runCatching {
            DuskSequenceAssertions.assertSequence(listOf("实际值"), listOf("期望值"))
        }.exceptionOrNull()
        assertEquals(
            "状态序列不一致：实际=[实际值]，期望=[期望值]",
            zhSequence?.message,
        )
        val zhClock = assertThrows(IllegalArgumentException::class.java) {
            FakeDuskClock().advanceBy(-1L)
        }
        assertEquals("推进时间不得为负数", zhClock.message)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        val enSequence = runCatching {
            DuskSequenceAssertions.assertSequence(listOf("actual"), listOf("expected"))
        }.exceptionOrNull()
        assertEquals(
            "State sequence mismatch: actual=[actual], expected=[expected].",
            enSequence?.message,
        )
        val enClock = assertThrows(IllegalArgumentException::class.java) {
            FakeDuskClock().advanceBy(-1L)
        }
        assertEquals("Advancing time must not be negative.", enClock.message)
    }

    @Test
    fun closeDropsLazyNetworkEvenWithoutPluginOrResetRegistration() {
        val harness = DuskTestHarness()
        val network = DuskNetworkRuntime.network()
        try {
            assertFalse(DuskNetworkRuntime.isInstalled)
            assertEquals(0, DuskNetworkRuntime.clientInitializations)
            assertSame(network.client, DuskNetworkRuntime.network().client)
            assertEquals(1, DuskNetworkRuntime.clientInitializations)
            assertEquals(0, DuskCapabilityResetRegistry.size)
        } finally {
            harness.close()
        }

        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        assertNotSame(network, DuskNetworkRuntime.network())
    }

    @Test
    fun failingResetOnCloseStillReleasesLaterPluginsAndDoesNotPoisonNextCase() {
        val harness = DuskTestHarness()
        val failure = IllegalStateException("清理失败")
        try {
            DuskCapabilityResetRegistry.register(Any()) { throw failure }
            DuskMVX.initialize(application)
            DuskMVX.activateDeferred()
            assertTrue(DuskCameraRuntime.isInstalled)
            assertTrue(DuskWorkRuntime.isInstalled)
            assertNotNull(PushRuntime.client())

            assertSame(failure, assertThrows(IllegalStateException::class.java) { harness.close() })
            assertFalse(DuskMVX.snapshot().isInitialized)
            assertFalse(DuskNetworkRuntime.isInstalled)
            assertFalse(DuskCameraRuntime.isInstalled)
            assertFalse(DuskMediaRuntime.isInstalled)
            assertReleased()
        } finally {
            harness.close()
        }
        val next = DuskTestHarness()
        try {
            assertTrue(DuskMVX.initialize(application).isInitialized)
            assertTrue(DuskCameraRuntime.isInstalled)
        } finally {
            next.close()
        }
    }

    @Test
    fun resetRestoresCameraAndMediaRuntimesToInitialState() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        try {
            DuskMVX.initialize(application) {
                disable(WorkPlugin)
                disable(com.lzq.dusk.auth.plugin.AuthPlugin)
                disable(com.lzq.dusk.debug.plugin.DebugPlugin)
            }
            assertTrue(DuskCameraRuntime.isInstalled)
            assertTrue(DuskMediaRuntime.isInstalled)
            assertEquals("相机与媒体运行时都必须在安装时登记重置动作", 2, DuskCapabilityResetRegistry.size)

            harness.reset()

            assertFalse("reset 必须清除相机插件的安装状态", DuskCameraRuntime.isInstalled)
            assertNull(DuskCameraRuntime.options())
            assertFalse("reset 必须清除媒体插件的安装状态", DuskMediaRuntime.isInstalled)
            assertNull(DuskMediaRuntime.options())
            assertFalse("门面必须同步反映相机未安装", Dusk.camera().isInstalled)
            assertFalse("门面必须同步反映媒体未安装", Dusk.media().isInstalled)
            assertEquals("重置后登记项必须清理", 0, DuskCapabilityResetRegistry.size)
        } finally {
            harness.close()
        }
    }

    @Test
    fun closeRestoresCameraAndMediaRuntimesToInitialState() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        DuskMVX.initialize(application)
        assertTrue(DuskCameraRuntime.isInstalled)
        assertTrue(DuskMediaRuntime.isInstalled)

        harness.close()

        assertFalse("close 必须清除相机插件的安装状态", DuskCameraRuntime.isInstalled)
        assertFalse("close 必须清除媒体插件的安装状态", DuskMediaRuntime.isInstalled)
        assertFalse(Dusk.camera().isInstalled)
        assertFalse(Dusk.media().isInstalled)
        assertEquals("close 后登记项必须清理", 0, DuskCapabilityResetRegistry.size)
    }

    @Test
    fun resetAndCloseWithoutInstalledCapabilitiesDoNotFail() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        assertFalse(DuskCameraRuntime.isInstalled)
        assertFalse(DuskMediaRuntime.isInstalled)
        assertEquals("未安装时不得留下登记项", 0, DuskCapabilityResetRegistry.size)

        harness.reset()
        harness.close()

        assertEquals(0, DuskCapabilityResetRegistry.size)
        assertFalse(DuskCameraRuntime.isInstalled)
        assertFalse(DuskMediaRuntime.isInstalled)
    }

    @Test
    fun closeCancelsCollectorsAndIsolatesNextCaseWithoutPlugins() {
        val harness = DuskTestHarness()
        val adapter = object : DuskPushChannelAdapter {
            override val id = "example"
            override val token = MutableStateFlow<String?>(null)
            override val messages = MutableSharedFlow<DuskPushMessage>()
            override val clicks = MutableSharedFlow<DuskPushMessage>()
            override suspend fun register() = Unit
            override suspend fun unregister() = Unit
        }
        try {
            DuskMVX.initialize(application) {
                install(CorePlugin) { debug = true }
                install(TelemetryPlugin) {
                    consent = true
                    jankStatsEnabled = false
                    sinks += DuskAnalyticsSink { }
                }
            }
            DuskWorkRuntime.registerHandler("test") { Result.success(Unit) }
            DuskMVX.activateDeferred()
            PushRuntime.client().register(adapter)
            assertEquals(1, adapter.messages.subscriptionCount.value)
            assertNotNull(DuskWorkRuntime.handler("test"))
            assertTrue(DuskAuthRuntime.isInstalled)
            assertEquals(DEBUG_TOOLS, DebugRuntime.enabled)
            assertTrue(TelemetryRuntime.state().consent.value)
            assertEquals(1, TelemetryRuntime.state().debugStatus().sinkCount)
        } finally {
            harness.close()
        }
        assertEquals(0, adapter.messages.subscriptionCount.value)
        assertReleased()

        val next = DuskTestHarness()
        try {
            DuskMVX.initialize(application) { autoInstallDefaults = false }
            DuskMVX.activateDeferred()
            assertReleased()
        } finally {
            next.close()
        }
    }

    @Test
    fun repeatedResetReleasesActiveAndExplicitlyDisabledWork() {
        val harness = DuskTestHarness()
        try {
            DuskMVX.initialize(application)
            DuskMVX.activateDeferred()
            harness.reset().reset()
            assertReleased()
            DuskMVX.initialize(application) { install(WorkPlugin) { enabled = false } }
            assertTrue(DuskWorkRuntime.isDisabled)
            harness.reset().reset()
            assertReleased()
        } finally {
            harness.close()
            harness.close()
        }
    }

    @Test
    fun deferredFailureAndCancellationRollBackInReverseWithoutReleasingStartup() {
        for (failure in listOf(IllegalStateException("失败"), CancellationException("取消"))) {
            val harness = DuskTestHarness()
            val order = mutableListOf<String>()
            fun probe(name: String, dependencies: Set<String>, fails: Boolean) = object : DuskPlugin<Unit> {
                override val id = name
                override val stage = InitStage.DEFERRED
                override val dependencies = dependencies
                override fun createConfig() = Unit
                override fun install(context: DuskPluginContext, config: Unit) {
                    context.onRollback { order += name }
                    if (fails) throw failure
                }
            }
            try {
                DuskMVX.initialize(application) {
                    autoInstallDefaults = false
                    install(CorePlugin)
                    install(WorkPlugin)
                    install(TelemetryPlugin)
                    install(PushPlugin)
                    install(probe("first", setOf(TelemetryPlugin.id, PushPlugin.id), false))
                    install(probe("second", setOf("first"), true))
                }
                assertSame(failure, assertThrows(failure.javaClass) { DuskMVX.activateDeferred() })
                assertEquals(listOf("second", "first"), order)
                assertThrows(IllegalStateException::class.java) { PushRuntime.client() }
                assertFalse(TelemetryRuntime.state().debugStatus().installed)
                assertTrue(DuskWorkRuntime.isInstalled)
                assertEquals(1, DuskCapabilityResetRegistry.size)
            } finally {
                harness.close()
            }
            assertReleased()
            assertEquals(listOf("second", "first"), order)
        }
    }

    private fun assertReleased() {
        assertEquals(0, DuskCapabilityResetRegistry.size)
        assertFalse(DuskWorkRuntime.isInstalled)
        assertFalse(DuskWorkRuntime.isDisabled)
        assertNull(DuskWorkRuntime.handler("test"))
        assertFalse(DuskAuthRuntime.isInstalled)
        assertFalse(DebugRuntime.enabled)
        assertThrows(IllegalStateException::class.java) { PushRuntime.client() }
        val status = TelemetryRuntime.state().debugStatus()
        assertFalse(status.installed)
        assertFalse(status.consent)
        assertEquals(0, status.sinkCount)
    }
}
