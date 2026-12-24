/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 13:54
 * @version 2.11.0
 * @description: 测试基座重置相机与媒体运行时验证
 *
 * 相机与媒体运行时在安装时登记到内核重置表，基座的 reset 与 close 必须把它们恢复为未安装初态；
 * 两者都未安装时重置不得报错，登记表也必须保持为空。
 */
package com.lzq.dusk.testing.harness

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.camera.plugin.DuskCameraRuntime
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.media.config.DuskMediaRuntime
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
class DuskTestHarnessCapabilityResetTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskCameraRuntime.reset()
        DuskMediaRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskCameraRuntime.reset()
        DuskMediaRuntime.reset()
        DuskCapabilityResetRegistry.resetAll()
    }

    @Test
    fun resetRestoresCameraAndMediaRuntimesToInitialState() {
        val harness = DuskTestHarness(Dispatchers.Unconfined)
        try {
            DuskMVX.initialize(application)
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
}
