/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 10:06
 * @version 2.3.0
 * @description: 媒体配置冻结测试
 *
 * 验证缓存目录与容量的默认值、宿主覆盖值与非法容量校验；
 * 冻结结果为不可变选项，安装后再改配置不会影响运行时。
 */
package com.lzq.dusk.media

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.media.config.DuskMediaConfig
import java.io.File
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskMediaConfigTest {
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
    fun defaultsResolveToCacheDirectoryAnd256Megabytes() {
        val options = DuskMediaConfig().snapshot(application)

        assertEquals(File(application.cacheDir, DuskMediaConfig.DEFAULT_CACHE_DIR_NAME), options.cacheDir)
        assertEquals(256L * 1024L * 1024L, options.cacheBytes)
        assertNull("默认必须复用网络插件的单例客户端", options.okHttpClient)
        assertTrue(options.handleAudioFocus)
        assertTrue(options.pauseOnHeadsetUnplug)
        assertTrue(options.pauseOnBackground)
    }

    @Test
    fun hostOverridesAreFrozenAsIs() {
        val client = OkHttpClient()
        val directory = File(application.cacheDir, "custom-media")
        val config = DuskMediaConfig().apply {
            cacheDir = directory
            cacheBytes = 8L * 1024L * 1024L
            okHttpClient = client
            handleAudioFocus = false
            pauseOnHeadsetUnplug = false
            pauseOnBackground = false
        }

        val options = config.snapshot(application)

        assertSame(directory, options.cacheDir)
        assertEquals(8L * 1024L * 1024L, options.cacheBytes)
        assertSame(client, options.okHttpClient)
        assertFalse(options.handleAudioFocus)
        assertFalse(options.pauseOnHeadsetUnplug)
        assertFalse(options.pauseOnBackground)
    }

    @Test
    fun nonPositiveCapacityIsRejectedAtFreezeTime() {
        listOf(0L, -1L).forEach { capacity ->
            val config = DuskMediaConfig().apply { cacheBytes = capacity }
            val error = assertThrows(IllegalArgumentException::class.java) { config.snapshot(application) }
            assertEquals(
                DuskErrorText.resolve(
                    application,
                    DuskErrorKey("dusk_error_media_cache_bytes_positive"),
                    capacity,
                ),
                error.message,
            )
            assertTrue(error.message?.contains(capacity.toString()) == true)
        }
    }
}
