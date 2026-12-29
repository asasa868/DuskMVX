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

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.debug.panel.DuskDebugPanel
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class DuskDebugPanelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        DuskStorageRuntime.reset()
        DebugRuntime.reset()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        DuskStorageRuntime.reset()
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
    @Config(qualifiers = "en-rUS")
    fun englishPanelRendersTranslatedActionsAndSections() {
        installEnabledDebug()

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.onNodeWithText("DuskMVX debug panel").assertIsDisplayed()
        compose.onNodeWithText("Clear records").assertIsDisplayed()
        compose.onNodeWithText("Export diagnostics").assertIsDisplayed()
        compose.onNodeWithText("Network capture", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Local data", substring = true).assertExists()
    }

    @Test
    fun enabledPanelRendersActionsAndSections() {
        installEnabledDebug()

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.onNodeWithTag("dusk-debug-panel").assertIsDisplayed()
        compose.onNodeWithTag("debug-clear").assertIsDisplayed()
        compose.onNodeWithTag("debug-export").assertIsDisplayed()
        compose.onNodeWithText("网络抓包", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("debug-refresh-data").assertExists()
        compose.onNodeWithTag("debug-reveal-sensitive").assertExists()
        compose.onNodeWithText("本地数据", substring = true).assertExists()
    }

    @Test
    fun localDataMasksSensitiveValuesUntilRevealed() {
        val hidden = hiddenValue()
        val store = DuskStorageRuntime.dataStore(application(), "debug-panel-store")
        runBlocking { store.edit { prefs -> prefs[stringPreferencesKey("apiToken")] = "panel-secret" } }
        installEnabledDebug()

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(hidden, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("panel-secret", substring = true).assertDoesNotExist()

        compose.onNodeWithTag("dusk-debug-panel")
            .performScrollToNode(hasTestTag("debug-reveal-sensitive"))
        compose.onNodeWithTag("debug-reveal-sensitive").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("panel-secret", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText("panel-secret", substring = true).assertExists()
    }

    @Test
    fun localDataReadFailureShowsErrorInsteadOfCrashing() {
        val failingStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("坏文件") }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("坏文件")
        }
        installEnabledDebug()
        installStorage { _, _ -> failingStore }
        DuskStorageRuntime.dataStore(application(), "broken-store")

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("broken-store", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("读取失败", substring = true).assertExists()
    }

    @Test
    fun localDataListsAreBounded() {
        val empty = emptyPreferences()
        installEnabledDebug()
        installStorage { _, _ ->
            object : DataStore<Preferences> {
                override val data: Flow<Preferences> = flowOf(empty)
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = empty
            }
        }
        repeat(17) { DuskStorageRuntime.dataStore(application(), "bounded-$it") }

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("数据量超过面板上限", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("最多展示 16 个 DataStore", 16, compose.onAllNodesWithText("DataStore：bounded-", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun revealSensitiveResetsAfterBackground() {
        val hidden = hiddenValue()
        val store = DuskStorageRuntime.dataStore(application(), "debug-panel-lifecycle")
        runBlocking { store.edit { prefs -> prefs[stringPreferencesKey("apiToken")] = "panel-secret" } }
        installEnabledDebug()

        compose.setContent { MaterialTheme { DuskDebugPanel() } }

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(hidden, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("dusk-debug-panel")
            .performScrollToNode(hasTestTag("debug-reveal-sensitive"))
        compose.onNodeWithTag("debug-reveal-sensitive").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("panel-secret", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("panel-secret", substring = true).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(hidden, substring = true).assertExists()
    }

    @Test
    fun localDataShowsRoomTablesAndRows() {
        val database = Room.inMemoryDatabaseBuilder(application(), DebugRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking { database.rows().insert(DebugRowEntity(1, "alice", null)) }
            DuskStorageRuntime.registerDatabase("panel-db", database)
            installEnabledDebug()

            compose.setContent { MaterialTheme { DuskDebugPanel() } }

            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("表 debug_rows", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("表 debug_rows", substring = true).assertExists()
            compose.onNodeWithText("alice", substring = true).assertExists()
        } finally {
            database.close()
        }
    }

    private fun application(): Application = ApplicationProvider.getApplicationContext()

    private fun hiddenValue(): String = compose.activity.getString(R.string.dusk_text_debug_panel_hidden)

    private fun installStorage(factory: (Context, String) -> DataStore<Preferences>) {
        StoragePlugin.install(
            object : DuskPluginContext {
                override val application: Application = application()
                override val container: DuskContainer = DuskContainer.current()
                override val source: PluginSource = PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            StoragePlugin.createConfig().apply { dataStoreFactory = factory },
        )
    }

    private fun installEnabledDebug() {
        DuskContainer.current().isDebug = true
        DebugPlugin.install(
            object : com.lzq.dusk.core.plugin.DuskPluginContext {
                override val application: Application = application()
                override val container: DuskContainer = DuskContainer.current()
                override val source: com.lzq.dusk.core.plugin.PluginSource =
                    com.lzq.dusk.core.plugin.PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            DebugConfig(),
        )
    }
}
