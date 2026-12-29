/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 13:40
 * @version 2.11.0
 * @description 运行观测面板实拍返修回归：暂停语义、相对时间、稀疏帧样本、趋势图例与插件本地化名称
 *
 * 每个用例对应当次实拍反馈的一处问题；只使用合成快照与注入的时钟，不依赖真实时间流逝。
 */
package com.lzq.dusk.debug.observe

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.debug.panel.RuntimePanelContent
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class RuntimePanelFeedbackRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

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

    /** 样本充足时的常规性能快照：600 帧、卡顿 3 帧、58.5 FPS。 */
    private fun healthySample() = PerformanceWindowSnapshot(
        available = true, consented = true, active = true, windowMillis = 10_000L,
        frames = 600L, jank = 3L, fps = 58.5, slowFrameCount = 2L, mainStallCount = 1L,
        startupMillis = 1200L, fullyDrawnMillis = 2300L,
    )

    private fun loader(
        performance: () -> PerformanceWindowSnapshot = { healthySample() },
        cache: suspend () -> List<RuntimeCacheStat> = { emptyList() },
        localData: suspend () -> RuntimeLocalDataSnapshot = {
            RuntimeLocalDataSnapshot(LocalDataLoadState.AVAILABLE, emptyList(), emptyList())
        },
        background: suspend () -> RuntimeBackgroundSnapshot = { emptyBackground() },
    ) = RuntimeSnapshotLoader(compose.activity, RuntimeDataSources(performance, cache, localData, background))

    private fun scrollToContent(text: String) {
        compose.onNodeWithTag("runtime-content").performScrollToNode(hasText(text, substring = true))
    }

    private fun count(text: String): Int =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    private fun assertTextAppears(text: String) {
        assertTrue("期望出现文本：$text", count(text) > 0)
    }

    private fun assertTextAbsent(text: String) {
        assertTrue("期望不出现文本：$text", count(text) == 0)
    }

    /** 当前已组合的全部文本，只用于正则断言；失败信息不带内容，避免合成值进入测试输出。 */
    private fun composedTexts(): List<String> =
        compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { text -> text.text }.orEmpty() }

    private fun assertTextMatches(pattern: String) {
        val regex = Regex(pattern)
        assertTrue("期望出现匹配 /$pattern/ 的文本", composedTexts().any(regex::matches))
    }

    /**
     * 指标卡内数值文字的颜色，用于确认稀疏帧样本使用中性色而不是告警色。
     * 按位置定位：与标签左对齐、紧随其后的那段文字就是该卡的数值。
     */
    private fun tileTextColor(label: String, value: String): Int? {
        val labelBounds = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val nodes = compose.onAllNodesWithText(value, useUnmergedTree = true)
        val index = nodes.fetchSemanticsNodes().withIndex()
            .filter { (_, node) ->
                val bounds = node.boundsInRoot
                kotlin.math.abs(bounds.left - labelBounds.left) < 1f && bounds.top >= labelBounds.bottom - 1f
            }
            .minByOrNull { (_, node) -> node.boundsInRoot.top }
            ?.index
            ?: return null
        val results = mutableListOf<TextLayoutResult>()
        nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { val _ = it(results) }
        return results.singleOrNull()?.layoutInput?.style?.color?.toArgb()
    }

    @Test fun headerShowsRelativeUpdateTimeInsteadOfMonotonicDuration() {
        installDebug()
        val loader = loader()
        compose.setContent {
            MaterialTheme {
                // 快照时间戳由加载器按系统单调时钟盖章；这里把「现在」拨后 30 秒。
                RuntimePanelContent(suppliedLoader = loader, elapsedRealtime = { SystemClock.elapsedRealtime() + 30_000L })
            }
        }

        // 快照在「现在」之后才发布，实际年龄是 29 到 30 秒，个位留出余量。
        assertTextMatches("(29|30) 秒前更新 · 含面板开销")
        assertTextAbsent("单调")
        assertTextAbsent("小时")

        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        assertTextMatches("^(29|30) 秒前更新$")
        assertTextAbsent("含面板开销")
        compose.onNodeWithTag("runtime-pause").performClick()
        // 暂停后头部说明数据停在暂停时刻；缓存分区只有头部胶囊一处「已暂停」。
        compose.onNodeWithText("已暂停").assertExists()
        assertTextMatches("已暂停 · 最后更新 (29|30) 秒前")
        // 按需读取的分区不挂「实时」字样，只说明数据停在暂停时刻且刷新不可用。
        assertTextAppears("已暂停：暂停期间不刷新，刷新不可用；以下为暂停时的数据。")
        compose.onNodeWithTag("runtime-refresh").assertIsNotEnabled()
    }

    @Test fun zeroFrameWindowShowsUnknownInNeutralToneInsteadOfRedZero() {
        installDebug()
        val loader = loader(performance = {
            PerformanceWindowSnapshot(
                available = true, consented = true, active = true, windowMillis = 526L,
                frames = 0L, jank = 0L, fps = 0.0, slowFrameCount = 0L, mainStallCount = 1L,
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }

        compose.onAllNodesWithText("0.0", substring = true).assertCountEquals(0)
        assertEquals(lightColorScheme().onSurface.toArgb(), tileTextColor("帧率", "—"))
        assertEquals(lightColorScheme().onSurface.toArgb(), tileTextColor("卡顿帧", "0"))
        assertEquals(lightColorScheme().onSurface.toArgb(), tileTextColor("慢帧", "0"))
        // 主线程阻塞是真实事件，不随帧样本多少褪色。
        assertEquals(lightColorScheme().error.toArgb(), tileTextColor("主线程阻塞", "1"))
        assertTrue("帧率与卡顿帧都应说明窗口内没有帧样本", count("窗口内暂无帧样本") >= 2)
        assertTextAbsent("暂无有效帧时段")
        scrollToContent("画面静止时不产生帧")
        assertTextAppears("窗口内暂无帧样本：画面静止时不产生帧，帧率不代表流畅度；请在滚动或操作页面时观察。")
    }

    @Test fun lowFrameWindowUsesNeutralToneAndSampleHint() {
        installDebug()
        val loader = loader(performance = {
            PerformanceWindowSnapshot(
                available = true, consented = true, active = true, windowMillis = 2_000L,
                frames = 4L, jank = 4L, fps = 2.0, slowFrameCount = 4L, mainStallCount = 1L,
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }

        val neutral = lightColorScheme().onSurface.toArgb()
        assertEquals(neutral, tileTextColor("帧率", "2.0"))
        assertEquals(neutral, tileTextColor("卡顿帧", "4"))
        assertEquals(neutral, tileTextColor("慢帧", "4"))
        assertNotEquals(lightColorScheme().error.toArgb(), tileTextColor("帧率", "2.0"))
        compose.onNodeWithText("样本过少").assertExists()
        // 几个帧算出的百分比没有参考意义，不再展示。
        assertTextAbsent("卡顿率")
        compose.onNodeWithText("有效采样时段平均帧率").assertDoesNotExist()
        scrollToContent("画面静止时帧率不代表流畅度")
        assertTextAppears("样本过少：画面静止时帧率不代表流畅度，请在滚动或操作页面时观察。")
        assertTextAbsent("卡顿率")
    }

    @Test fun legendAverageFallsBackToLatestBucketWithFrames() {
        installDebug()
        val loader = loader(performance = {
            healthySample().copy(
                buckets = listOf(
                    PerformanceBucketSnapshot(0L, 500L, 30L, 0L, 16.7, 20.0, 60.0),
                    PerformanceBucketSnapshot(500L, 500L, 29L, 1L, 17.3, 45.0, 58.0),
                    // 最新桶刚起步还没有帧。
                    PerformanceBucketSnapshot(1000L, 500L, 0L, 0L, null, null, 0.0),
                ),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }

        scrollToContent("帧耗时趋势")
        compose.onNodeWithText("当前平均 17.3 ms").assertExists()
        compose.onNodeWithText("窗口峰值 45 ms").assertExists()
        assertTextAbsent("当前平均 —")
        assertTextAppears("无帧的桶留空")
    }

    @Test fun pauseFreezesPerformanceAndRefreshNeverResamplesUntilResumed() {
        installDebug()
        var samples = 0
        val loader = loader(performance = { samples++; healthySample() })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithText("实时采集中").assertExists()
        assertTrue("进入面板后应读取性能窗口", samples >= 1)

        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitForIdle()
        val frozen = samples

        // 头部胶囊与分区徽标都显示已暂停，不再出现「实时采集中」。
        compose.onAllNodesWithText("已暂停").assertCountEquals(2)
        compose.onNodeWithText("实时采集中").assertDoesNotExist()
        compose.onNodeWithText("以下为暂停时刻的数据快照，不再更新；暂停期间刷新不可用，继续采样后开启新窗口。").assertExists()
        // 数值保留为暂停时刻的快照。
        scrollToContent("58.5")
        assertTextAppears("58.5")
        compose.onNodeWithTag("runtime-refresh").assertIsNotEnabled()
        val _ = runCatching { compose.onNodeWithTag("runtime-refresh").performClick() }
        compose.waitForIdle()
        assertEquals("暂停态点刷新不得重读性能窗口", frozen, samples)

        // 切到别的分区再切回来同样不会重开性能采样窗口。
        compose.onNodeWithTag("runtime-tab-CACHE").performClick()
        compose.onNodeWithTag("runtime-tab-PERFORMANCE").performClick()
        compose.waitForIdle()
        assertEquals("暂停态切换分区不得重读性能窗口", frozen, samples)
        scrollToContent("运行观测")
        compose.onAllNodesWithText("已暂停").assertCountEquals(2)
        scrollToContent("58.5")
        assertTextAppears("58.5")

        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitUntil(5_000) { samples > frozen }
        compose.onNodeWithText("实时采集中").assertExists()
        compose.onNodeWithText("已暂停").assertDoesNotExist()
        compose.onNodeWithTag("runtime-refresh").assertIsEnabled()
    }

    @Test fun pausingOnBackgroundShowsPausedBadgeAndResumeRestartsRefresh() {
        installDebug()
        var loads = 0
        val loader = loader(background = { loads++; emptyBackground() })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()
        compose.waitForIdle()
        assertTrue(loads >= 1)

        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitForIdle()
        val frozen = loads

        compose.onAllNodesWithText("已暂停").assertCountEquals(2)
        compose.onNodeWithText("进程数值不再定时刷新，以下为暂停时的数据；暂停期间刷新不可用。").assertExists()
        compose.onNodeWithText("定时刷新").assertDoesNotExist()
        compose.onNodeWithTag("runtime-refresh").assertIsNotEnabled()
        compose.waitForIdle()
        assertEquals(frozen, loads)

        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitUntil(5_000) { loads > frozen }
        compose.onNodeWithText("定时刷新").assertExists()
    }

    @Test fun revokingConsentWhilePausedDropsFrozenPerformance() {
        installDebug()
        var consent by mutableStateOf<Boolean?>(null)
        val loader = loader()
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader, consentGranted = consent) } }
        assertTextAppears("58.5")
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.runOnIdle { consent = false }

        compose.onNodeWithText("58.5").assertDoesNotExist()
        compose.onAllNodesWithText("已暂停").assertCountEquals(2)
        assertTextAppears("暂停期间不采集性能数据，刷新不可用；点击「继续采样」恢复。")

        compose.runOnIdle { consent = null }
        compose.onNodeWithTag("runtime-pause").performClick()
        assertTextAppears("58.5")
    }

    @Test fun alertRowsStayCompactWithClockTimeAndOneSharedExplanation() {
        installDebug()
        val wallNow = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nowElapsed = 100_000L
        fun clockAt(elapsed: Long) =
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(wallNow - (nowElapsed - elapsed)))
        val loader = loader(performance = {
            PerformanceWindowSnapshot(
                available = true, consented = true, active = true,
                alerts = listOf(
                    PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 12_000L, 1200L, 32L),
                    PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 13_500L, 610L, 32L),
                    PerformanceAlertSnapshot(PerformanceAlertKind.MAIN_STALL, 15_000L, 250L, 200L),
                ),
                frames = 100L, jank = 0L, fps = 60.0, slowFrameCount = 2L, mainStallCount = 1L,
                lastSlowFrameElapsedMillis = 13_500L, lastMainStallElapsedMillis = 15_000L,
            )
        })
        compose.setContent {
            MaterialTheme {
                RuntimePanelContent(suppliedLoader = loader, elapsedRealtime = { nowElapsed }, wallClockMillis = { wallNow })
            }
        }

        scrollToContent("慢帧告警 2")
        compose.onNodeWithText("最近慢帧 ${clockAt(13_500L)}（1 分钟前） · 最近阻塞 ${clockAt(15_000L)}（1 分钟前）").assertExists()
        assertTextAbsent("单调")
        assertEquals(1, count("记一条慢帧告警"))
        assertEquals(1, count("记一条阻塞告警"))

        scrollToContent("持续 610 ms · 阈值 32 ms")
        assertTextAppears("持续 610 ms · 阈值 32 ms · 1 分钟前")
        compose.onNodeWithText(clockAt(13_500L)).assertExists()
        scrollToContent("持续 1.2 s · 阈值 32 ms")
        assertTextAppears("持续 1.2 s · 阈值 32 ms · 1 分钟前")
        compose.onNodeWithText(clockAt(12_000L)).assertExists()
        // 单条告警不再逐条重复通用解释。
        assertTrue(count("记一条慢帧告警") <= 1)
        assertTextAbsent("单调")
    }

    @Test fun builtInPluginsShowChineseNamesWithIdKeptForReference() {
        installDebug()
        val loader = loader(background = {
            emptyBackground().copy(
                plugins = listOf(
                    RuntimePluginSnapshot("core", "INSTALLED", "STARTUP", 12L),
                    RuntimePluginSnapshot("network", "INSTALLED", "STARTUP", 210L),
                    RuntimePluginSnapshot("storage", "INSTALLED", "STARTUP", 35L),
                    RuntimePluginSnapshot("dusk.telemetry", "INSTALLED", "DEFERRED", 18L),
                    RuntimePluginSnapshot("dusk.debug", "INSTALLED", "DEFERRED", 6L),
                    RuntimePluginSnapshot("com.lzq.pay", "INSTALLED", "STARTUP", 320L),
                ),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-BACKGROUND").performClick()

        scrollToContent("core · 启动阶段 · 耗时 12 ms")
        compose.onNode(hasText("核心") and hasAnySibling(hasText("core · 启动阶段 · 耗时 12 ms"))).assertExists()
        compose.onNode(hasText("网络") and hasAnySibling(hasText("network · 启动阶段 · 耗时 210 ms"))).assertExists()
        compose.onNode(hasText("存储") and hasAnySibling(hasText("storage · 启动阶段 · 耗时 35 ms"))).assertExists()
        scrollToContent("dusk.telemetry · 延迟阶段 · 耗时 18 ms")
        compose.onNode(hasText("遥测") and hasAnySibling(hasText("dusk.telemetry · 延迟阶段 · 耗时 18 ms"))).assertExists()
        scrollToContent("dusk.debug · 延迟阶段 · 耗时 6 ms")
        compose.onNode(hasText("调试") and hasAnySibling(hasText("dusk.debug · 延迟阶段 · 耗时 6 ms"))).assertExists()
        // 未知标识保留原值，且不重复一行。
        scrollToContent("启动阶段 · 耗时 320 ms")
        compose.onNodeWithText("com.lzq.pay").assertExists()
        compose.onAllNodesWithText("com.lzq.pay", substring = true).assertCountEquals(1)
    }

    @Test fun cacheStateMeaningsAppearOnceWhileCardsKeepNameBadgeAndValues() {
        installDebug()
        val loader = loader(cache = {
            listOf(
                RuntimeCacheStat("图片缓存（宿主未提供统计）", LoadState.NOT_PROVIDED),
                RuntimeCacheStat("网络磁盘缓存", LoadState.NOT_INITIALIZED),
                RuntimeCacheStat("图片处理临时文件", LoadState.NOT_INITIALIZED),
                RuntimeCacheStat("受控诊断包", LoadState.NOT_INITIALIZED),
                RuntimeCacheStat("其它分享临时文件", LoadState.NOT_INITIALIZED),
            )
        })
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-tab-CACHE").performClick()

        assertTextAppears("未初始化表示对应缓存尚未创建，不代表空缓存")
        assertTextAppears("未提供表示宿主未提供该项统计，不代表空缓存")
        assertEquals("未初始化的含义只说明一次", 1, count("对应缓存尚未创建"))
        assertEquals("未提供的含义只说明一次", 1, count("宿主未提供该项统计"))
        // 分类名整串保留，卡片只剩名称、徽标与数值。
        scrollToContent("图片缓存（宿主未提供统计）")
        compose.onNodeWithText("图片缓存（宿主未提供统计）", substring = true).assertExists()
        // 徽标是整段文本，不会与引导处的说明「未提供表示……」混在一起。
        assertTrue(compose.onAllNodesWithText("未提供").fetchSemanticsNodes().isNotEmpty())
        scrollToContent("网络磁盘缓存")
        compose.onNodeWithText("网络磁盘缓存").assertExists()
        assertTrue(compose.onAllNodesWithText("未初始化").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("—").fetchSemanticsNodes().isNotEmpty())

        // 多张未初始化卡同屏时也不再逐卡重复说明。
        scrollToContent("其它分享临时文件")
        compose.onNodeWithText("其它分享临时文件").assertExists()
        assertTrue("未初始化的含义被逐卡重复：" + count("对应缓存尚未创建"), count("对应缓存尚未创建") <= 1)
        assertTrue(count("宿主未提供该项统计") <= 1)
    }

    @Test fun pausingBeforeReadingOnDemandSectionsExplainsResumeInsteadOfRefresh() {
        installDebug()
        var cacheLoads = 0
        var localLoads = 0
        var backgroundLoads = 0
        val loader = loader(
            cache = { cacheLoads++; emptyList() },
            localData = {
                localLoads++
                RuntimeLocalDataSnapshot(LocalDataLoadState.AVAILABLE, emptyList(), emptyList())
            },
            background = { backgroundLoads++; emptyBackground() },
        )
        compose.setContent { MaterialTheme { RuntimePanelContent(suppliedLoader = loader) } }
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitForIdle()

        // 暂停后切到尚未读取过的按需分区：不读取，也不引导用户点击已禁用的刷新按钮。
        val cases = listOf(
            "CACHE" to "暂停期间不读取缓存统计；继续采样后自动读取。",
            "LOCAL_DATA" to "暂停期间不读取本地数据；继续采样后自动读取。",
            "BACKGROUND" to "暂停期间不读取后台状态；继续采样后自动读取。",
        )
        for ((tab, pausedNote) in cases) {
            compose.onNodeWithTag("runtime-tab-$tab").performClick()
            compose.waitForIdle()
            assertTextAppears(pausedNote)
            compose.onAllNodesWithText("已暂停").assertCountEquals(2)
            compose.onNodeWithTag("runtime-refresh").assertIsNotEnabled()
            val leaked = composedTexts().filter { it.contains("点击刷新") }
            assertEquals("暂停期间不应出现点击刷新的引导：$leaked", emptyList<String>(), leaked)
        }
        assertEquals("暂停期间不得读取按需分区", 0, cacheLoads + localLoads + backgroundLoads)

        // 继续采样后读取当前分区（后台状态），刷新按钮与正常说明恢复。
        compose.onNodeWithTag("runtime-pause").performClick()
        compose.waitUntil(5_000) { backgroundLoads > 0 && count("进程数值每 5 秒更新") > 0 }
        assertTextAppears("暂停采样")
        compose.onNodeWithTag("runtime-refresh").assertIsEnabled()
    }
}
