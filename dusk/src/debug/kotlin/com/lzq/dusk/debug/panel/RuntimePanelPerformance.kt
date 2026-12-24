/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:40
 * @version 2.11.0
 * @description 性能与告警分区：指标卡、帧耗时趋势与告警列表
 *
 * 只展示快照内已有数值与告警，不新增采集源、轮询或独立帧驱动；
 * 画面静止、帧样本过少时改用中性色与提示，避免把「没有帧」读成「很卡」。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.PerformanceAlertKind
import com.lzq.dusk.debug.observe.PerformanceAlertSnapshot
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.label

internal fun LazyListScope.performanceItems(
    partition: RuntimePartition<PerformanceWindowSnapshot>,
    paused: Boolean,
    clock: State<RuntimeClock>,
) {
    val sample = partition.data
    item { PerformanceHeading(partition, paused) }
    if (sample == null) {
        item {
            RuntimeEmptyState(
                title = "尚无性能快照",
                hint = when {
                    partition.state == LoadState.ERROR ->
                        "读取性能快照${runtimeFailureLabel(partition.failure?.classification)}，可点击刷新重试。"
                    paused -> "已暂停，尚未读取性能数据；点击「继续采样」后开始采集。"
                    else -> "点击刷新读取当前性能窗口；只读展示，不会额外开启采集。"
                },
            )
        }
        return
    }
    if (!sample.available || !sample.consented || (!sample.active && !paused)) {
        val hint = when {
            !sample.available -> "遥测插件未安装或未启用，无法采集帧率、告警与启动耗时。"
            !sample.consented -> "用户未同意遥测；同意后才会展示性能与告警。"
            else -> "当前未持有帧窗口，可能尚未开启性能监控；点击刷新重试。"
        }
        item { RuntimeEmptyState(title = "暂无采样数据", hint = hint) }
        return
    }
    val quality = frameSampleQuality(sample)
    item { RuntimeMetricGrid(performanceMetrics(sample)) }
    frameSampleHint(quality)?.let { hint -> item { RuntimeInlineNote(hint) } }
    item { PerformanceTrendCard(sample) }
    item { AlertSummaryCard(sample, clock) }
    val alerts = sample.alerts.takeLast(100).asReversed()
    items(alerts) { alert -> AlertCard(alert, clock) }
}

@Composable
private fun PerformanceHeading(partition: RuntimePartition<PerformanceWindowSnapshot>, paused: Boolean) {
    val sample = partition.data
    val failure = partition.failure
    val title = "性能与告警"
    when {
        partition.state == LoadState.ERROR -> RuntimeSectionHeading(
            title = title,
            stateLabel = "读取失败",
            stateTone = RuntimeTone.DANGER,
            description = if (sample != null) {
                "本次${runtimeFailureLabel(failure?.classification)}，以下为上次成功快照。"
            } else {
                "刷新${runtimeFailureLabel(failure?.classification)}，可点击刷新重试。"
            },
        )
        paused -> RuntimeSectionHeading(
            title = title,
            stateLabel = "已暂停",
            stateTone = RuntimeTone.WARN,
            description = if (sample != null) {
                "以下为暂停时刻的数据快照，不再更新；暂停期间刷新不可用，继续采样后开启新窗口。"
            } else {
                "暂停期间不采集性能数据，刷新不可用；点击「继续采样」恢复。"
            },
        )
        sample == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = partition.state.label(),
            stateTone = loadStateTone(partition.state),
            description = "点击刷新读取当前性能窗口。",
        )
        !sample.available -> RuntimeSectionHeading(title, "遥测不可用", RuntimeTone.NEUTRAL)
        !sample.consented -> RuntimeSectionHeading(title, "未同意遥测", RuntimeTone.WARN)
        !sample.active -> RuntimeSectionHeading(
            title = title,
            stateLabel = "未在采集",
            stateTone = RuntimeTone.NEUTRAL,
            description = "当前未持有帧窗口；点击刷新重试。",
        )
        else -> RuntimeSectionHeading(title, "实时采集中", RuntimeTone.GOOD)
    }
}

