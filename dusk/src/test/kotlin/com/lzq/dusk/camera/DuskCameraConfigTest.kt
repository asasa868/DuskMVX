/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:28
 * @version 2.3.0
 * @description: 相机配置冻结测试
 *
 * 验证默认值、宿主覆盖值与照片质量范围校验；冻结结果为不可变选项。
 */
package com.lzq.dusk.camera

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.config.DuskCameraConfig
import com.lzq.dusk.camera.config.DuskVideoQuality
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import java.util.concurrent.Executor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskCameraConfigTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun defaultsMatchDocumentedValues() {
        val options = DuskCameraConfig().snapshot()

        assertEquals(95, options.photoQuality)
        assertEquals(DuskVideoQuality.HD, options.videoQuality)
        assertNull("默认由框架创建并按需回收分析线程", options.analyzerExecutor)
    }

    @Test
    fun hostOverridesAreFrozenAsIs() {
        val executor = Executor { it.run() }
        val config = DuskCameraConfig().apply {
            photoQuality = 80
            videoQuality = DuskVideoQuality.FHD
            analyzerExecutor = executor
        }

        val options = config.snapshot()

        assertEquals(80, options.photoQuality)
        assertEquals(DuskVideoQuality.FHD, options.videoQuality)
        assertSame(executor, options.analyzerExecutor)
    }

    @Test
    fun photoQualityOutsideRangeIsRejected() {
        listOf(0, -1, 101).forEach { quality ->
            val config = DuskCameraConfig().apply { photoQuality = quality }
            val error = assertThrows(IllegalArgumentException::class.java) { config.snapshot() }
            val expected = DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_camera_photo_quality_range"),
                1,
                100,
                quality,
            )
            assertEquals(expected, error.message)
            assertTrue(error.message?.contains(quality.toString()) == true)
        }
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val localized = assertThrows(IllegalArgumentException::class.java) {
            DuskCameraConfig().apply { photoQuality = 0 }.snapshot()
        }
        assertEquals("photoQuality 必须位于 1..100，实际为 0", localized.message)
    }
}
