/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:40
 * @version 2.0.0
 * @description: 覆写配置的宿主应用测试
 *
 * 验证宿主只覆写一个内置插件时，该插件变为宿主覆盖来源，其余插件仍保留默认来源。
 */
package com.lzq.dusk

import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.support.ConfiguredTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = ConfiguredTestApplication::class)
class DuskApplicationConfiguredTest {
    private lateinit var application: ConfiguredTestApplication
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        DuskContainer.reset()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        application = ApplicationProvider.getApplicationContext()
        application.onCreate()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun hostConfiguredPluginOverridesDefaultSource() {
        val snapshot = DuskMVX.snapshot()

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.LOGGING).source)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.CORE).source)
        assertTrue(DuskLog.isEnabled)
    }
}
