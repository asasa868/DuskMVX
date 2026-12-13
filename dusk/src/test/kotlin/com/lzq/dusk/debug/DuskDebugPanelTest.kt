/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试面板渲染冒烟测试
 *
 * 未启用与启用两种状态都必须可组合且不崩溃；启用状态展示清空与导出入口。
 */
package com.lzq.dusk.debug

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.DuskDebugPanel
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskDebugPanelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        DebugRuntime.reset()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun disabledPanelRendersStatusWithoutCrash() {
        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.onNodeWithTag("dusk-debug-panel").assertIsDisplayed()
        compose.onNodeWithText("调试未启用", substring = true).assertIsDisplayed()
    }

    @Test
    fun enabledPanelRendersActionsAndSections() {
        DuskContainer.current().isDebug = true
        DebugPlugin.install(
            object : com.lzq.dusk.core.plugin.DuskPluginContext {
                override val application: android.app.Application =
                    androidx.test.core.app.ApplicationProvider.getApplicationContext()
                override val container: DuskContainer = DuskContainer.current()
                override val source: com.lzq.dusk.core.plugin.PluginSource =
                    com.lzq.dusk.core.plugin.PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            DebugConfig(),
        )

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.onNodeWithTag("dusk-debug-panel").assertIsDisplayed()
        compose.onNodeWithTag("debug-clear").assertIsDisplayed()
        compose.onNodeWithTag("debug-export").assertIsDisplayed()
        compose.onNodeWithText("网络抓包", substring = true).assertIsDisplayed()
    }
}
