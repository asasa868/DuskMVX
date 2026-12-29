/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 10:08
 * @version 2.3.0
 * @description: 媒体插件安装测试
 *
 * 验证随默认全装懒登记、安装期零播放器零缓存、宿主可覆盖配置、可禁用，
 * 以及禁用后门面给出明确异常。
 */
package com.lzq.dusk.media

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.media.config.DuskMediaConfig
import com.lzq.dusk.media.config.DuskMediaRuntime
import com.lzq.dusk.media.player.DuskMediaException
import com.lzq.dusk.media.plugin.MediaPlugin
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskMediaPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskMediaRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskMediaRuntime.reset()
    }

    @Test
    fun installFreezesConfigurationWithoutCreatingPlayerOrCache() {
        val snapshot = DuskMVX.initialize(application)

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.MEDIA).state)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.MEDIA).source)
        assertTrue(DuskMediaRuntime.isInstalled)
        assertTrue(Dusk.media().isInstalled)
        assertEquals("安装阶段不得创建播放缓存", 0, DuskMediaRuntime.cacheCreations)
        assertEquals(
            File(application.cacheDir, DuskMediaConfig.DEFAULT_CACHE_DIR_NAME),
            DuskMediaRuntime.options()?.cacheDir,
        )
    }

    @Test
    fun hostCanOverrideMediaConfiguration() {
        val snapshot = DuskMVX.initialize(application) {
            install(MediaPlugin) {
                cacheBytes = 1024L
                handleAudioFocus = false
                pauseOnBackground = false
            }
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.MEDIA).source)
        val options = DuskMediaRuntime.options()
        assertEquals(1024L, options?.cacheBytes)
        assertEquals(false, options?.handleAudioFocus)
        assertEquals(false, options?.pauseOnBackground)
        assertEquals(0, DuskMediaRuntime.cacheCreations)
    }

    @Test
    fun disabledPluginMakesFacadeFailExplicitly() {
        val snapshot = DuskMVX.initialize(application) { disable(MediaPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.MEDIA).state)
        assertFalse(DuskMediaRuntime.isInstalled)
        assertFalse(Dusk.media().isInstalled)

        val error = runCatching { Dusk.media().createPlayer() }.exceptionOrNull()

        assertTrue("未安装时必须抛出显式异常", error is DuskMediaException)
        error as DuskMediaException
        assertEquals("dusk_error_media_not_installed", error.errorKey.value)
        assertEquals(
            DuskErrorText.resolve(application, DuskErrorKey("dusk_error_media_not_installed")),
            error.message,
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals(
            "Media 插件未安装：请先在 DuskMVX.initialize 中启用 MediaPlugin",
            error.localizedMessage(application),
        )
        assertEquals("失败调用也不得创建缓存", 0, DuskMediaRuntime.cacheCreations)
    }

    @Test
    fun rollbackClearsFrozenConfiguration() {
        DuskMVX.initialize(application)
        assertTrue(DuskMediaRuntime.isInstalled)

        DuskMediaRuntime.reset()

        assertFalse(DuskMediaRuntime.isInstalled)
        assertEquals(0, DuskMediaRuntime.cacheCreations)
        assertTrue(runCatching { Dusk.media().createPlayer() }.exceptionOrNull() is DuskMediaException)
    }
}
