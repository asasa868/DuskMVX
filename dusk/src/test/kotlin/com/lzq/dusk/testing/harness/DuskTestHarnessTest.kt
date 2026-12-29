/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 03:14
 * @version 2.0.0
 * @description: 测试基座与测试替身行为验证
 *
 * 断言一键重置的隔离效果、浮层事件可观察性，以及各替身的可控状态；
 * 这些测试使用 JUnit，但不属于 testing 生产代码。
 */
package com.lzq.dusk.testing.harness

import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.DuskNetworkType
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import com.lzq.dusk.testing.fakes.FakeNetworkMonitor
import com.lzq.dusk.testing.fakes.FakePermissionRequester
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Serializable
data object HarnessHome : DuskRoute

class DuskTestHarnessTest {
    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun concurrentLateWritesToClosedCaseStayOutOfNewHarness() {
        // 全局基座按用例交接，旧用例已捕获的引用仍可能在后台收到迟到的写入。
        val first = DuskTestHarness()
        val old = first.container()
        first.close()
        val next = DuskTestHarness()
        val executor = Executors.newFixedThreadPool(2)
        val barrier = CyclicBarrier(2)
        try {
            val writes = listOf(old to "旧", next.container() to "新").map { (container, value) ->
                executor.submit {
                    barrier.await(10, TimeUnit.SECONDS)
                    container.di.put(String::class, value, "shared")
                    container.overlayController.showSnackbar(value)
                    barrier.await(10, TimeUnit.SECONDS)
                    assertEquals(value, container.di.find(String::class, "shared"))
                }
            }
            writes.forEach { it.get(30, TimeUnit.SECONDS) }
            assertTrue(first.snackbars.snapshot().isEmpty())
            assertEquals(listOf("新"), next.snackbars.snapshot().map { it.message })
            assertEquals("新", next.container().di.find(String::class, "shared"))
        } finally {
            executor.shutdownNow()
            next.close()
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun observesOverlayEventsAndResetsIsolation() = runBlocking {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        try {
            harness.overlay().showSnackbar("保存成功")
            harness.overlay().showDialog("确认退出？")
            harness.overlay().showLoading("加载中")

            assertEquals("保存成功", harness.snackbars.awaitCount(1).single().message)
            assertEquals("确认退出？", harness.dialogs.awaitCount(1).single().message)
            assertTrue(harness.loadingStates.awaitCount(2).any { it.isLoading })

            harness.container().di.put(String::class, "旧值")
            val previousOverlay = harness.overlay()

            harness.reset()

            assertNull(harness.container().di.findOrNull(String::class))
            assertTrue(harness.snackbars.snapshot().isEmpty())
            assertTrue(harness.dialogs.snapshot().isEmpty())
            assertFalse(harness.overlay() === previousOverlay)

            harness.overlay().showSnackbar("重置后")
            assertEquals("重置后", harness.snackbars.awaitCount(1).single().message)
        } finally {
            harness.close()
        }
    }

    @Test
    fun fakeKeyValueStoreReflectsWrites() = runBlocking {
        val store = FakeKeyValueStore(mapOf("a" to "1"))

        store.write("b", "2")
        store.writeAll(mapOf("c" to "3"))

        assertEquals(mapOf("a" to "1", "b" to "2", "c" to "3"), store.values.value)
        assertEquals("2", store.read("b"))
        assertEquals("1", store.observe("a").first())

        store.remove("a")
        assertNull(store.read("a"))
        store.clear()
        assertTrue(store.values.value.isEmpty())
    }

    @Test
    fun fakeNetworkMonitorTracksStartStopAndState() {
        val monitor = FakeNetworkMonitor(initialConnected = true)

        monitor.start()
        monitor.start()
        assertEquals(2, monitor.startCount)
        assertTrue(monitor.isConnected.value)
        assertEquals(DuskNetworkType.WIFI, monitor.networkType.value)

        monitor.setConnected(false)
        assertFalse(monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)

        monitor.setNetworkType(DuskNetworkType.CELLULAR)
        assertTrue(monitor.isConnected.value)

        monitor.stop()
        assertEquals(1, monitor.stopCount)
    }

    @Test
    fun fakePermissionRequesterSupportsAutoAndPendingModes() {
        val auto = FakePermissionRequester()
        var autoResult: Map<String, PermissionStatus>? = null
        auto.request(listOf("android.permission.CAMERA")) { autoResult = it }
        assertEquals(mapOf("android.permission.CAMERA" to PermissionStatus.GRANTED), autoResult)
        assertEquals(1, auto.requestedPermissions.size)

        val pending = FakePermissionRequester(autoComplete = false)
        pending.setStatus("android.permission.CAMERA", PermissionStatus.PERMANENTLY_DENIED)
        var pendingResult: Map<String, PermissionStatus>? = null
        pending.request(listOf("android.permission.CAMERA")) { pendingResult = it }

        assertNull(pendingResult)
        assertTrue(pending.completePending())
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, pendingResult!!.getValue("android.permission.CAMERA"))
        assertFalse(pending.completePending())
    }

    @Test
    fun eventRecorderKeepsOrderAndSupportsSequenceAssertions() = runBlocking {
        val recorder = DuskEventRecorder<String>()
        recorder.record("a")
        recorder.record("b")

        DuskSequenceAssertions.assertSequence(recorder.snapshot(), listOf("a", "b"))
        assertEquals(listOf("a", "b"), recorder.awaitCount(2))
        recorder.record("c")
        assertEquals(listOf("a", "b", "c"), recorder.snapshot())

        val failure = runCatching {
            DuskSequenceAssertions.assertSequence(listOf("a"), listOf("b"))
        }.exceptionOrNull()
        assertTrue(failure is AssertionError)
        assertTrue(
            failure!!.message!!.contains("dusk_error_testing_state_sequence_mismatch_actual_expected"),
        )
    }

    @Test
    fun fakeNetworkMonitorKeepsConnectedAndTypeConsistent() {
        val monitor = FakeNetworkMonitor(initialConnected = false, initialType = DuskNetworkType.WIFI)
        assertFalse("初始未连接时类型必须为 NONE", monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)

        monitor.setConnected(true)
        assertTrue(monitor.isConnected.value)
        assertEquals("从 NONE 恢复连接时必须给出默认类型", DuskNetworkType.WIFI, monitor.networkType.value)

        monitor.setNetworkType(DuskNetworkType.CELLULAR)
        assertEquals(DuskNetworkType.CELLULAR, monitor.networkType.value)

        monitor.setNetworkType(DuskNetworkType.NONE)
        assertFalse("切到 NONE 必须同步断开连接", monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)

        monitor.setConnected(false)
        assertFalse(monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)

        val normalized = FakeNetworkMonitor(initialConnected = true, initialType = DuskNetworkType.NONE)
        assertTrue("初始已连接时类型不得停在 NONE", normalized.isConnected.value)
        assertEquals(DuskNetworkType.WIFI, normalized.networkType.value)
    }

    @Test
    fun resetAndCloseRestoreNavigationRuntimeState() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        try {
            DuskNavigationRuntime.install(
                DuskNavigationOptions(h5Whitelist = setOf("example.com")),
                null,
            )
            val controller = DuskNavController(NavBackStack<DuskRoute>(HarnessHome))
            DuskNavigationRuntime.attach(controller)
            assertTrue(DuskNavigationRuntime.isInstalled)

            harness.reset()

            assertFalse("reset 必须清除导航插件安装状态", DuskNavigationRuntime.isInstalled)
            assertTrue(DuskNavigationRuntime.options().h5Whitelist.isEmpty())
            assertNull("reset 必须解绑已挂载控制器", DuskNavigationRuntime.activeController)

            DuskNavigationRuntime.install(
                DuskNavigationOptions(h5Whitelist = setOf("example.com")),
                null,
            )
            harness.close()
            assertFalse("close 必须清除导航插件安装状态", DuskNavigationRuntime.isInstalled)
        } finally {
            DuskNavigationRuntime.reset()
        }
    }
}
