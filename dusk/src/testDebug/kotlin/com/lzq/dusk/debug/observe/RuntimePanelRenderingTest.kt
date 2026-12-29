/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 11:00
 * @version 2.11.0
 * @description 四分区渲染与会话遮罩验证
 *
 * 全部测试值为合成数据，确保普通字段也默认全值遮罩。
 * 用例名被证据收集脚本按名匹配，只调整断言，不增删用例。
 */
package com.lzq.dusk.debug.observe

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.DuskRuntimePanel
import com.lzq.dusk.debug.panel.RuntimePanelContent
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeDatabaseSnapshot
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreSnapshot
import com.lzq.dusk.storage.plugin.RuntimeTableSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class RuntimePanelRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { DebugRuntime.reset(); DuskContainer.reset() }

    /** 汇总卡「最近一次告警」整段文字：当天时刻，必要时跟括注的相对时间。 */
    private companion object {
        const val SUMMARY_MOMENT_PATTERN =
            "最近慢帧 \\d{2}:\\d{2}:\\d{2}(（[^）]*）)? · 最近阻塞 \\d{2}:\\d{2}:\\d{2}(（[^）]*）)?"
    }

    private fun scrollToContent(text: String) {
        compose.onNodeWithTag("runtime-content").performScrollToNode(hasText(text, substring = true))
    }

    private fun assertTextAppears(text: String) {
        assertTrue(
            "期望出现文本：$text",
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    /** 当前已组合的全部文本，只用于正则断言；失败信息不带内容，避免合成值进入测试输出。 */
    private fun composedTexts(): List<String> =
        compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { text -> text.text }.orEmpty() }

    private fun assertTextMatches(pattern: String) {
        val regex = Regex(pattern)
        assertTrue("期望出现匹配 /$pattern/ 的文本", composedTexts().any(regex::matches))
    }

    private fun assertTextAbsent(text: String) {
        assertTrue(
            "期望不出现文本：$text",
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun fourPartitionsRenderAndLocalValuesResetToHiddenOnBackground() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig().apply { enabled = true })
        val rows = listOf(mapOf("note" to "synthetic-private-row"))
        val loader = RuntimeSnapshotLoader(compose.activity, RuntimeDataSources(
            performance = {
                PerformanceWindowSnapshot(
                    available = true, consented = true, active = true,
                    buckets = listOf(
                        PerformanceBucketSnapshot(0L, 500L, 30L, 0L, 16.7, 20.0, 60.0),
                        PerformanceBucketSnapshot(500L, 500L, 29L, 1L, 17.3, 45.0, 58.0),
                    ),
                    alerts = listOf(PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 12_000L, 1200L, 32L)),
                    startupMillis = 1200L, fullyDrawnMillis = 2300L, windowMillis = 10_000L,
                    frames = 600L, jank = 3L, fps = 58.5, slowFrameCount = 2L, mainStallCount = 1L,
                    lastSlowFrameElapsedMillis = 12_000L, lastMainStallElapsedMillis = 15_000L,
                )
            },
            cache = { listOf(RuntimeCacheStat("合成缓存", LoadState.AVAILABLE, 3, 12)) },
            localData = {
                RuntimeLocalDataSnapshot(
                    LocalDataLoadState.AVAILABLE,
                    listOf(RuntimeDatabaseSnapshot("合成库", LocalDataLoadState.AVAILABLE,
                        listOf(RuntimeTableSnapshot("合成表", LocalDataLoadState.AVAILABLE, 1L, rows, rows, "created_at")))),
                    listOf(RuntimeStoreSnapshot("合成偏好", LocalDataLoadState.AVAILABLE,
                        listOf(RuntimeStoreEntry("ordinary-name", "synthetic-private-alice", "String")))),
                )
            },
            background = {
                RuntimeBackgroundSnapshot(
                    plugins = emptyList(), telemetryInstalled = false, telemetryEnabled = false, consent = false,
                    sinkCount = 0, monitoring = false, flagState = LoadState.NOT_PROVIDED, flags = emptyMap(),
                    flagOverrideCount = null, flagRefreshedAtMillis = null, captureActive = false, captureCount = 0,
                    captureCapacity = 200, process = RuntimeProcessSnapshot(null, null, null, null, null, null, null, null, LoadState.UNSUPPORTED),
                )
            },
        ))
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }

        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.onNodeWithText("运行观测").assertExists()
        compose.onNodeWithText("只读查看本进程，不修改任何数据").assertExists()
        // 快照刚刚发布：头部说明「距离现在多久」，不再把单调时刻当时长展示。
        assertTextAppears("刚刚更新 · 含面板开销")
        assertTextAbsent("单调")
        compose.onNodeWithText("采集中").assertExists()

        scrollToContent("帧率")
        assertTextAppears("58.5")
        assertTextAppears("观测窗时长")
        assertTextAppears("1.2 s")
        scrollToContent("帧耗时趋势")
        compose.onNodeWithContentDescription("帧耗时趋势图", substring = true).assertExists()
        assertTextAppears("当前平均 17.3 ms")
        assertTextAppears("窗口峰值 45 ms")
        assertTextAppears("60 Hz 参考 16.7 ms")
        scrollToContent("慢帧告警 1")
        assertTextAppears("慢帧告警 1")
        // 最近一次告警是同一段文字：当天时刻，括注里是相对时间。
        assertTextMatches(SUMMARY_MOMENT_PATTERN)
        assertTextAbsent("单调")
        // 通用解释只在汇总卡出现一次，单条告警不再逐条重复。
        assertEquals(1, compose.onAllNodesWithText("记一条慢帧告警", substring = true).fetchSemanticsNodes().size)
        scrollToContent("持续 1.2 s · 阈值 32 ms")
        assertTextAppears("慢帧告警")
        assertTextAppears("警告")
        assertTextAppears("持续 1.2 s · 阈值 32 ms")
        assertTextMatches("^\\d{2}:\\d{2}:\\d{2}$")
        assertTextAbsent("单调")

        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        assertTextAppears("按需读取")
        // 面板开销只影响帧率与帧耗时，缓存分区不挂这条提示。
        assertTextAbsent("含面板开销")
        compose.onNodeWithText("本地缓存").assertExists()
        scrollToContent("合成缓存")
        compose.onNodeWithText("合成缓存", substring = true).assertExists()
        assertTextAppears("12 B")
        assertTextAppears("可用")

        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        assertTextAppears("定时刷新")
        scrollToContent("全局协程队列 未提供")
        compose.onNodeWithText("全局协程队列 未提供", substring = true).assertExists()
        assertTextAppears("后台任务（WorkManager） 未提供")

        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.onNodeWithText("本地数据").assertExists()
        compose.onNodeWithText("显示本区值").assertExists()
        scrollToContent("ordinary-name")
        compose.onNodeWithText("ordinary-name", substring = true).assertExists()
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertDoesNotExist()
        compose.onNodeWithText("synthetic-private-row", substring = true).assertDoesNotExist()
        assertTextAppears("••••")
        scrollToContent("隐私遮罩")
        compose.onNodeWithTag("runtime-reveal").performClick()
        compose.onNodeWithText("隐藏本区值").assertExists()
        scrollToContent("synthetic-private-alice")
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertExists()
        scrollToContent("synthetic-private-row")
        compose.onNodeWithText("synthetic-private-row", substring = true).assertExists()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        scrollToContent("ordinary-name")
        compose.onNodeWithText("ordinary-name", substring = true).assertExists()
        compose.onNodeWithText("synthetic-private-alice", substring = true).assertDoesNotExist()
        scrollToContent("note")
        compose.onNodeWithText("synthetic-private-row", substring = true).assertDoesNotExist()
        scrollToContent("隐私遮罩")
        compose.onNodeWithText("显示本区值").assertExists()
        scrollToContent("运行观测")
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText("继续采样").assertExists()
        compose.onNodeWithText("已暂停").assertExists()
        assertTextAppears("已暂停：暂停期间不刷新，刷新不可用；以下为暂停时的数据。")
        compose.onNodeWithTag("runtime-refresh").assertIsNotEnabled()
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText("暂停采样").assertExists()
        compose.onNodeWithText("按需读取").assertExists()
        compose.onNodeWithTag("runtime-refresh").assertIsEnabled()
    }

    @Test fun disablingDebugImmediatelyRemovesEntry() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
        compose.setContent { MaterialTheme { DuskRuntimePanel() } }
        compose.onNodeWithTag("dusk-runtime-panel").assertExists()
        compose.runOnIdle { DebugRuntime.reset() }
        compose.onNodeWithTag("dusk-runtime-panel").assertDoesNotExist()
    }
}
