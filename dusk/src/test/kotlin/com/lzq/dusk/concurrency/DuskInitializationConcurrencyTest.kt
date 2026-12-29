/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:10
 * @version 2.11.5
 * @description: 初始化幂等、配置冻结与测试基座并发互斥测试
 */
package com.lzq.dusk.concurrency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.support.runConcurrently
import com.lzq.dusk.testing.harness.DuskTestHarness
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskInitializationConcurrencyTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun concurrentInitializeInstallsOnlyOnceAndReturnsSameSnapshot() {
        val plugin = CountingPlugin("concurrency-init-once", installDelayMillis = 20L)

        val snapshots = runConcurrently(8) {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(plugin)
            }
        }

        assertEquals("并发初始化只能真正安装一次", 1, plugin.installCount())
        assertTrue(snapshots.all { it.isInitialized })
        assertEquals("并发调用必须得到一致的初始化快照", 1, snapshots.toSet().size)
        assertEquals(snapshots.first(), DuskMVX.snapshot())
        val installed = snapshots.first().plugins.getValue(plugin.id)
        assertEquals(PluginInstallState.INSTALLED, installed.state)
        assertEquals(PluginSource.HOST_CUSTOM, installed.source)
        assertEquals(InitStage.STARTUP, installed.stage)
    }

    @Test
    fun builtConfigurationIsIndependentOfLaterMutationAndConcurrentReads() {
        val configurations = runConcurrently(8) { thread ->
            val observed = AtomicReference<String?>()
            val configPlugin = LabelPlugin("config-$thread", observed)
            val builder = DuskConfiguration.Builder().apply {
                autoInstallDefaults = false
                install(configPlugin) { label = "thread-$thread" }
            }
            val config = builder.build()

            builder.install(SimplePlugin("extra-$thread"))
            val rebuilt = builder.build()

            assertEquals("构建后再修改 Builder 不得影响已冻结配置", listOf("config-$thread"), config.pluginIds())
            assertEquals(listOf("config-$thread", "extra-$thread"), rebuilt.pluginIds())
            assertEquals(PluginSource.HOST_CUSTOM, config.sourceOf("config-$thread"))
            assertNull(config.sourceOf("missing-$thread"))
            assertEquals("thread-$thread", observed.get())
            config
        }

        runConcurrently(8) { thread ->
            val config = configurations[thread]
            repeat(100) {
                val ids = config.pluginIds()
                assertEquals(listOf("config-$thread"), ids)
                val copy = ids.toMutableList()
                copy.clear()
                assertEquals("局部副本修改不得污染配置", listOf("config-$thread"), config.pluginIds())
                assertEquals(PluginSource.HOST_CUSTOM, config.sourceOf("config-$thread"))
            }
        }
    }

    @Test
    fun concurrentResetSnapshotAndInitializeStayConsistent() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        val plugin = CountingPlugin("concurrency-harness-init")
        val roundBarrier = CyclicBarrier(4)
        val snapshots = CopyOnWriteArrayList<DuskInitializationSnapshot>()
        try {
            runConcurrently(4, timeoutSeconds = 15) { thread ->
                repeat(12) {
                    roundBarrier.await(10, TimeUnit.SECONDS)
                    when (thread) {
                        0 -> harness.reset()
                        1 -> DuskMVX.initialize(application) {
                            autoInstallDefaults = false
                            install(plugin)
                        }

                        else -> snapshots += if (thread == 2) harness.snapshot() else DuskMVX.snapshot()
                    }
                    Thread.yield()
                }
            }

            assertTrue("并发过程应采集到快照", snapshots.isNotEmpty())
            snapshots.forEach { snapshot ->
                if (snapshot.isInitialized) {
                    val state = snapshot.plugins.getValue(plugin.id).state
                    assertEquals("已初始化快照必须包含完整安装状态", PluginInstallState.INSTALLED, state)
                } else {
                    assertTrue("未初始化快照必须为空", snapshot.plugins.isEmpty())
                }
            }

            harness.reset()
            assertFalse(harness.snapshot().isInitialized)
        } finally {
            harness.close()
        }
    }

    private class CountingPlugin(
        override val id: String,
        private val installDelayMillis: Long = 0L,
    ) : DuskPlugin<Unit> {
        private val installs = AtomicInteger()

        override fun createConfig() = Unit

        override fun install(context: DuskPluginContext, config: Unit) {
            installs.incrementAndGet()
            if (installDelayMillis > 0L) Thread.sleep(installDelayMillis)
        }

        fun installCount(): Int = installs.get()
    }

    private class CapturingLabelConfig(private val onLabel: (String) -> Unit) {
        var label: String = ""
            set(value) {
                field = value
                onLabel(value)
            }
    }

    private class LabelPlugin(
        override val id: String,
        private val observed: AtomicReference<String?>,
    ) : DuskPlugin<CapturingLabelConfig> {
        override fun createConfig(): CapturingLabelConfig = CapturingLabelConfig { observed.set(it) }

        override fun install(context: DuskPluginContext, config: CapturingLabelConfig) = Unit
    }

    private class SimplePlugin(override val id: String) : DuskPlugin<Unit> {
        override fun createConfig() = Unit

        override fun install(context: DuskPluginContext, config: Unit) = Unit
    }
}
