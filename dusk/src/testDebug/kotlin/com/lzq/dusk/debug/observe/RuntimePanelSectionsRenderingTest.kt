/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 11:15
 * @version 2.11.0
 * @description 运行观测面板各分区内容、空态、失败态与遮罩回归
 *
 * 只使用合成快照，验证中英文标签、单位换算、状态分组与会话遮罩复位；
 * 实拍返修后的文案变化（相对时间、当天时刻、稀疏帧样本）在此同步。
 */
package com.lzq.dusk.debug.observe

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.RuntimePanelContent
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeDatabaseSnapshot
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreEntry
import com.lzq.dusk.storage.plugin.RuntimeStoreSnapshot
import com.lzq.dusk.storage.plugin.RuntimeTableSnapshot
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
class RuntimePanelSectionsRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val mb = 1024L * 1024L
    private val gb = 1024L * 1024L * 1024L

    @After fun reset() { DebugRuntime.reset(); DuskContainer.reset() }

    private fun installDebug() {
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig().apply { enabled = true })
    }

    private fun emptyBackground() = RuntimeBackgroundSnapshot(
        plugins = emptyList(),
        workState = LoadState.NOT_PROVIDED,
        coroutineState = LoadState.NOT_PROVIDED,
        telemetryInstalled = false,
        telemetryEnabled = false,
        consent = false,
        sinkCount = 0,
        monitoring = false,
        telemetryBufferState = LoadState.NOT_PROVIDED,
        flagState = LoadState.NOT_PROVIDED,
        flags = emptyMap(),
        flagOverrideCount = null,
        flagRefreshedAtMillis = null,
        captureActive = false,
        captureCount = 0,
        captureCapacity = 200,
        process = RuntimeProcessSnapshot(null, null, null, null, null, null, null, null, LoadState.UNSUPPORTED),
    )

    private fun loader(
        performance: () -> PerformanceWindowSnapshot = { PerformanceWindowSnapshot(true, true, true) },
        cache: suspend () -> List<RuntimeCacheStat> = { emptyList() },
        localData: suspend () -> RuntimeLocalDataSnapshot = {
            RuntimeLocalDataSnapshot(LocalDataLoadState.AVAILABLE, emptyList(), emptyList())
        },
        background: suspend () -> RuntimeBackgroundSnapshot = { emptyBackground() },
    ) = RuntimeSnapshotLoader(compose.activity, RuntimeDataSources(performance, cache, localData, background))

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

    @Test fun performanceUnavailableShowsChineseReasonInsteadOfRawFlags() {
        installDebug()
        val loader = loader(performance = { PerformanceWindowSnapshot(false, false, false) })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithText("遥测不可用").assertExists()
        scrollToContent("暂无采样数据")
        compose.onNodeWithText("暂无采样数据").assertExists()
        assertTextAppears("遥测插件未安装或未启用")
        compose.onNodeWithText("available=", substring = true).assertDoesNotExist()
        compose.onNodeWithText("consented=", substring = true).assertDoesNotExist()
        compose.onNodeWithText("active=", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun englishPanelRendersTitleEmptyStateAndSamplingActions() {
        installDebug()
        val loader = loader(performance = { PerformanceWindowSnapshot(false, false, false) })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }

        compose.onNodeWithText("Runtime observer").assertExists()
        compose.onNodeWithText("Telemetry unavailable").assertExists()
        scrollToContent("No sampling data yet")
        compose.onNodeWithText("No sampling data yet").assertExists()
        assertTextAppears("The telemetry plugin is not installed or enabled")
        compose.onNodeWithText("Refresh").assertExists()
        compose.onNodeWithText("Pause sampling").assertExists()
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.onNodeWithText("Resume sampling").assertExists()
        compose.onAllNodesWithText("Paused").assertCountEquals(2)
    }

    @Test fun performanceEmptyBucketsShowNoSamplingData() {
        installDebug()
        val loader = loader()
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithText("实时采集中").assertExists()
        // 窗口没有帧时显示未知与中性说明，不再出现红色 0.0 FPS。
        compose.onAllNodesWithText("0.0", substring = true).assertCountEquals(0)
        assertTextAppears("窗口内暂无帧样本")
        scrollToContent("画面静止时不产生帧")
        assertTextAppears("画面静止时不产生帧")
        assertTextAbsent("暂无有效帧时段")
        scrollToContent("帧耗时趋势")
        compose.onNodeWithText("暂无采样数据").assertExists()
        assertTextAppears("当前窗口尚未产生有帧的采样桶")
    }

    @Test fun performanceAlertsRenderChineseNamesAndThresholds() {
        installDebug()
        val loader = loader(performance = {
            PerformanceWindowSnapshot(
                available = true, consented = true, active = true,
                alerts = listOf(
                    PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 12_000L, 1200L, 32L),
                    PerformanceAlertSnapshot(PerformanceAlertKind.MAIN_STALL, 15_000L, 250L, 200L),
                ),
                frames = 100L, jank = 0L, fps = 60.0, slowFrameCount = 1L, mainStallCount = 1L,
                lastSlowFrameElapsedMillis = 12_000L, lastMainStallElapsedMillis = 15_000L,
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        scrollToContent("慢帧告警 1")
        assertTextAppears("慢帧告警 1")
        assertTextAppears("主线程阻塞 1")
        // 单调时刻换成当天时刻，便于与日志对照。
        // 最近一次告警是同一段文字：当天时刻，必要时跟括注的相对时间。
        assertTextMatches(SUMMARY_MOMENT_PATTERN)
        assertTextAbsent("单调")
        // 通用解释只在汇总卡出现一次，单条告警不再逐条重复。
        assertEquals(1, compose.onAllNodesWithText("记一条慢帧告警", substring = true).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("记一条阻塞告警", substring = true).fetchSemanticsNodes().size)
        scrollToContent("持续 1.2 s · 阈值 32 ms")
        assertTextAppears("慢帧告警")
        assertTextAppears("警告")
        assertTextAppears("持续 1.2 s · 阈值 32 ms")
        assertTextMatches("^\\d{2}:\\d{2}:\\d{2}$")
        scrollToContent("持续 250 ms · 阈值 200 ms")
        assertTextAppears("主线程阻塞")
        assertTextAppears("严重")
        assertTextAppears("持续 250 ms · 阈值 200 ms")
        assertTextAbsent("单调")
    }

    @Test fun cacheCardsFormatUnitsLimitsAndStateBadges() {
        installDebug()
        val loader = loader(cache = {
            listOf(
                RuntimeCacheStat("网络磁盘缓存", LoadState.AVAILABLE, count = 12L, bytes = 1536L, limitBytes = 3072L),
                RuntimeCacheStat("抓包内存缓冲（文本估算）", LoadState.AVAILABLE, count = 5L, bytes = 2048L, estimated = true),
                RuntimeCacheStat("图片缓存（宿主未提供统计）", LoadState.NOT_PROVIDED),
                RuntimeCacheStat("诊断目录", LoadState.PARTIAL, count = 2L, bytes = 300L, partial = true),
                RuntimeCacheStat("异常目录", LoadState.ERROR, partial = true),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        scrollToContent("只统计已知目录")
        assertTextAppears("只统计已知目录，不读取内容或创建缓存")
        // 状态的通用含义只在分区引导说明一次。
        assertTextAppears("部分目录读取失败或超出统计预算，数值不完整")
        assertTextAppears("未提供表示宿主未提供该项统计，不代表空缓存")
        assertTextAppears("已知大小合计")
        assertEquals(1, compose.onAllNodesWithText("宿主未提供该项统计", substring = true).fetchSemanticsNodes().size)
        scrollToContent("网络磁盘缓存")
        assertTextAppears("1.5 KB")
        assertTextAppears("3 KB")
        assertTextAppears("已用 1.5 KB / 3 KB（50%）")
        scrollToContent("抓包内存缓冲（文本估算）")
        assertTextAppears("估算值")
        assertTextAppears("大小为文本内容长度估算")
        // 分类名整串保留，夹具设备用例以它定位。
        scrollToContent("图片缓存（宿主未提供统计）")
        compose.onNodeWithText("图片缓存（宿主未提供统计）", substring = true).assertExists()
        assertTextAppears("未提供")
        scrollToContent("诊断目录")
        assertTextAppears("部分可用")
        assertTextAppears("统计不完整")
        scrollToContent("异常目录")
        assertTextAppears("读取失败")
        assertTextAppears("读取失败，可点击刷新重试")
    }

    @Test fun localDataRendersTablesSelectionAndEmptyGuides() {
        installDebug()
        val rows = listOf(mapOf("name" to "synthetic-row-alice"))
        val loader = loader(localData = {
            RuntimeLocalDataSnapshot(
                LocalDataLoadState.AVAILABLE,
                listOf(
                    RuntimeDatabaseSnapshot(
                        "orders", LocalDataLoadState.AVAILABLE,
                        listOf(RuntimeTableSnapshot("users", LocalDataLoadState.AVAILABLE, 42L, rows, rows, "created_at")),
                    ),
                    RuntimeDatabaseSnapshot("archive", LocalDataLoadState.NOT_INITIALIZED, emptyList()),
                ),
                listOf(RuntimeStoreSnapshot("settings", LocalDataLoadState.AVAILABLE, listOf(
                    RuntimeStoreEntry("theme", "synthetic-theme-dark", "String"),
                ))),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        assertTextAppears("只读查看已登记实例")
        scrollToContent("行数 42")
        assertTextAppears("行数 42")
        assertTextAppears("orders")
        scrollToContent("最近 1 行")
        assertTextAppears("按 created_at 降序，附主键次序")
        scrollToContent("name")
        compose.onNodeWithText("synthetic-row-alice", substring = true).assertDoesNotExist()
        scrollToContent("theme")
        compose.onNodeWithText("synthetic-theme-dark", substring = true).assertDoesNotExist()
        scrollToContent("隐私遮罩")
        compose.onNodeWithTag("runtime-reveal").performClick()
        scrollToContent("synthetic-row-alice")
        compose.onNodeWithText("synthetic-row-alice", substring = true).assertExists()
        scrollToContent("synthetic-theme-dark")
        compose.onNodeWithText("synthetic-theme-dark", substring = true).assertExists()
        scrollToContent("archive")
        compose.onNodeWithTag("runtime-db-1").performClick()
        scrollToContent("archive 暂无数据表")
        assertTextAppears("archive 暂无数据表（未初始化）")
        scrollToContent("orders")
        compose.onNodeWithTag("runtime-db-0").performClick()
        scrollToContent("行数 42")
        assertTextAppears("行数 42")
    }

    @Test fun localDataEmptyGuidesDoNotPretendEmpty() {
        installDebug()
        val loader = loader(localData = {
            RuntimeLocalDataSnapshot(LocalDataLoadState.NOT_INITIALIZED, emptyList(), emptyList())
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-LOCAL_DATA").performClick()
        compose.onNodeWithText("未初始化").assertExists()
        scrollToContent("数据库未登记")
        compose.onNodeWithText("数据库未登记，不自动建库。").assertExists()
        scrollToContent("键值存储未创建")
        compose.onNodeWithText("键值存储未创建，不自动初始化或写入。").assertExists()
    }

    @Test fun backgroundGroupsReadableUnitsAndResetsFlagMask() {
        installDebug()
        val loader = loader(background = {
            RuntimeBackgroundSnapshot(
                plugins = listOf(RuntimePluginSnapshot("com.lzq.pay", "INSTALLED", "STARTUP", 320L)),
                workState = LoadState.NOT_PROVIDED,
                coroutineState = LoadState.NOT_PROVIDED,
                telemetryInstalled = true, telemetryEnabled = true, consent = true,
                sinkCount = 2, monitoring = true,
                telemetryBufferState = LoadState.NOT_PROVIDED,
                flagState = LoadState.AVAILABLE,
                flags = mapOf("feature.pay" to "synthetic-flag-secret", "feature.chat" to "off"),
                flagOverrideCount = 1,
                flagRefreshedAtMillis = 1_700_000_000_000L,
                captureActive = true, captureCount = 50, captureCapacity = 200,
                process = RuntimeProcessSnapshot(
                    heapUsedBytes = 128L * mb, heapTotalBytes = 256L * mb, heapMaxBytes = 512L * mb,
                    totalPssBytes = 200L * mb, javaPssBytes = 120L * mb, nativePssBytes = 80L * mb,
                    volumeTotalBytes = 8L * gb, volumeAvailableBytes = 6L * gb,
                    state = LoadState.AVAILABLE,
                ),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        scrollToContent("全局协程队列 未提供")
        compose.onNodeWithText("全局协程队列 未提供", substring = true).assertExists()
        scrollToContent("遥测服务")
        assertTextAppears("遥测服务 已安装")
        assertTextAppears("用户同意 已同意")
        assertTextAppears("下游接收方 2 个")
        scrollToContent("抓包缓冲")
        assertTextAppears("抓包中")
        assertTextAppears("已缓冲 50 / 200 条（25%）")
        scrollToContent("进程内存与数据卷")
        assertTextAppears("128 MB / 256 MB")
        assertTextAppears("上限 512 MB · 已用 50%")
        assertTextAppears("可用 6 GB / 8 GB")
        assertTextAppears("可用空间不等于本应用目录占用 · 已用 25%")
        assertTextAppears("200 MB")
        assertTextAppears("120 MB")
        assertTextAppears("80 MB")
        scrollToContent("功能开关")
        assertTextAppears("覆盖项")
        assertTextAppears("最近刷新")
        scrollToContent("feature.pay")
        assertTextAppears("feature.pay")
        compose.onNodeWithText("synthetic-flag-secret", substring = true).assertDoesNotExist()
        scrollToContent("插件状态")
        scrollToContent("com.lzq.pay")
        assertTextAppears("启动阶段 · 耗时 320 ms")
        scrollToContent("隐私遮罩")
        compose.onNodeWithTag("runtime-reveal").performClick()
        scrollToContent("feature.pay")
        compose.onNodeWithText("synthetic-flag-secret", substring = true).assertExists()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        scrollToContent("全局协程队列 未提供")
        compose.onNodeWithText("全局协程队列 未提供", substring = true).assertExists()
        scrollToContent("feature.pay")
        compose.onNodeWithText("synthetic-flag-secret", substring = true).assertDoesNotExist()
        scrollToContent("隐私遮罩")
        compose.onNodeWithText("显示本区值").assertExists()
    }

    @Test fun sectionFailureUsesFriendlyStateWithoutExceptionText() {
        installDebug()
        val loader = loader(background = { error("synthetic-secret-detail") })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        scrollToContent("尚无后台快照")
        assertTextAppears("尚无后台快照")
        assertTextAppears("读取失败")
        assertTextAppears("读取后台状态读取失败")
        compose.onNodeWithText("synthetic-secret-detail", substring = true).assertDoesNotExist()
    }
}
