/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 埋点插件阶段与内置登记测试
 */
package com.lzq.dusk.telemetry

import com.lzq.dusk.DuskBuiltInPlugins
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryPluginTest {
    @After
    fun tearDown() {
        DuskDefaultPlugins.reset()
    }

    @Test
    fun telemetryPluginIsDeferredAndDependsOnCore() {
        assertEquals(BuiltInPluginIds.TELEMETRY, TelemetryPlugin.id)
        assertEquals(InitStage.DEFERRED, TelemetryPlugin.stage)
        assertEquals(setOf(BuiltInPluginIds.CORE), TelemetryPlugin.dependencies)
        assertTrue("默认插件标识必须包含埋点", BuiltInPluginIds.TELEMETRY in DuskDefaultPlugins.ids)
    }

    @Test
    fun builtInRegistrationIncludesTelemetry() {
        DuskDefaultPlugins.reset()
        DuskBuiltInPlugins.ensureRegistered()

        assertNotNull("埋点插件必须进入默认内置注册表", DuskDefaultPlugins.find(BuiltInPluginIds.TELEMETRY))
        assertTrue(
            "默认插件顺序必须稳定包含埋点",
            DuskDefaultPlugins.ids.indexOf(BuiltInPluginIds.TELEMETRY) >= 0,
        )
    }
}
