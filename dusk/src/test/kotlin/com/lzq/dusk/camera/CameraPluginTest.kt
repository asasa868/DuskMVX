/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:32
 * @version 2.3.0
 * @description: 相机插件安装测试
 *
 * 验证随默认全装懒登记、安装期零相机零线程、宿主可覆盖配置、可禁用，
 * 以及禁用后门面给出明确异常。
 */
package com.lzq.dusk.camera

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.camera.plugin.CameraPlugin
import com.lzq.dusk.camera.plugin.DuskCameraRuntime
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CameraPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskCameraRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskCameraRuntime.reset()
    }

    @Test
    fun installFreezesConfigurationWithoutTouchingCamera() {
        val snapshot = DuskMVX.initialize(application)

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.CAMERA).state)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.CAMERA).source)
        assertTrue(DuskCameraRuntime.isInstalled)
        assertTrue(Dusk.camera().isInstalled)
        assertEquals("安装阶段不得创建相机实例", 0, DuskCameraRuntime.cameraCreations)
        assertEquals(95, DuskCameraRuntime.options()?.photoQuality)
        assertEquals(DuskVideoQuality.HD, DuskCameraRuntime.options()?.videoQuality)
    }

    @Test
    fun hostCanOverrideCameraConfiguration() {
        val snapshot = DuskMVX.initialize(application) {
            install(CameraPlugin) {
                photoQuality = 70
                videoQuality = DuskVideoQuality.UHD
            }
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.CAMERA).source)
        assertEquals(70, DuskCameraRuntime.options()?.photoQuality)
        assertEquals(DuskVideoQuality.UHD, DuskCameraRuntime.options()?.videoQuality)
        assertEquals(0, DuskCameraRuntime.cameraCreations)
    }

    @Test
    fun disabledPluginMakesFacadeFailExplicitly() {
        val snapshot = DuskMVX.initialize(application) { disable(CameraPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.CAMERA).state)
        assertFalse(DuskCameraRuntime.isInstalled)
        assertFalse(Dusk.camera().isInstalled)

        val error = runCatching { Dusk.camera().createCamera() }.exceptionOrNull()

        assertTrue("未安装时必须抛出显式异常", error is DuskCameraException)
        error as DuskCameraException
        assertEquals("dusk_error_camera_not_installed", error.errorKey.value)
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_camera_not_installed"),
            ),
            error.message,
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals(
            "Camera 插件未安装：请先在 DuskMVX.initialize 中启用 CameraPlugin",
            error.localizedMessage(application),
        )
        assertEquals("失败调用也不得创建相机", 0, DuskCameraRuntime.cameraCreations)
    }

    @Test
    fun rollbackClearsFrozenConfiguration() {
        DuskMVX.initialize(application)
        assertTrue(DuskCameraRuntime.isInstalled)

        DuskCameraRuntime.reset()

        assertFalse(DuskCameraRuntime.isInstalled)
        assertTrue(runCatching { Dusk.camera().createCamera() }.exceptionOrNull() is DuskCameraException)
    }
}
