/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 15:18"
 * @version 2.11.5
 * @description: 启动加载、失败原因、重试与页面重建的界面回归
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp")
class WanStartupScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun restoringShowsLoadingAndReadyShowsContent() {
        val state = mutableStateOf<WanStartupState>(WanStartupState.Restoring)
        compose.setContent {
            MaterialTheme {
                WanStartupGate(state.value, {}) { Text("内容") }
            }
        }

        compose.onNodeWithTag(WAN_STARTUP_LOADING_TAG).assertExists()
        compose.onNodeWithText("内容").assertDoesNotExist()

        compose.runOnIdle { state.value = WanStartupState.Ready(1L) }

        compose.onNodeWithText("内容").assertExists()
        compose.onNodeWithTag(WAN_STARTUP_LOADING_TAG).assertDoesNotExist()
    }

    @Test
    fun failedStartupShowsReasonAndRetryCanRecover() {
        val state = mutableStateOf<WanStartupState>(WanStartupState.Failed(IOException("本地会话读取失败")))
        var retries = 0
        compose.setContent {
            MaterialTheme {
                WanStartupGate(state.value, { retries += 1 }) { Text("内容") }
            }
        }

        compose.onNodeWithTag(WAN_STARTUP_FAILED_TAG).assertExists()
        compose.onNodeWithText("本地会话读取失败").assertExists()
        compose.onNodeWithTag(WAN_STARTUP_RETRY_TAG).performClick()
        compose.runOnIdle { assertEquals(1, retries) }

        compose.runOnIdle { state.value = WanStartupState.Ready(2L) }
        compose.onNodeWithText("内容").assertExists()
    }

    @Test
    fun activityRecreationKeepsObservingSameBackgroundRestore() {
        val coordinator = WanStartupCoordinator()
        val release = CompletableDeferred<Long>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch { coordinator.restore { release.await() } }
        try {
            val tester = StateRestorationTester(compose)
            tester.setContent {
                val state by coordinator.state.collectAsState()
                MaterialTheme {
                    WanStartupGate(state, {}) { Text("内容") }
                }
            }
            compose.onNodeWithTag(WAN_STARTUP_LOADING_TAG).assertExists()

            tester.emulateSavedInstanceStateRestore()
            compose.onNodeWithTag(WAN_STARTUP_LOADING_TAG).assertExists()

            release.complete(8L)
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("内容").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(WanStartupState.Ready(8L), coordinator.state.value)
        } finally {
            scope.cancel()
        }
    }
}
