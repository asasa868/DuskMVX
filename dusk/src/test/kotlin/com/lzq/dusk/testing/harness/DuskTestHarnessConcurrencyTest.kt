/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 16:00
 * @version 2.12.0
 * @description: 测试基座全局状态并发与异常一致性验证
 *
 * 覆盖重置、快照与初始化之间的互斥，以及重置失败后记录器、加载态和订阅仍然收敛到可用状态。
 */
package com.lzq.dusk.testing.harness

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.ui.DuskLoadingState
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskTestHarnessConcurrencyTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskCapabilityResetRegistry.resetAll()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DuskCapabilityResetRegistry.resetAll()
        DuskContainer.reset()
    }

    @Test
    fun snapshotWaitsForResetAndSeesCompletedEmptyState() {
        val harness = DuskTestHarness()
        val executor = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var reset: Future<DuskTestHarness>? = null
        var snapshot: Future<DuskInitializationSnapshot>? = null
        try {
            DuskCapabilityResetRegistry.register("blocking-reset") {
                entered.countDown()
                assertTrue(release.await(5, TimeUnit.SECONDS))
            }
            reset = executor.submit<DuskTestHarness> {
                harness.reset()
            }
            assertTrue("重置动作必须已经开始执行", entered.await(5, TimeUnit.SECONDS))
            snapshot = executor.submit<DuskInitializationSnapshot> {
                harness.snapshot()
            }
            assertThrows(TimeoutException::class.java) {
                snapshot.get(200, TimeUnit.MILLISECONDS)
            }

            release.countDown()
            reset.get(5, TimeUnit.SECONDS)
            assertEquals(DuskInitializationSnapshot.EMPTY, snapshot.get(5, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            ignoreFailure { reset?.get(5, TimeUnit.SECONDS) }
            ignoreFailure { snapshot?.get(5, TimeUnit.SECONDS) }
            ignoreFailure { harness.close() }
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test
    fun snapshotWaitsForInitializationAndReturnsConsistentResult() {
        val harness = DuskTestHarness()
        val executor = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blockingPlugin = object : DuskPlugin<Unit> {
            override val id: String = "blocking-snapshot-init"
            override val stage: InitStage = InitStage.STARTUP
            override fun createConfig() = Unit
            override fun install(context: DuskPluginContext, config: Unit) {
                entered.countDown()
                assertTrue(release.await(5, TimeUnit.SECONDS))
            }
        }
        val initialize = executor.submit<DuskInitializationSnapshot> {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(blockingPlugin)
            }
        }
        var snapshot: Future<DuskInitializationSnapshot>? = null
        try {
            assertTrue("初始化插件必须已经开始执行", entered.await(5, TimeUnit.SECONDS))
            snapshot = executor.submit<DuskInitializationSnapshot> {
                harness.snapshot()
            }
            assertThrows(TimeoutException::class.java) {
                snapshot.get(200, TimeUnit.MILLISECONDS)
            }

            release.countDown()
            val initialized = initialize.get(5, TimeUnit.SECONDS)
            assertEquals(initialized, snapshot.get(5, TimeUnit.SECONDS))
            assertTrue(initialized.isInitialized)
        } finally {
            release.countDown()
            ignoreFailure { initialize.get(5, TimeUnit.SECONDS) }
            ignoreFailure { snapshot?.get(5, TimeUnit.SECONDS) }
            ignoreFailure { harness.close() }
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test
    fun resetWaitsForInitializationAndLeavesNoHalfState() {
        val harness = DuskTestHarness()
        val executor = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blockingPlugin = object : DuskPlugin<Unit> {
            override val id: String = "blocking-reset-init"
            override val stage: InitStage = InitStage.STARTUP
            override fun createConfig() = Unit
            override fun install(context: DuskPluginContext, config: Unit) {
                entered.countDown()
                assertTrue(release.await(5, TimeUnit.SECONDS))
            }
        }
        val initialize = executor.submit<DuskInitializationSnapshot> {
            DuskMVX.initialize(application) {
                autoInstallDefaults = false
                install(blockingPlugin)
            }
        }
        try {
            assertTrue("初始化插件必须已经开始执行", entered.await(5, TimeUnit.SECONDS))
            val initializationContainer = DuskContainer.current()
            val reset = executor.submit<DuskTestHarness> {
                harness.reset()
            }
            assertThrows(TimeoutException::class.java) {
                reset.get(200, TimeUnit.MILLISECONDS)
            }
            assertSame(
                "初始化完成前重置不得提前替换容器",
                initializationContainer,
                DuskContainer.current(),
            )

            release.countDown()
            assertTrue(initialize.get(5, TimeUnit.SECONDS).isInitialized)
            reset.get(5, TimeUnit.SECONDS)
            assertFalse("重置必须清掉刚刚完成的初始化", DuskMVX.snapshot().isInitialized)
            assertFalse(harness.snapshot().isInitialized)
            assertFalse(harness.container().isDebug)
        } finally {
            release.countDown()
            ignoreFailure { initialize.get(5, TimeUnit.SECONDS) }
            ignoreFailure { harness.close() }
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test
    fun failingResetStillClearsRecordersAndRestoresSubscription() = runBlocking {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        val failure = IllegalStateException("清理失败")
        try {
            harness.overlay().showSnackbar("旧事件")
            harness.overlay().showLoading("旧加载")
            assertTrue(harness.loading.value.isLoading)
            DuskCapabilityResetRegistry.register("failing-reset") { throw failure }

            val thrown = assertThrows(IllegalStateException::class.java) { harness.reset() }

            assertSame(failure, thrown)
            assertTrue("失败后旧提示条记录必须清空", harness.snackbars.snapshot().isEmpty())
            assertFalse("失败后加载态必须回到默认值", harness.loading.value.isLoading)
            assertEquals(DuskLoadingState(), harness.loading.value)
            harness.overlay().showSnackbar("新事件")
            assertEquals("新事件", harness.snackbars.awaitCount(1).single().message)
        } finally {
            DuskCapabilityResetRegistry.unregister("failing-reset")
            harness.close()
        }
    }

    private fun ignoreFailure(block: () -> Unit) {
        val _ = runCatching(block)
    }
}
