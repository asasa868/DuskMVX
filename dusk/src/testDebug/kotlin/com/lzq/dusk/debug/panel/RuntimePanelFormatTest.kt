/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 11:05
 * @version 2.11.0
 * @description 运行观测面板格式化、单位换算与本地化标签边界测试
 *
 * 全部输入为合成数值，覆盖未知、零值、越界与常见量级，
 * 以及相对时间、墙钟换算、稀疏帧样本与趋势断线等展示口径。
 */
package com.lzq.dusk.debug.panel

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.PerformanceAlertKind
import com.lzq.dusk.debug.observe.PerformanceAlertSnapshot
import com.lzq.dusk.debug.observe.PerformanceBucketSnapshot
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimeSection
import com.lzq.dusk.debug.observe.label
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class RuntimePanelFormatTest {
    private val wallNow = 1_700_000_000_000L
    private val clock = RuntimeClock(nowElapsedMillis = 100_000L, nowWallClockMillis = wallNow)
    private lateinit var resources: Resources
    private lateinit var englishResources: Resources

    @Before
    fun setUp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        resources = application.resources
        val configuration = Configuration(application.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags("en-US"))
        }
        englishResources = application.createConfigurationContext(configuration).resources
    }

    private fun localTime(epochMillis: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))

    private fun bucket(average: Double?): PerformanceBucketSnapshot =
        PerformanceBucketSnapshot(0L, 500L, if (average == null) 0L else 1L, 0L, average, average, null)

    @Test fun bytesUseBinaryUnitsAndKeepUnknown() {
        assertEquals("—", formatBytes(null))
        assertEquals("—", formatBytes(-1L))
        assertEquals("0 B", formatBytes(0L))
        assertEquals("1023 B", formatBytes(1023L))
        assertEquals("1 KB", formatBytes(1024L))
        assertEquals("1.5 KB", formatBytes(1536L))
        assertEquals("1 MB", formatBytes(1024L * 1024L))
        assertEquals("100 MB", formatBytes(100L * 1024L * 1024L))
        assertEquals("1.5 GB", formatBytes(1536L * 1024L * 1024L))
        assertEquals("8 GB", formatBytes(8L * 1024L * 1024L * 1024L))
    }

    @Test fun durationsConvertMillisecondsSecondsMinutesAndHours() {
        assertEquals("—", formatDuration(null, resources))
        assertEquals("—", formatDuration(-5L, resources))
        assertEquals("0 ms", formatDuration(0L, resources))
        assertEquals("999 ms", formatDuration(999L, resources))
        assertEquals("1 s", formatDuration(1000L, resources))
        assertEquals("1.2 s", formatDuration(1200L, resources))
        assertEquals("59 s", formatDuration(59_000L, resources))
        assertEquals("1 分 00 秒", formatDuration(60_000L, resources))
        assertEquals("1 分 05 秒", formatDuration(65_000L, resources))
        assertEquals("1 小时 00 分", formatDuration(3_600_000L, resources))
        assertEquals("1 小时 01 分", formatDuration(3_660_000L, resources))
    }

    @Test fun frameRateAndFrameDurationRejectInvalidNumbers() {
        assertEquals("60.0", formatFps(60.0))
        assertEquals("59.9", formatFps(59.94))
        assertEquals("—", formatFps(null))
        assertEquals("—", formatFps(Double.NaN))
        assertEquals("—", formatFps(Double.POSITIVE_INFINITY))
        assertEquals("—", formatFps(-1.0))
        assertEquals("16.7 ms", formatFrameMillis(16.666))
        assertEquals("20 ms", formatFrameMillis(20.0))
        assertEquals("—", formatFrameMillis(null))
        assertEquals("—", formatFrameMillis(Double.NaN))
        assertEquals("—", formatFrameMillis(-0.1))
    }

    @Test fun countsPercentagesAndRatiosHandleBounds() {
        assertEquals("—", formatCount(null as Long?))
        assertEquals("0", formatCount(0L))
        assertEquals("1,234", formatCount(1234L))
        assertEquals("12", formatCount(12))
        assertEquals("50%", formatPercent(0.5))
        assertEquals("33.3%", formatPercent(0.333))
        assertEquals("0%", formatPercent(0.0))
        assertEquals("—", formatPercent(null))
        assertEquals("—", formatPercent(Double.NaN))
        assertEquals("—", formatPercent(-0.1))
        assertEquals(0.5, ratio(1L, 2L)!!, 0.0001)
        assertEquals(1.5, ratio(3L, 2L)!!, 0.0001)
        assertEquals(null, ratio(1L, 0L))
        assertEquals(null, ratio(-1L, 2L))
        assertEquals(null, ratio(1L, null))
    }

    @Test fun relativeAgeUsesLargestFittingUnit() {
        assertEquals("刚刚", formatRelativeAge(0L, resources))
        assertEquals("刚刚", formatRelativeAge(JUST_NOW_MILLIS - 1L, resources))
        assertEquals("刚刚", formatRelativeAge(-5_000L, resources))
        assertEquals("2 秒前", formatRelativeAge(2_000L, resources))
        assertEquals("59 秒前", formatRelativeAge(59_999L, resources))
        assertEquals("1 分钟前", formatRelativeAge(60_000L, resources))
        assertEquals("59 分钟前", formatRelativeAge(3_599_999L, resources))
        assertEquals("1 小时前", formatRelativeAge(3_600_000L, resources))
        assertEquals("193 小时前", formatRelativeAge(193L * 3_600_000L, resources))
    }

    @Test fun updateMetaDescribesAgeInsteadOfRawMonotonicDuration() {
        assertEquals("尚未更新", formatUpdateMeta(0L, clock, paused = false, resources))
        assertEquals("已暂停 · 尚未更新", formatUpdateMeta(0L, clock, paused = true, resources))

        // 实拍问题：单调时刻 193 小时被直接当成「上次更新 193 小时」，实际 3 秒前才更新。
        val monotonic = 193L * 3_600_000L + 45L * 60_000L
        val now = RuntimeClock(monotonic + 3_000L, wallNow)
        assertEquals("3 秒前更新", formatUpdateMeta(monotonic, now, paused = false, resources))
        assertEquals("刚刚更新", formatUpdateMeta(now.nowElapsedMillis - 500L, now, paused = false, resources))
        assertEquals("12 秒前更新", formatUpdateMeta(now.nowElapsedMillis - 12_300L, now, paused = false, resources))
        assertEquals("2 分钟前更新", formatUpdateMeta(now.nowElapsedMillis - 125_000L, now, paused = false, resources))
        // 时钟回拨或快照晚于当前时刻时不显示负时长。
        assertEquals("刚刚更新", formatUpdateMeta(now.nowElapsedMillis + 5_000L, now, paused = false, resources))
    }

    @Test fun updateMetaMarksPausedSnapshotSeparately() {
        assertEquals(
            "已暂停 · 最后更新 12 秒前",
            formatUpdateMeta(clock.nowElapsedMillis - 12_000L, clock, paused = true, resources),
        )
        assertEquals(
            "已暂停 · 刚刚更新",
            formatUpdateMeta(clock.nowElapsedMillis - 300L, clock, paused = true, resources),
        )
        assertFalse(
            formatUpdateMeta(clock.nowElapsedMillis - 12_000L, clock, paused = false, resources).contains("已暂停"),
        )
    }

    @Test fun monotonicMomentsConvertToLocalClockTimeForLogCorrelation() {
        assertEquals(wallNow - 88_000L, elapsedToWallClock(12_000L, clock) ?: -1L)
        assertEquals(wallNow, elapsedToWallClock(clock.nowElapsedMillis, clock) ?: -1L)
        assertNull(elapsedToWallClock(0L, clock))
        assertNull(elapsedToWallClock(-1L, clock))
        // 换算到纪元之前说明输入不可信，不伪造时间。
        assertNull(elapsedToWallClock(5L, RuntimeClock(10_000_000_000_000L, 1_000L)))
    }

    @Test fun clockTimeUsesDeviceZoneAndKeepsUnknown() {
        assertEquals("—", formatClockTime(null))
        assertEquals("—", formatClockTime(0L))
        assertEquals("—", formatClockTime(-1L))
        val epoch = 1_700_000_012_345L
        assertEquals(localTime(epoch), formatClockTime(epoch))
        assertTrue(formatClockTime(epoch).matches(Regex("\\d{2}:\\d{2}:\\d{2}")))
        // 跨日边界不出现 24:00:00 或负数。
        val midnight = epoch - epoch % 86_400_000L
        assertEquals(localTime(midnight - 1L), formatClockTime(midnight - 1L))
        assertEquals(localTime(midnight), formatClockTime(midnight))
    }

    @Test fun wallClockDistinguishesNeverRefreshed() {
        assertEquals("从未刷新", formatWallClock(null, resources))
        assertEquals("从未刷新", formatWallClock(0L, resources))
        assertNotEquals("从未刷新", formatWallClock(1_700_000_000_000L, resources))
        assertTrue(formatWallClock(1_700_000_000_000L, resources).isNotBlank())
    }

    @Test fun trendAxisUsesReadableUpperBound() {
        assertEquals(20.0, niceAxisMax(19.2), 0.0001)
        assertEquals(20.0, niceAxisMax(0.0), 0.0001)
        assertEquals(20.0, niceAxisMax(Double.NaN), 0.0001)
        assertEquals(60.0, niceAxisMax(51.7), 0.0001)
        assertEquals(100.0, niceAxisMax(90.0), 0.0001)
        assertEquals(200.0, niceAxisMax(120.0), 0.0001)
        assertEquals("0", formatAxisTick(0.0))
        assertEquals("20", formatAxisTick(20.0))
        assertEquals("2.5", formatAxisTick(2.5))
        assertEquals("1.5", formatAxisTick(1.5))
        assertTrue(FRAME_BUDGET_MILLIS > 16.6 && FRAME_BUDGET_MILLIS < 16.7)
    }

    @Test fun trendSegmentsBreakAtEmptyBucketsInsteadOfDroppingToZero() {
        val segments = trendSegments(listOf(bucket(16.7), bucket(null), bucket(17.3)))
        assertEquals(listOf(listOf(TrendPoint(0, 16.7)), listOf(TrendPoint(2, 17.3))), segments)

        val middle = trendSegments(listOf(bucket(16.0), bucket(17.0), bucket(null), bucket(null), bucket(18.0)))
        assertEquals(
            listOf(listOf(TrendPoint(0, 16.0), TrendPoint(1, 17.0)), listOf(TrendPoint(4, 18.0))),
            middle,
        )

        // 首尾的空桶同样留空，不产生贴着零线的假线段。
        assertEquals(
            listOf(listOf(TrendPoint(1, 9.0))),
            trendSegments(listOf(bucket(null), bucket(9.0), bucket(null))),
        )
        assertTrue(trendSegments(listOf(bucket(null), bucket(null))).isEmpty())
        assertTrue(trendSegments(emptyList()).isEmpty())
        assertTrue(trendSegments(listOf(bucket(Double.NaN), bucket(-1.0))).isEmpty())
    }

    @Test fun legendAverageFallsBackToLatestBucketWithFrames() {
        // 实拍问题：最新桶还没出帧时图例显示「当前平均 —」。
        assertEquals(17.3, latestFrameAverage(trendSegments(listOf(bucket(16.7), bucket(17.3), bucket(null))))!!, 0.0001)
        assertEquals(18.0, latestFrameAverage(trendSegments(listOf(bucket(16.0), bucket(null), bucket(18.0))))!!, 0.0001)
        assertEquals(17.3, latestFrameAverage(trendSegments(listOf(bucket(16.7), bucket(17.3))))!!, 0.0001)
        assertNull(latestFrameAverage(trendSegments(listOf(bucket(null)))))
        assertNull(latestFrameAverage(emptyList()))
    }

    @Test fun sparseFrameSamplesAreClassifiedSeparatelyFromRealFrameRate() {
        assertEquals(FrameSampleQuality.NONE, frameSampleQuality(window(frames = 0L, fps = 0.0)))
        assertEquals(FrameSampleQuality.NONE, frameSampleQuality(window(frames = 0L, fps = null)))
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 4L, fps = 2.0)))
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 9L, fps = 120.0)))
        assertEquals(FrameSampleQuality.NORMAL, frameSampleQuality(window(frames = 10L, fps = 30.0)))
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 10L, fps = 29.9)))
        // 帧数不少但窗口大部分时间画面静止，平均帧率同样不代表流畅度。
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 650L, fps = 10.8)))
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 600L, fps = Double.NaN)))
        assertEquals(FrameSampleQuality.LOW, frameSampleQuality(window(frames = 600L, fps = null)))
        assertEquals(FrameSampleQuality.NORMAL, frameSampleQuality(window(frames = 600L, fps = 58.5)))
    }

    @Test fun zeroFrameWindowShowsUnknownInsteadOfRedZero() {
        val metrics = performanceMetrics(window(frames = 0L, fps = 0.0), resources).associateBy { it.label }

        assertEquals("—", metrics.getValue("帧率").value)
        assertEquals("窗口内暂无帧样本", metrics.getValue("帧率").note)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("帧率").tone)
        assertEquals("0", metrics.getValue("卡顿帧").value)
        assertEquals("窗口内暂无帧样本", metrics.getValue("卡顿帧").note)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("卡顿帧").tone)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("慢帧").tone)
        // 主线程阻塞是真实事件，不随帧样本多少褪色。
        assertEquals(RuntimeTone.GOOD, metrics.getValue("主线程阻塞").tone)
        assertEquals(
            "窗口内暂无帧样本：画面静止时不产生帧，帧率不代表流畅度；请在滚动或操作页面时观察。",
            frameSampleHint(FrameSampleQuality.NONE, resources),
        )
    }

    @Test fun lowFrameWindowUsesNeutralToneAndHidesJankRate() {
        val sample = PerformanceWindowSnapshot(
            available = true, consented = true, active = true, windowMillis = 2_000L,
            frames = 4L, jank = 4L, fps = 2.0, slowFrameCount = 4L, mainStallCount = 1L,
        )
        val metrics = performanceMetrics(sample, resources).associateBy { it.label }

        assertEquals("2.0", metrics.getValue("帧率").value)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("帧率").tone)
        assertEquals("样本过少", metrics.getValue("帧率").note)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("卡顿帧").tone)
        assertEquals("共 4 帧 · 样本过少", metrics.getValue("卡顿帧").note)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("慢帧").tone)
        assertEquals("本次采样累计 · 样本过少", metrics.getValue("慢帧").note)
        assertEquals(RuntimeTone.DANGER, metrics.getValue("主线程阻塞").tone)
        assertEquals(
            "样本过少：画面静止时帧率不代表流畅度，请在滚动或操作页面时观察。",
            frameSampleHint(FrameSampleQuality.LOW, resources),
        )
    }

    @Test fun lowFrameWindowWithEnoughFramesKeepsJankRate() {
        val sample = window(frames = 650L, fps = 10.8).copy(jank = 195L, slowFrameCount = 210L)
        val metrics = performanceMetrics(sample, resources).associateBy { it.label }

        assertEquals("共 650 帧 · 卡顿率 30% · 样本过少", metrics.getValue("卡顿帧").note)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("卡顿帧").tone)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("帧率").tone)
        assertEquals(RuntimeTone.NEUTRAL, metrics.getValue("慢帧").tone)
    }

    @Test fun sufficientFrameWindowKeepsSemanticTonesAndNotes() {
        val sample = PerformanceWindowSnapshot(
            available = true, consented = true, active = true, windowMillis = 10_000L,
            frames = 600L, jank = 3L, fps = 58.5, slowFrameCount = 2L, mainStallCount = 1L,
        )
        val metrics = performanceMetrics(sample, resources).associateBy { it.label }

        assertEquals("58.5", metrics.getValue("帧率").value)
        assertEquals(RuntimeTone.GOOD, metrics.getValue("帧率").tone)
        assertEquals("有效采样时段平均帧率", metrics.getValue("帧率").note)
        assertEquals("共 600 帧 · 卡顿率 0.5%", metrics.getValue("卡顿帧").note)
        assertEquals(RuntimeTone.WARN, metrics.getValue("卡顿帧").tone)
        assertEquals(RuntimeTone.WARN, metrics.getValue("慢帧").tone)
        assertEquals("本次采样累计，超过慢帧阈值计数", metrics.getValue("慢帧").note)
        assertEquals(RuntimeTone.DANGER, metrics.getValue("主线程阻塞").tone)
        assertNull(frameSampleHint(FrameSampleQuality.NORMAL, resources))
    }

    @Test fun denseJankyWindowStillFlagsSlowFrameRate() {
        val sample = window(frames = 600L, fps = 45.0).copy(jank = 60L)
        val metrics = performanceMetrics(sample, resources).associateBy { it.label }

        assertEquals(FrameSampleQuality.NORMAL, frameSampleQuality(sample))
        assertEquals(RuntimeTone.WARN, metrics.getValue("帧率").tone)
        assertEquals(RuntimeTone.DANGER, metrics.getValue("卡顿帧").tone)
    }

    @Test fun alertLabelsExplainSeverityAndThresholds() {
        val slow = PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 12_000L, 1200L, 32L)
        val stall = PerformanceAlertSnapshot(PerformanceAlertKind.MAIN_STALL, 15_000L, 250L, 200L)
        assertEquals("慢帧告警", alertTitle(slow.kind, resources))
        assertEquals("警告", alertSeverityLabel(slow.kind, resources))
        assertEquals("持续 1.2 s · 阈值 32 ms", formatAlertDuration(slow, resources))
        assertEquals("主线程阻塞", alertTitle(stall.kind, resources))
        assertEquals("严重", alertSeverityLabel(stall.kind, resources))
        assertEquals("持续 250 ms · 阈值 200 ms", formatAlertDuration(stall, resources))
    }

    @Test fun alertMomentsShowClockTimeInsteadOfRawMonotonicDuration() {
        // 实拍问题：每条告警都显示「单调 193 小时 44 分」，无法与日志对照。
        assertEquals(localTime(wallNow - 88_000L), formatAlertClock(12_000L, clock, resources))
        assertEquals("1 分钟前", formatAlertRelative(12_000L, clock, resources))
        assertEquals(localTime(wallNow - 88_000L) + "（1 分钟前）", formatAlertMoment(12_000L, clock, resources))
        assertEquals(localTime(wallNow - 85_000L) + "（1 分钟前）", formatAlertMoment(15_000L, clock, resources))

        // 刚发生或距今超过一小时时只留时刻。
        assertNull(formatAlertRelative(clock.nowElapsedMillis - 500L, clock, resources))
        // 开机满四小时的时钟，用来覆盖一小时边界。
        val longRunning = RuntimeClock(
            nowElapsedMillis = RELATIVE_AGE_LIMIT_MILLIS * 4L,
            nowWallClockMillis = wallNow + RELATIVE_AGE_LIMIT_MILLIS * 3L,
        )
        assertNull(formatAlertRelative(longRunning.nowElapsedMillis - RELATIVE_AGE_LIMIT_MILLIS, longRunning, resources))
        assertEquals(
            "59 分钟前",
            formatAlertRelative(longRunning.nowElapsedMillis - RELATIVE_AGE_LIMIT_MILLIS + 1L, longRunning, resources),
        )
        val anHourAgo = longRunning.nowElapsedMillis - RELATIVE_AGE_LIMIT_MILLIS
        assertEquals(
            localTime(wallNow + RELATIVE_AGE_LIMIT_MILLIS * 2L),
            formatAlertMoment(anHourAgo, longRunning, resources),
        )

        assertEquals("时刻未知", formatAlertClock(0L, clock, resources))
        assertNull(formatAlertRelative(0L, clock, resources))
        assertEquals("时刻未知", formatAlertMoment(0L, clock, resources))
    }

    @Test fun loadStatesAndFailureCodesMapToChinese() {
        assertEquals("可用", localDataStateLabel(LocalDataLoadState.AVAILABLE, resources))
        assertEquals("未启用", localDataStateLabel(LocalDataLoadState.DISABLED, resources))
        assertEquals("未安装", localDataStateLabel(LocalDataLoadState.NOT_INSTALLED, resources))
        assertEquals("未初始化", localDataStateLabel(LocalDataLoadState.NOT_INITIALIZED, resources))
        assertEquals("未提供", localDataStateLabel(LocalDataLoadState.NOT_PROVIDED, resources))
        assertEquals("不支持", localDataStateLabel(LocalDataLoadState.UNSUPPORTED, resources))
        assertEquals("加载中", localDataStateLabel(LocalDataLoadState.LOADING, resources))
        assertEquals("读取失败", localDataStateLabel(LocalDataLoadState.ERROR, resources))
        assertEquals("部分可用", localDataStateLabel(LocalDataLoadState.PARTIAL, resources))
        assertEquals("读取超时", runtimeFailureLabel("TIMEOUT", resources))
        assertEquals("读取失败", runtimeFailureLabel("READ_FAILED", resources))
        assertEquals("读取失败", runtimeFailureLabel(null, resources))
        assertEquals("可点击刷新重试", retryAction(paused = false, resources))
        assertEquals("继续采样后自动重试", retryAction(paused = true, resources))
        assertEquals("数据库尚未打开", localDataFailureLabel("NOT_OPEN", resources))
        assertEquals("当前驱动不支持只读预览", localDataFailureLabel("UNSUPPORTED_DRIVER", resources))
        assertEquals("表列数超过预览上限", localDataFailureLabel("COLUMN_LIMIT", resources))
        assertEquals("读取失败", localDataFailureLabel("UNKNOWN", resources))
        assertEquals("已安装", pluginStateLabel("INSTALLED", resources))
        assertEquals("等待延迟激活", pluginStateLabel("PENDING_DEFERRED", resources))
        assertEquals("本进程跳过", pluginStateLabel("SKIPPED_PROCESS", resources))
        assertEquals("已回滚", pluginStateLabel("ROLLED_BACK", resources))
        assertEquals("已禁用", pluginStateLabel("DISABLED", resources))
        assertEquals("启动阶段", pluginStageLabel("STARTUP", resources))
        assertEquals("延迟阶段", pluginStageLabel("DEFERRED", resources))
    }

    @Test fun builtInPluginIdsMapToChineseNamesAndUnknownIdsStayRaw() {
        assertEquals("核心", pluginDisplayName(BuiltInPluginIds.CORE, resources))
        assertEquals("网络", pluginDisplayName(BuiltInPluginIds.NETWORK, resources))
        assertEquals("存储", pluginDisplayName(BuiltInPluginIds.STORAGE, resources))
        assertEquals("遥测", pluginDisplayName(BuiltInPluginIds.TELEMETRY, resources))
        assertEquals("调试", pluginDisplayName(BuiltInPluginIds.DEBUG, resources))
        assertEquals("崩溃监控", pluginDisplayName(BuiltInPluginIds.CRASH, resources))
        assertEquals("网页容器", pluginDisplayName(BuiltInPluginIds.WEBVIEW, resources))

        // 仓库现有内置标识必须全部有中文名；新增内置插件而漏配时这里先失败。
        val declaredIds = BuiltInPluginIds::class.java.fields
            .filter { it.type == String::class.java }
            .map { it.get(null) as String }
        assertTrue(declaredIds.size >= 14)
        declaredIds.forEach { id -> assertNotEquals("内置插件 $id 缺少中文名", id, pluginDisplayName(id, resources)) }

        assertEquals("com.lzq.pay", pluginDisplayName("com.lzq.pay", resources))
        assertEquals("x".repeat(128), pluginDisplayName("x".repeat(200), resources))
    }

    @Test fun sectionsExposeFullTitleAndShortTabLabel() {
        assertEquals("性能与告警", RuntimeSection.PERFORMANCE.title(resources))
        assertEquals("本地缓存", RuntimeSection.CACHE.title(resources))
        assertEquals("本地数据", RuntimeSection.LOCAL_DATA.title(resources))
        assertEquals("后台状态", RuntimeSection.BACKGROUND.title(resources))
        assertEquals(listOf("性能", "缓存", "本地", "后台"), RuntimeSection.entries.map { it.tabLabel(resources) })
    }

    @Test fun englishResourcesFormatDurationRelativeTimeStatusAndLabels() {
        assertEquals("1 min 00 s", formatDuration(60_000L, englishResources))
        assertEquals("1 h 01 min", formatDuration(3_660_000L, englishResources))
        assertEquals("Just now", formatRelativeAge(0L, englishResources))
        assertEquals("Just now", formatRelativeAge(1_999L, englishResources))
        assertEquals("2 s ago", formatRelativeAge(2_000L, englishResources))
        assertEquals("1 min ago", formatRelativeAge(60_000L, englishResources))
        assertEquals(
            "Updated 3 s ago",
            formatUpdateMeta(clock.nowElapsedMillis - 3_000L, clock, paused = false, englishResources),
        )
        assertEquals(
            "Paused · Updated just now",
            formatUpdateMeta(clock.nowElapsedMillis - 300L, clock, paused = true, englishResources),
        )
        assertEquals("Performance & alerts", RuntimeSection.PERFORMANCE.title(englishResources))
        assertEquals(
            listOf("Perf", "Cache", "Local", "Background"),
            RuntimeSection.entries.map { it.tabLabel(englishResources) },
        )
        assertEquals("Available", localDataStateLabel(LocalDataLoadState.AVAILABLE, englishResources))
        assertEquals("Read failed", localDataStateLabel(LocalDataLoadState.ERROR, englishResources))
        assertEquals("Read failed; retry available", LoadState.ERROR.label(englishResources))
        assertEquals("Tap Refresh to retry", retryAction(paused = false, englishResources))
        assertEquals(
            "Retry automatically after resuming sampling",
            retryAction(paused = true, englishResources),
        )
        assertEquals("Core", pluginDisplayName(BuiltInPluginIds.CORE, englishResources))
    }

    @Test fun englishPanelLabelsKeepCountsAndSortDetails() {
        assertEquals("Refreshing…", englishResources.getString(R.string.dusk_debug_text_action_refreshing))
        for (count in listOf(0, 1, 2)) {
            assertEquals(
                "Frame-time trend chart. Buckets: $count. Y-axis maximum: 32 ms",
                englishResources.getString(R.string.dusk_debug_text_trend_chart_description, count, "32 ms"),
            )
            assertEquals(
                "Known total size 4 KB · Estimated items: $count.",
                englishResources.getString(R.string.dusk_debug_text_cache_total_known_with_estimated, "4 KB", count),
            )
            assertEquals(
                "Available · Tables: $count",
                englishResources.getString(R.string.dusk_debug_text_local_data_database_meta, "Available", count),
            )
            assertEquals(
                "Available · Entries: $count",
                englishResources.getString(R.string.dusk_debug_text_local_data_store_meta, "Available", count),
            )
            assertEquals(
                "Latest rows: $count (sorted by created_at descending, then by primary key)",
                englishResources.getString(R.string.dusk_debug_text_local_data_latest_rows_with_order, count, "created_at"),
            )
            assertEquals(
                "Latest rows: $count (registered sort, then by primary key)",
                englishResources.getString(R.string.dusk_debug_text_local_data_latest_rows_registered_order, count),
            )
            assertEquals(
                "Latest rows are unavailable (no registered sort or unsupported sort). " +
                    "Rows shown: $count (may not be the latest)",
                englishResources.getString(R.string.dusk_debug_text_local_data_latest_rows_unavailable_with_rows, count),
            )
        }
    }

    @Test fun englishResourcesLocalizeEmptyStateMetricsAndAlerts() {
        val metrics = performanceMetrics(window(frames = 0L, fps = 0.0), englishResources).associateBy { it.label }
        assertEquals("—", metrics.getValue("Frame rate").value)
        assertEquals("No frame samples in this window", metrics.getValue("Frame rate").note)
        assertEquals(
            "No frame samples in this window: a static screen does not produce frames, so FPS does not reflect " +
                "smoothness. Observe while scrolling or interacting.",
            frameSampleHint(FrameSampleQuality.NONE, englishResources),
        )
        val slow = PerformanceAlertSnapshot(PerformanceAlertKind.SLOW_FRAME, 12_000L, 1200L, 32L)
        assertEquals("Slow-frame alert", alertTitle(slow.kind, englishResources))
        assertEquals("Warning", alertSeverityLabel(slow.kind, englishResources))
        assertEquals("Duration 1.2 s · threshold 32 ms", formatAlertDuration(slow, englishResources))
    }

    private fun window(frames: Long, fps: Double?): PerformanceWindowSnapshot =
        PerformanceWindowSnapshot(available = true, consented = true, active = true, frames = frames, fps = fps)
}
