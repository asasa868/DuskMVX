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

import android.content.res.Resources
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.R
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.PerformanceAlertKind
import com.lzq.dusk.debug.observe.PerformanceAlertSnapshot
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.RuntimeSection
import com.lzq.dusk.debug.observe.labelRes

internal fun LazyListScope.performanceItems(
    partition: RuntimePartition<PerformanceWindowSnapshot>,
    paused: Boolean,
    clock: State<RuntimeClock>,
    resources: Resources,
) {
    val sample = partition.data
    item { PerformanceHeading(partition, paused) }
    if (sample == null) {
        item {
            RuntimeEmptyState(
                title = stringResource(R.string.dusk_debug_text_performance_snapshot_missing_title),
                hint = when {
                    partition.state == LoadState.ERROR -> stringResource(
                        R.string.dusk_debug_text_performance_snapshot_error_hint,
                        runtimeFailureLabel(partition.failure?.classification, resources),
                    )
                    paused -> stringResource(R.string.dusk_debug_text_performance_snapshot_paused_hint)
                    else -> stringResource(R.string.dusk_debug_text_performance_snapshot_idle_hint)
                },
            )
        }
        return
    }
    if (!sample.available || !sample.consented || (!sample.active && !paused)) {
        val hint = when {
            !sample.available -> resources.getString(R.string.dusk_debug_text_performance_unavailable_telemetry)
            !sample.consented -> resources.getString(R.string.dusk_debug_text_performance_not_consented)
            else -> resources.getString(R.string.dusk_debug_text_performance_no_window)
        }
        item {
            RuntimeEmptyState(
                title = resources.getString(R.string.dusk_debug_text_no_sampling_data),
                hint = hint,
            )
        }
        return
    }
    val quality = frameSampleQuality(sample)
    item { RuntimeMetricGrid(performanceMetrics(sample, resources)) }
    frameSampleHint(quality, resources)?.let { hint -> item { RuntimeInlineNote(hint) } }
    item { PerformanceTrendCard(sample) }
    item { AlertSummaryCard(sample, clock) }
    val alerts = sample.alerts.takeLast(100).asReversed()
    items(alerts) { alert -> AlertCard(alert, clock) }
}

@Composable
private fun PerformanceHeading(partition: RuntimePartition<PerformanceWindowSnapshot>, paused: Boolean) {
    val resources = LocalResources.current
    val sample = partition.data
    val failure = partition.failure
    val title = stringResource(RuntimeSection.PERFORMANCE.titleRes())
    when {
        partition.state == LoadState.ERROR -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_state_error),
            stateTone = RuntimeTone.DANGER,
            description = if (sample != null) {
                stringResource(
                    R.string.dusk_debug_text_performance_error_with_previous,
                    runtimeFailureLabel(failure?.classification, resources),
                )
            } else {
                stringResource(
                    R.string.dusk_debug_text_performance_error_retry,
                    runtimeFailureLabel(failure?.classification, resources),
                )
            },
        )
        paused -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_state_paused),
            stateTone = RuntimeTone.WARN,
            description = if (sample != null) {
                stringResource(R.string.dusk_debug_text_performance_paused_with_previous)
            } else {
                stringResource(R.string.dusk_debug_text_performance_paused_no_data)
            },
        )
        sample == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(partition.state.labelRes()),
            stateTone = loadStateTone(partition.state),
            description = stringResource(R.string.dusk_debug_text_performance_read_hint),
        )
        !sample.available -> RuntimeSectionHeading(
            title,
            stringResource(R.string.dusk_debug_text_performance_telemetry_unavailable_status),
            RuntimeTone.NEUTRAL,
        )
        !sample.consented -> RuntimeSectionHeading(
            title,
            stringResource(R.string.dusk_debug_text_performance_telemetry_not_consented_status),
            RuntimeTone.WARN,
        )
        !sample.active -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_performance_not_collecting_status),
            stateTone = RuntimeTone.NEUTRAL,
            description = stringResource(R.string.dusk_debug_text_performance_window_not_held),
        )
        else -> RuntimeSectionHeading(
            title,
            stringResource(R.string.dusk_debug_text_performance_live_status),
            RuntimeTone.GOOD,
        )
    }
}

