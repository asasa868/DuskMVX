/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试插件阶段、内置登记与回滚测试
 */
package com.lzq.dusk.debug

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskBuiltInPlugins
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DebugPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskDefaultPlugins.reset()
        DuskNetworkRuntime.reset()
        DebugRuntime.reset()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskDefaultPlugins.reset()
        DuskContainer.reset()
    }

    @Test
    fun pluginIsStartupAndDependsOnCoreAndNetwork() {
        assertEquals(BuiltInPluginIds.DEBUG, DebugPlugin.id)
        assertEquals(InitStage.STARTUP, DebugPlugin.stage)
        assertEquals(setOf(BuiltInPluginIds.CORE, BuiltInPluginIds.NETWORK), DebugPlugin.dependencies)
        assertTrue(BuiltInPluginIds.DEBUG in DuskDefaultPlugins.ids)
    }

    @Test
    fun builtInRegistrationIncludesDebug() {
        DuskBuiltInPlugins.ensureRegistered()

        assertNotNull(DuskDefaultPlugins.find(BuiltInPluginIds.DEBUG))
    }

    @Test
    fun rollbackDisablesDebugAndClearsHooks() {
        DuskContainer.current().isDebug = true
        var rollback: (() -> Unit)? = null
        DebugPlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@DebugPluginTest.application
                override val container: DuskContainer = DuskContainer.current()
                override val source: PluginSource = PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) {
                    rollback = action
                }
            },
            DebugPlugin.createConfig(),
        )
        assertTrue(DuskDebug.enabled)

        rollback!!.invoke()

        assertFalse(DuskDebug.enabled)
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
    }
}
