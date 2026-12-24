/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:45
 * @version 2.11.0
 * @description 发布变体零激活回归
 *
 * 即使宿主强制开启开发配置，新入口也没有语义节点或采集副作用。
 */
package com.lzq.dusk.debug

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.DuskRuntimePanel
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimeReleaseIsolationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { DebugRuntime.reset(); DuskNetworkRuntime.reset(); DuskStorageRuntime.reset(); DuskContainer.reset() }

    @Test fun explicitDevelopmentConfigurationCannotActivateRuntimePanel() {
        val filesBefore = compose.activity.cacheDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(compose.activity.cacheDir).path }.toSet()
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig().apply { enabled = true })
        DuskDebug.registerRoomPreviewOrder("private", "table", "column")
        compose.setContent { DuskRuntimePanel() }
        compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
        assertFalse(DuskDebug.enabled)
        assertFalse(DuskDebug.captureActive)
        assertTrue(DuskDebug.records().value.isEmpty())
        assertTrue(DuskDebug.dataStoreNames().isEmpty())
        assertTrue(DuskDebug.roomDatabaseNames().isEmpty())
        assertNull(DuskNetworkDebugHooks.observer)
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        assertEquals(0, DuskStorageRuntime.storeCreations)
        assertFalse(DuskDebug.exportDiagnostics().contains("private"))
        assertEquals(filesBefore, compose.activity.cacheDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(compose.activity.cacheDir).path }.toSet())
    }
}