/** 指标卡文案：帧率、卡顿帧与慢帧随样本充足程度切换说明与配色，主线程阻塞按真实事件计数配色。 */
internal fun performanceMetrics(sample: PerformanceWindowSnapshot, resources: Resources): List<MetricSpec> {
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
        quality == FrameSampleQuality.NONE -> resources.getString(R.string.dusk_debug_text_metric_no_frame_samples)
        else -> buildString {
            append(resources.getString(R.string.dusk_debug_text_metric_frame_count, formatCount(frames)))
            // 帧数不足时不展示卡顿率，几个帧算出的百分比没有参考意义。
            if (jankRate != null && frames >= LOW_SAMPLE_MIN_FRAMES) {
                append(" · ")
                append(resources.getString(R.string.dusk_debug_text_metric_jank_rate_suffix, formatPercent(jankRate)))
            }
            if (quality == FrameSampleQuality.LOW) {
                append(" · ")
                append(resources.getString(R.string.dusk_debug_text_metric_low_samples_suffix))
            }
        }
    }
    val fullyDrawn = sample.fullyDrawnMillis?.let { formatDuration(it, resources) }
        ?: resources.getString(R.string.dusk_debug_text_metric_not_reported)
    return listOf(
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_fps_label),
            value = if (quality == FrameSampleQuality.NONE) "—" else formatFps(fps),
            unit = "FPS",
            note = when (quality) {
                FrameSampleQuality.NONE -> resources.getString(R.string.dusk_debug_text_metric_no_frame_samples)
                FrameSampleQuality.LOW -> resources.getString(R.string.dusk_debug_text_metric_too_few_samples)
                FrameSampleQuality.NORMAL -> resources.getString(R.string.dusk_debug_text_metric_fps_note_avg)
            },
            tone = fpsTone,
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_jank_label),
            value = formatCount(sample.jank),
            unit = resources.getString(R.string.dusk_debug_text_metric_unit_frames),
            note = jankNote,
            tone = jankTone,
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_slow_frame_label),
            value = formatCount(sample.slowFrameCount),
            unit = resources.getString(R.string.dusk_debug_text_metric_unit_times),
            note = when (quality) {
                FrameSampleQuality.NONE -> resources.getString(R.string.dusk_debug_text_metric_slow_frame_note_total)
                FrameSampleQuality.LOW -> resources.getString(R.string.dusk_debug_text_metric_slow_frame_note_total_low)
                FrameSampleQuality.NORMAL -> resources.getString(R.string.dusk_debug_text_metric_slow_frame_note_threshold)
            },
            tone = when {
                sparse -> RuntimeTone.NEUTRAL
                sample.slowFrameCount == 0L -> RuntimeTone.GOOD
                else -> RuntimeTone.WARN
            },
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_main_stall_label),
            value = formatCount(sample.mainStallCount),
            unit = resources.getString(R.string.dusk_debug_text_metric_unit_times),
            note = resources.getString(R.string.dusk_debug_text_metric_main_stall_note),
            tone = if (sample.mainStallCount == 0L) RuntimeTone.GOOD else RuntimeTone.DANGER,
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_startup_label),
            value = formatDuration(sample.startupMillis, resources),
            note = resources.getString(R.string.dusk_debug_text_metric_startup_note),
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_fully_drawn_label),
            value = fullyDrawn,
            note = resources.getString(R.string.dusk_debug_text_metric_fully_drawn_note),
        ),
        MetricSpec(
            label = resources.getString(R.string.dusk_debug_text_metric_window_label),
            value = formatDuration(sample.windowMillis, resources),
            note = resources.getString(R.string.dusk_debug_text_metric_window_note),
        ),
    )
}

