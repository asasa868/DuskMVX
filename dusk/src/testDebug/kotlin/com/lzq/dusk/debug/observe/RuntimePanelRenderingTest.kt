/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 11:00
 * @version 2.11.0
 * @description 四分区渲染与会话遮罩验证
 *
 * 全部测试值为合成数据，确保普通字段也默认全值遮罩。
 */
package com.lzq.dusk.debug.observe

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.DuskRuntimePanel
import com.lzq.dusk.debug.panel.RuntimePanelContent
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreEntry
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimePanelRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { DebugRuntime.reset(); DuskContainer.reset() }

    @Test fun fourPartitionsRenderAndLocalValuesResetToHiddenOnBackground() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig().apply { enabled = true })
        val loader = RuntimeSnapshotLoader(compose.activity, RuntimeDataSources(
            performance = { PerformanceWindowSnapshot(true, true, true, frames = 60, fps = 60.0, windowMillis = 1_000) },
            cache = { listOf(RuntimeCacheStat("合成缓存", LoadState.AVAILABLE, 3, 12)) },
            localData = { RuntimeLocalDataSnapshot(LocalDataLoadState.AVAILABLE, emptyList(),
                listOf(RuntimeStoreSnapshot("合成偏好", LocalDataLoadState.AVAILABLE,
                    listOf(RuntimeStoreEntry("ordinary-name", "synthetic-private-alice", "String"))))) },
            background = { RuntimeBackgroundSnapshot(
                plugins = emptyList(), telemetryInstalled = false, telemetryEnabled = false, consent = false,
                sinkCount = 0, monitoring = false, flagState = LoadState.NOT_PROVIDED, flags = emptyMap(),
                flagOverrideCount = null, flagRefreshedAtMillis = null, captureActive = false, captureCount = 0,
                captureCapacity = 200, process = RuntimeProcessSnapshot(null, null, null, null, null, null, null, null, LoadState.UNSUPPORTED),
            ) },
        ))
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithText("帧 60", substring = true).assertExists()
        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        compose.onNodeWithText("合成缓存", substring = true).assertExists()
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        compose.onNodeWithText("全局协程队列 未提供", substring = true).assertExists()
        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("runtime-reveal").performClick()
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertExists()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertDoesNotExist()
        compose.onNodeWithText("显示本区值").assertExists()
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText("继续采样").assertExists()
    }

    @Test fun disablingDebugImmediatelyRemovesEntry() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
        compose.setContent { MaterialTheme { DuskRuntimePanel() } }
        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.runOnIdle { DebugRuntime.reset() }
        compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
    }
}