/** 指标卡文案：帧率、卡顿帧与慢帧随样本充足程度切换说明与配色，主线程阻塞按真实事件计数配色。 */
internal fun performanceMetrics(sample: PerformanceWindowSnapshot): List<MetricSpec> {
    val quality = frameSampleQuality(sample)
    val sparse = quality != FrameSampleQuality.NORMAL
    val fps = sample.fps
    val frames = sample.frames
    val jankRate = if (frames > 0L) sample.jank.toDouble() / frames else null
    val fpsTone = when {
        sparse || fps == null -> RuntimeTone.NEUTRAL
        fps < 30.0 -> RuntimeTone.DANGER
        fps < 50.0 -> RuntimeTone.WARN
        else -> RuntimeTone.GOOD
    }
    val jankTone = when {
        sparse -> RuntimeTone.NEUTRAL
        sample.jank == 0L -> RuntimeTone.GOOD
        (jankRate ?: 0.0) > 0.05 -> RuntimeTone.DANGER
        else -> RuntimeTone.WARN
    }
    val jankNote = when {
        quality == FrameSampleQuality.NONE -> "窗口内暂无帧样本"
        else -> buildString {
            append("共 ${formatCount(frames)} 帧")
            // 帧数不足时不展示卡顿率，几个帧算出的百分比没有参考意义。
            if (jankRate != null && frames >= LOW_SAMPLE_MIN_FRAMES) append(" · 卡顿率 ${formatPercent(jankRate)}")
            if (quality == FrameSampleQuality.LOW) append(" · 样本过少")
        }
    }
    val fullyDrawn = sample.fullyDrawnMillis?.let(::formatDuration) ?: "未报告"
    return listOf(
        MetricSpec(
            label = "帧率",
            value = if (quality == FrameSampleQuality.NONE) "—" else formatFps(fps),
            unit = "FPS",
            note = when (quality) {
                FrameSampleQuality.NONE -> "窗口内暂无帧样本"
                FrameSampleQuality.LOW -> "样本过少"
                FrameSampleQuality.NORMAL -> "有效采样时段平均帧率"
            },
            tone = fpsTone,
        ),
        MetricSpec(label = "卡顿帧", value = formatCount(sample.jank), unit = "帧", note = jankNote, tone = jankTone),
        MetricSpec(
            label = "慢帧",
            value = formatCount(sample.slowFrameCount),
            unit = "次",
            note = when (quality) {
                FrameSampleQuality.NONE -> "本次采样累计"
                FrameSampleQuality.LOW -> "本次采样累计 · 样本过少"
                FrameSampleQuality.NORMAL -> "本次采样累计，超过慢帧阈值计数"
            },
            tone = when {
                sparse -> RuntimeTone.NEUTRAL
                sample.slowFrameCount == 0L -> RuntimeTone.GOOD
                else -> RuntimeTone.WARN
            },
        ),
        MetricSpec(
            label = "主线程阻塞",
            value = formatCount(sample.mainStallCount),
            unit = "次",
            note = "本次采样累计，超过阻塞阈值计数",
            tone = if (sample.mainStallCount == 0L) RuntimeTone.GOOD else RuntimeTone.DANGER,
        ),
        MetricSpec(
            label = "启动耗时",
            value = formatDuration(sample.startupMillis),
            note = "启动阶段插件累计安装耗时，非完整冷启动",
        ),
        MetricSpec(
            label = "至首次完整绘制",
            value = fullyDrawn,
            note = "进程起点至宿主首次报告完整绘制（TTFD）",
        ),
        MetricSpec(
            label = "观测窗时长",
            value = formatDuration(sample.windowMillis),
            note = "帧率统计覆盖的最近时长，最长 60 秒",
        ),
    )
}

/** 样本不足时统一说明口径；样本充足时返回空，不占用列表空间。 */
internal fun frameSampleHint(quality: FrameSampleQuality): String? = when (quality) {
    FrameSampleQuality.NONE -> "窗口内暂无帧样本：画面静止时不产生帧，帧率不代表流畅度；请在滚动或操作页面时观察。"
    FrameSampleQuality.LOW -> "样本过少：画面静止时帧率不代表流畅度，请在滚动或操作页面时观察。"
    FrameSampleQuality.NORMAL -> null
}