/** 样本不足时统一说明口径；样本充足时返回空，不占用列表空间。 */
internal fun frameSampleHint(quality: FrameSampleQuality, resources: Resources): String? = when (quality) {
    FrameSampleQuality.NONE -> resources.getString(R.string.dusk_debug_text_frame_sample_hint_none)
    FrameSampleQuality.LOW -> resources.getString(R.string.dusk_debug_text_frame_sample_hint_low)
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
            stringResource(R.string.dusk_debug_text_trend_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.onSurface,
        )
        Text(
            stringResource(R.string.dusk_debug_text_trend_subtitle, buckets.size),
            style = MaterialTheme.typography.bodySmall.valueDirection(),
            color = scheme.onSurfaceVariant,
        )
        if (!hasData) {
            Text(
                stringResource(R.string.dusk_debug_text_no_sampling_data),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = scheme.onSurface,
            )
            Text(
                stringResource(R.string.dusk_debug_text_trend_empty_detail),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        } else {
            TrendLegend(currentAverage = currentAverage, peakFrame = peakFrame)
            TrendChart(segments = segments, bucketCount = buckets.size, axisMax = axisMax, sparse = sparse)
            if (sparse) {
                Text(
                    stringResource(R.string.dusk_debug_text_trend_sparse_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.dusk_debug_text_trend_stats_note),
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
        LegendItem(
            palette.accent.content,
            stringResource(R.string.dusk_debug_text_trend_legend_current_average, formatFrameMillis(currentAverage)),
        )
        LegendItem(
            scheme.tertiary,
            stringResource(R.string.dusk_debug_text_trend_legend_window_peak, formatFrameMillis(peakFrame)),
        )
        LegendItem(
            palette.warn.content,
            stringResource(R.string.dusk_debug_text_trend_legend_hz_reference, formatFrameMillis(FRAME_BUDGET_MILLIS)),
        )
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
    val description = stringResource(
        R.string.dusk_debug_text_trend_chart_description,
        bucketCount,
        formatFrameMillis(axisMax),
    )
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
                    Text(
                        stringResource(R.string.dusk_debug_text_trend_start),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.dusk_debug_text_trend_now),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertSummaryCard(sample: PerformanceWindowSnapshot, clock: State<RuntimeClock>) {
    val resources = LocalResources.current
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
                stringResource(R.string.dusk_debug_text_alerts_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(
                if (alerts.isEmpty()) {
                    stringResource(R.string.dusk_debug_text_alerts_none)
                } else {
                    stringResource(R.string.dusk_debug_text_alerts_count, alerts.size)
                },
                badgeTone,
            )
        }
        Text(
            stringResource(R.string.dusk_debug_text_alerts_rule_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        if (alerts.isEmpty()) {
            Text(
                stringResource(R.string.dusk_debug_text_alerts_empty_window),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (slowCount > 0) {
                    StatusBadge(
                        stringResource(R.string.dusk_debug_text_alert_slow_frame_count, slowCount),
                        RuntimeTone.WARN,
                    )
                }
                if (stallCount > 0) {
                    StatusBadge(
                        stringResource(R.string.dusk_debug_text_alert_main_stall_count, stallCount),
                        RuntimeTone.DANGER,
                    )
                }
            }
            val now = clock.value
            val parts = buildList {
                sample.lastSlowFrameElapsedMillis?.let {
                    add(resources.getString(R.string.dusk_debug_text_alert_latest_slow, formatAlertMoment(it, now, resources)))
                }
                sample.lastMainStallElapsedMillis?.let {
                    add(resources.getString(R.string.dusk_debug_text_alert_latest_stall, formatAlertMoment(it, now, resources)))
                }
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
    val resources = LocalResources.current
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    val tone = if (alert.kind == PerformanceAlertKind.MAIN_STALL) RuntimeTone.DANGER else RuntimeTone.WARN
    val colors = palette.tone(tone)
    val now = clock.value
    val relative = formatAlertRelative(alert.atElapsedMillis, now, resources)?.let { " · $it" }.orEmpty()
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
                    StatusBadge(stringResource(alertSeverityLabelRes(alert.kind)), tone)
                    Text(
                        stringResource(alertTitleRes(alert.kind)),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatAlertClock(alert.atElapsedMillis, now, resources),
                        style = MaterialTheme.typography.labelMedium.valueDirection(),
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    formatAlertDuration(alert, resources) + relative,
                    style = MaterialTheme.typography.bodySmall.valueDirection(),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
