/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/24 10:30"
 * @version 2.11.0
 * @description: 调试页运行观测与旧调试面板切换的组件回归
 *
 * 用 Robolectric 挂载真实页面，验证默认只显示运行观测、切到旧调试页签后互斥挂载，
 * 以及调试关闭时设置入口隐藏、运行观测不渲染、旧面板保持未启用说明。
 */
package com.example.duskmvx.wanandroid

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class DebugPanelScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        resetDusk()
    }

    @After
    fun tearDown() {
        resetDusk()
    }

    @Test
    fun defaultsToRuntimePanelAndSwitchesToLegacyPanelExclusively() {
        initializeDusk(enableDebug = true)

        assertTrue("调试启用时设置页入口应可见", debugPanelEntryVisible())
        compose.setContent { MaterialTheme { DebugPanelScreen() } }
        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.onNodeWithTag("dusk-debug-panel").assertDoesNotExist()

        compose.onNode(hasText("调试面板") and hasClickAction()).performClick()

        compose.onNodeWithTag("dusk-debug-panel").assertExists()
        compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
        compose.onNodeWithText("网络抓包", substring = true).assertExists()
    }

    @Test
    fun disabledDebugHidesEntryAndRuntimePanel() {
        initializeDusk(enableDebug = false)

        assertFalse("调试关闭时设置页入口必须隐藏", debugPanelEntryVisible())
        compose.setContent { MaterialTheme { DebugPanelScreen() } }
        compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
        compose.onNodeWithTag("dusk-debug-panel").assertDoesNotExist()

        compose.onNode(hasText("调试面板") and hasClickAction()).performClick()

        compose.onNodeWithTag("dusk-debug-panel").assertExists()
        compose.onNodeWithText("调试未启用", substring = true).assertExists()
    }

    private fun initializeDusk(enableDebug: Boolean) {
        DuskMVX.initialize(RuntimeEnvironment.getApplication()) {
            install(CorePlugin) { this.debug = enableDebug }
        }
    }

    private fun resetDusk() {
        DuskContainer.reset()
        DuskStorageRuntime.reset()
    }
}
