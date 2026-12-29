/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 15:20
 * @version 2.12.0
 * @description: 崩溃恢复宿主与遥测注入测试
 *
 * 验证恢复页只通过内核容器读取状态，遥测插件安装后注入上报回调；
 * 上报缺失或失败时仍必须清理待处理凭据并继续展示业务内容。
 */
package com.lzq.dusk.compose.overlay

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.CrashRecovery
import com.lzq.dusk.support.TestPluginContext
import com.lzq.dusk.telemetry.crash.DuskCrashReporter
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskCrashRecoveryHostTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var application: Application
    private lateinit var container: DuskContainer
    private lateinit var recovery: CrashRecovery

    @Before
    fun setUp() {
        DuskContainer.reset()
        TelemetryRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
        container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        val directory = File(application.cacheDir, "dusk-crash-recovery-host-${System.nanoTime()}")
            .apply { mkdirs() }
        recovery = CrashRecovery(directory).apply { pending.value = RECOVERY_VALUE }
        container.crashRecovery = recovery
    }

    @After
    fun tearDown() {
        TelemetryRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun reportUsesInjectedTelemetryAndContinuesToContent() {
        var reported: Throwable? = null
        var reportedContext: Map<String, String>? = null
        installTelemetry(
            object : DuskCrashReporter {
                override fun report(throwable: Throwable, context: Map<String, String>) {
                    reported = throwable
                    reportedContext = context
                }
            },
        )
        compose.setContent {
            DuskCrashRecoveryHost { Text("恢复后的业务内容") }
        }
        compose.waitForIdle()

        compose.onNodeWithText(reportLabel()).performClick()
        compose.waitForIdle()
        drainTelemetry()

        assertTrue(reported is IllegalStateException)
        assertEquals("java.lang.IllegalStateException", reported?.message)
        assertEquals(
            mapOf("atMillis" to "1700000000000", "exceptionType" to "java.lang.IllegalStateException"),
            reportedContext,
        )
        assertNull(recovery.pending.value)
        compose.onNodeWithText("恢复后的业务内容").assertIsDisplayed()
    }

    @Test
    fun missingTelemetryStillFinishesRecovery() {
        compose.setContent {
            DuskCrashRecoveryHost { Text("无遥测业务内容") }
        }
        compose.waitForIdle()

        compose.onNodeWithText(reportLabel()).performClick()
        compose.waitForIdle()
        drainTelemetry()

        assertNull(recovery.pending.value)
        compose.onNodeWithText("无遥测业务内容").assertIsDisplayed()
    }

    @Test
    fun failingTelemetryReporterDoesNotBlockRecoveryContinuation() {
        installTelemetry(
            object : DuskCrashReporter {
                override fun report(throwable: Throwable, context: Map<String, String>) {
                    throw IllegalStateException("宿主上报器失败")
                }
            },
        )
        compose.setContent {
            DuskCrashRecoveryHost { Text("上报失败后的业务内容") }
        }
        compose.waitForIdle()

        compose.onNodeWithText(reportLabel()).performClick()
        compose.waitForIdle()

        assertNull(recovery.pending.value)
        compose.onNodeWithText("上报失败后的业务内容").assertIsDisplayed()
    }

    @Test
    fun telemetryRollbackClearsReporterAndReinstallRestoresIt() {
        val installed = installTelemetry(
            object : DuskCrashReporter {
                override fun report(throwable: Throwable, context: Map<String, String>) = Unit
            },
        )
        assertNotNull(container.crashRecoveryReporter)

        installed.rollbacks.asReversed().forEach { it() }
        assertNull(container.crashRecoveryReporter)

        var reports = 0
        installTelemetry(
            object : DuskCrashReporter {
                override fun report(throwable: Throwable, context: Map<String, String>) {
                    reports++
                }
            },
        )
        container.crashRecoveryReporter?.invoke(
            mapOf("atMillis" to "1700000000000", "exceptionType" to "java.lang.IllegalStateException"),
        )
        drainTelemetry()
        assertEquals(1, reports)
    }

    private fun installTelemetry(reporter: DuskCrashReporter): TestPluginContext {
        val context = TestPluginContext(application, container)
        TelemetryPlugin.install(
            context,
            TelemetryConfig().apply {
                consent = true
                jankStatsEnabled = false
                crashReporter = reporter
            },
        )
        return context
    }

    private fun reportLabel(): String = application.getString(R.string.dusk_recovery_report)

    private fun drainTelemetry() = runBlocking {
        TelemetryRuntime.state().awaitIdle()
    }

    private companion object {
        const val RECOVERY_VALUE = "1700000000000:java.lang.IllegalStateException"
    }
}