@Composable
private fun PerformanceTrendCard(sample: PerformanceWindowSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val buckets = sample.buckets.takeLast(120)
    val segments = remember(buckets) { trendSegments(buckets) }
    val hasData = segments.isNotEmpty()
    val currentAverage = remember(segments) { latestFrameAverage(segments) }
    val peakFrame = remember(buckets) { buckets.mapNotNull { it.maxFrameMillis ?: it.averageFrameMillis }.maxOrNull() }
    val axisMax = remember(peakFrame) {
        niceAxisMax(maxOf(peakFrame ?: 0.0, FRAME_BUDGET_MILLIS) * 1.15)
    }
    val sparse = remember(buckets, segments) {
        val frameBuckets = segments.sumOf { it.size }
        frameBuckets > 0 && buckets.sumOf { it.frames }.toDouble() / frameBuckets < SPARSE_BUCKET_FRAMES
    }
    RuntimeCard {
        Text(
            "帧耗时趋势",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.onSurface,
        )
        Text(
            "${buckets.size} 个 500 ms 采样桶 · 纵轴单位 ms · 无帧的桶留空",
            style = MaterialTheme.typography.bodySmall.valueDirection(),
            color = scheme.onSurfaceVariant,
        )
        if (!hasData) {
            Text(
                "暂无采样数据",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = scheme.onSurface,
            )
            Text(
                "当前窗口尚未产生有帧的采样桶；有帧后绘制每 500 ms 平均帧耗时。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        } else {
            TrendLegend(currentAverage = currentAverage, peakFrame = peakFrame)
            TrendChart(segments = segments, bucketCount = buckets.size, axisMax = axisMax, sparse = sparse)
            if (sparse) {
                Text(
                    "多数采样桶只有零散几帧，圆点是单个采样桶的平均帧耗时，不代表整体流畅度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                "FPS 与帧耗时按墙钟桶统计，不含渲染管线内部细分耗时。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrendLegend(currentAverage: Double?, peakFrame: Double?) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendItem(palette.accent.content, "当前平均 ${formatFrameMillis(currentAverage)}")
        LegendItem(scheme.tertiary, "窗口峰值 ${formatFrameMillis(peakFrame)}")
        LegendItem(palette.warn.content, "60 Hz 参考 ${formatFrameMillis(FRAME_BUDGET_MILLIS)}")
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(width = 14.dp, height = 3.dp).clip(RoundedCornerShape(50)).background(color))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.valueDirection(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 每个连续折线段单独成路径，段与段之间留空；零散样本以圆点呈现，孤立的单帧桶也可见。 */
@Composable
private fun TrendChart(
    segments: List<List<TrendPoint>>,
    bucketCount: Int,
    axisMax: Double,
    sparse: Boolean,
) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    val description = "帧耗时趋势图，共 $bucketCount 个采样桶，纵轴上限 ${formatFrameMillis(axisMax)}"
    val linePath = remember { Path() }
    val areaPath = remember { Path() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.height(132.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatAxisTick(axisMax), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Text(formatAxisTick(axisMax / 2.0), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Text("0", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .semantics { contentDescription = description },
                ) {
                    val gridColor = scheme.outlineVariant.copy(alpha = 0.55f)
                    val gridStroke = 1.dp.toPx()
                    listOf(0f, 0.5f, 1f).forEach { fraction ->
                        val y = size.height * fraction
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = gridStroke)
                    }
                    val budgetY = size.height * (1f - (FRAME_BUDGET_MILLIS / axisMax).toFloat()).coerceIn(0f, 1f)
                    drawLine(
                        color = palette.warn.content.copy(alpha = 0.75f),
                        start = Offset(0f, budgetY),
                        end = Offset(size.width, budgetY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    )
                    if (bucketCount <= 0 || segments.isEmpty()) return@Canvas
                    val step = if (bucketCount <= 1) size.width * 0.5f else size.width / (bucketCount - 1)
                    val dotRadius = 2.5.dp.toPx()
                    val lastSegment = segments.last()
                    val lastPoint = lastSegment.last()
                    segments.forEach { segment ->
                        if (segment.isEmpty()) return@forEach
                        linePath.rewind()
                        areaPath.rewind()
                        segment.forEachIndexed { position, point ->
                            val x = step * point.index
                            val y = size.height * (1f - (point.averageFrameMillis / axisMax).toFloat()).coerceIn(0f, 1f)
                            if (position == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, size.height)
                                areaPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                areaPath.lineTo(x, y)
                            }
                        }
                        val endX = step * segment.last().index
                        areaPath.lineTo(endX, size.height)
                        areaPath.close()
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(palette.accent.content.copy(alpha = 0.22f), Color.Transparent),
                                startY = 0f,
                                endY = size.height,
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = palette.accent.content,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        if (sparse || segment.size == 1) {
                            segment.forEach { point ->
                                val y = size.height * (1f - (point.averageFrameMillis / axisMax).toFloat()).coerceIn(0f, 1f)
                                drawCircle(palette.accent.content, radius = dotRadius, center = Offset(step * point.index, y))
                            }
                        }
                    }
                    val lastY = size.height * (1f - (lastPoint.averageFrameMillis / axisMax).toFloat()).coerceIn(0f, 1f)
                    drawCircle(palette.accent.content, radius = 3.5.dp.toPx(), center = Offset(step * lastPoint.index, lastY))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("开始", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text("现在", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertSummaryCard(sample: PerformanceWindowSnapshot, clock: State<RuntimeClock>) {
    val scheme = MaterialTheme.colorScheme
    val alerts = sample.alerts.takeLast(100)
    val slowCount = alerts.count { it.kind == PerformanceAlertKind.SLOW_FRAME }
    val stallCount = alerts.count { it.kind == PerformanceAlertKind.MAIN_STALL }
    val badgeTone = when {
        alerts.isEmpty() -> RuntimeTone.GOOD
        stallCount > 0 -> RuntimeTone.DANGER
        else -> RuntimeTone.WARN
    }
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "告警",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(if (alerts.isEmpty()) "无告警" else "${alerts.size} 条", badgeTone)
        }
        Text(
            "慢帧阈值：单帧耗时超过阈值记一条慢帧告警；主线程阻塞阈值：主线程连续阻塞超过阈值记一条阻塞告警。最多保留最近 100 条。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        if (alerts.isEmpty()) {
            Text("当前窗口没有告警。", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (slowCount > 0) StatusBadge("慢帧告警 $slowCount", RuntimeTone.WARN)
                if (stallCount > 0) StatusBadge("主线程阻塞 $stallCount", RuntimeTone.DANGER)
            }
            val now = clock.value
            val parts = buildList {
                sample.lastSlowFrameElapsedMillis?.let { add("最近慢帧 ${formatAlertMoment(it, now)}") }
                sample.lastMainStallElapsedMillis?.let { add("最近阻塞 ${formatAlertMoment(it, now)}") }
            }
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.valueDirection(),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 单条告警压缩为两行：类型与当天时刻、时长与阈值；通用解释只保留在汇总卡。 */
@Composable
private fun AlertCard(alert: PerformanceAlertSnapshot, clock: State<RuntimeClock>) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    val tone = if (alert.kind == PerformanceAlertKind.MAIN_STALL) RuntimeTone.DANGER else RuntimeTone.WARN
    val colors = palette.tone(tone)
    val now = clock.value
    val relative = formatAlertRelative(alert.atElapsedMillis, now)?.let { " · $it" }.orEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(colors.content))
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(alertSeverityLabel(alert.kind), tone)
                    Text(
                        alertTitle(alert.kind),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatAlertClock(alert.atElapsedMillis, now),
                        style = MaterialTheme.typography.labelMedium.valueDirection(),
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    formatAlertDuration(alert) + relative,
                    style = MaterialTheme.typography.bodySmall.valueDirection(),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
