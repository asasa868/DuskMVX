/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:55
 * @version 2.11.0
 * @description 后台状态分区：任务、遥测、抓包、进程、开关与插件
 *
 * 只读展示已有后台快照；开关值默认遮罩，进程数值每 5 秒随快照更新；
 * 内置插件按标识显示本地化名称，未知标识保留原值。
 */
package com.lzq.dusk.debug.panel

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lzq.dusk.R
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.RuntimeBackgroundSnapshot
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.RuntimePluginSnapshot
import com.lzq.dusk.debug.observe.RuntimeProcessSnapshot
import com.lzq.dusk.debug.observe.label
import com.lzq.dusk.debug.observe.labelRes
import com.lzq.dusk.debug.observe.runtimeValue

internal fun LazyListScope.backgroundItems(
    partition: RuntimePartition<RuntimeBackgroundSnapshot>,
    reveal: Boolean,
    paused: Boolean,
    onToggleReveal: () -> Unit,
    resources: Resources,
) {
    val background = partition.data
    item { RuntimePrivacyStrip(revealed = reveal, onToggle = onToggleReveal) }
    item { BackgroundHeading(partition, paused) }
    if (background == null) {
        item {
            RuntimeEmptyState(
                title = stringResource(R.string.dusk_debug_text_background_empty_title),
                hint = when {
                    partition.state == LoadState.ERROR -> stringResource(
                        R.string.dusk_debug_text_background_error_hint,
                        runtimeFailureLabel(partition.failure?.classification, resources),
                        retryAction(paused, resources),
                    )
                    paused -> stringResource(R.string.dusk_debug_text_background_empty_paused_hint)
                    else -> stringResource(R.string.dusk_debug_text_background_empty_default_hint)
                },
            )
        }
        return
    }
    item {
        RuntimeCard {
            CardTitle(stringResource(R.string.dusk_debug_text_background_tasks_card_title))
            RuntimeStatusLine(
                stringResource(R.string.dusk_debug_text_background_workmanager_label),
                background.workState.label(resources),
                loadStateTone(background.workState),
            )
            RuntimeStatusLine(
                stringResource(R.string.dusk_debug_text_background_coroutine_queue_label),
                background.coroutineState.label(resources),
                loadStateTone(background.coroutineState),
            )
            RuntimeStatusLine(
                stringResource(R.string.dusk_debug_text_background_telemetry_buffer_label),
                background.telemetryBufferState.label(resources),
                loadStateTone(background.telemetryBufferState),
            )
        }
    }
    item { TelemetryCard(background) }
    item { CaptureCard(background) }
    item { ProcessCard(background.process) }
    item { FlagsHeaderCard(background) }
    val flags = background.flags.entries.sortedBy { it.key }
    if (flags.isEmpty()) {
        item {
            RuntimeInlineNote(
                if (background.flagState == LoadState.NOT_PROVIDED) {
                    stringResource(R.string.dusk_debug_text_background_flags_not_provided)
                } else {
                    stringResource(R.string.dusk_debug_text_background_flags_empty)
                },
            )
        }
    } else {
        items(flags) { entry ->
            RuntimeValueCard(
                keyText = entry.key.take(128),
                displayValue = runtimeValue(entry.value, reveal),
                masked = !reveal,
            )
        }
    }
    item {
        RuntimeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CardTitle(stringResource(R.string.dusk_debug_text_background_plugin_status_title), Modifier.weight(1f))
                StatusBadge(
                    stringResource(R.string.dusk_debug_text_count_items, background.plugins.size),
                    RuntimeTone.NEUTRAL,
                )
            }
            Text(
                stringResource(R.string.dusk_debug_text_background_plugin_snapshot_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (background.plugins.isEmpty()) {
        item { RuntimeInlineNote(stringResource(R.string.dusk_debug_text_background_plugin_snapshot_empty)) }
    } else {
        items(background.plugins) { plugin -> PluginRow(plugin) }
    }
}

@Composable
private fun BackgroundHeading(partition: RuntimePartition<RuntimeBackgroundSnapshot>, paused: Boolean) {
    val resources = LocalResources.current
    val background = partition.data
    val title = stringResource(R.string.dusk_debug_text_section_background_title)
    when {
        paused && background == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_state_paused),
            stateTone = RuntimeTone.WARN,
            description = stringResource(R.string.dusk_debug_text_background_paused_description),
        )
        partition.state == LoadState.ERROR -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_state_error),
            stateTone = RuntimeTone.DANGER,
            description = if (background != null) {
                stringResource(
                    R.string.dusk_debug_text_background_error_with_previous,
                    runtimeFailureLabel(partition.failure?.classification, resources),
                )
            } else {
                stringResource(
                    R.string.dusk_debug_text_background_error_retry,
                    runtimeFailureLabel(partition.failure?.classification, resources),
                    retryAction(paused, resources),
                )
            },
        )
        paused -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(R.string.dusk_debug_text_state_paused),
            stateTone = RuntimeTone.WARN,
            description = stringResource(R.string.dusk_debug_text_background_paused_detail),
        )
        background == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(partition.state.labelRes()),
            stateTone = loadStateTone(partition.state),
            description = stringResource(R.string.dusk_debug_text_background_refresh_hint),
        )
        else -> RuntimeSectionHeading(
            title = title,
            stateLabel = stringResource(partition.state.labelRes()),
            stateTone = loadStateTone(partition.state),
            description = stringResource(R.string.dusk_debug_text_background_active_description),
        )
    }
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

@Composable
private fun TelemetryCard(background: RuntimeBackgroundSnapshot) {
    RuntimeCard {
        CardTitle(stringResource(R.string.dusk_debug_text_background_telemetry_card_title))
        RuntimeStatusLine(
            stringResource(R.string.dusk_debug_text_background_telemetry_service_label),
            stringResource(
                if (background.telemetryInstalled) R.string.dusk_debug_text_state_installed
                else R.string.dusk_debug_text_state_not_installed,
            ),
            if (background.telemetryInstalled) RuntimeTone.GOOD else RuntimeTone.NEUTRAL,
        )
        RuntimeStatusLine(
            stringResource(R.string.dusk_debug_text_background_telemetry_collection_label),
            stringResource(
                if (background.telemetryEnabled) R.string.dusk_debug_text_state_enabled
                else R.string.dusk_debug_text_state_disabled,
            ),
            if (background.telemetryEnabled) RuntimeTone.GOOD else RuntimeTone.NEUTRAL,
        )
        RuntimeStatusLine(
            stringResource(R.string.dusk_debug_text_background_consent_label),
            stringResource(
                if (background.consent) R.string.dusk_debug_text_state_consented
                else R.string.dusk_debug_text_state_not_consented,
            ),
            if (background.consent) RuntimeTone.GOOD else RuntimeTone.WARN,
        )
        RuntimeStatusLine(
            stringResource(R.string.dusk_debug_text_background_sinks_label),
            stringResource(R.string.dusk_debug_text_count_items, background.sinkCount),
            RuntimeTone.NEUTRAL,
        )
        RuntimeStatusLine(
            stringResource(R.string.dusk_debug_text_background_monitoring_label),
            stringResource(
                if (background.monitoring) R.string.dusk_debug_text_state_running
                else R.string.dusk_debug_text_state_not_running,
            ),
            if (background.monitoring) RuntimeTone.GOOD else RuntimeTone.NEUTRAL,
        )
    }
}

@Composable
private fun CaptureCard(background: RuntimeBackgroundSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val palette = runtimePalette()
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitle(stringResource(R.string.dusk_debug_text_background_capture_buffer_title), Modifier.weight(1f))
            StatusBadge(
                stringResource(
                    if (background.captureActive) R.string.dusk_debug_text_background_capture_active_badge
                    else R.string.dusk_debug_text_background_capture_inactive_badge,
                ),
                if (background.captureActive) RuntimeTone.ACCENT else RuntimeTone.NEUTRAL,
            )
        }
        val usage = ratio(background.captureCount.toLong(), background.captureCapacity.toLong())
        if (usage != null) {
            RuntimeProgressBar(
                fraction = usage.toFloat().coerceIn(0f, 1f),
                track = scheme.surfaceVariant,
                fill = palette.accent.content,
            )
        }
        Text(
            if (usage != null) {
                stringResource(
                    R.string.dusk_debug_text_background_buffered_count_percent,
                    formatCount(background.captureCount),
                    formatCount(background.captureCapacity),
                    formatPercent(usage),
                )
            } else {
                stringResource(
                    R.string.dusk_debug_text_background_buffered_count,
                    formatCount(background.captureCount),
                    formatCount(background.captureCapacity),
                )
            },
            style = MaterialTheme.typography.bodyMedium.valueDirection(),
            color = scheme.onSurface,
        )
        Text(
            stringResource(R.string.dusk_debug_text_background_capture_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProcessCard(process: RuntimeProcessSnapshot) {
    val scheme = MaterialTheme.colorScheme
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitle(stringResource(R.string.dusk_debug_text_background_process_memory_title), Modifier.weight(1f))
            StatusBadge(stringResource(process.state.labelRes()), loadStateTone(process.state))
        }
        val heapUsage = ratio(process.heapUsedBytes, process.heapTotalBytes)
        ProcessMetric(
            title = stringResource(R.string.dusk_debug_text_background_jvm_heap_label),
            value = "${formatBytes(process.heapUsedBytes)} / ${formatBytes(process.heapTotalBytes)}",
            fraction = heapUsage,
            note = if (heapUsage != null) {
                stringResource(
                    R.string.dusk_debug_text_background_heap_limit_used,
                    formatBytes(process.heapMaxBytes),
                    formatPercent(heapUsage),
                )
            } else {
                stringResource(
                    R.string.dusk_debug_text_background_heap_limit,
                    formatBytes(process.heapMaxBytes),
                )
            },
        )
        Text(
            stringResource(R.string.dusk_debug_text_background_process_pss_label),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniValue(stringResource(R.string.dusk_debug_text_background_pss_total_label), formatBytes(process.totalPssBytes))
            MiniValue("Java", formatBytes(process.javaPssBytes))
            MiniValue("Native", formatBytes(process.nativePssBytes))
        }
        val volumeUsed = if (process.volumeTotalBytes != null && process.volumeAvailableBytes != null) {
            (process.volumeTotalBytes - process.volumeAvailableBytes).coerceAtLeast(0L)
        } else {
            null
        }
        val volumeUsage = ratio(volumeUsed, process.volumeTotalBytes)
        ProcessMetric(
            title = stringResource(R.string.dusk_debug_text_background_app_volume_label),
            value = stringResource(
                R.string.dusk_debug_text_background_volume_available,
                formatBytes(process.volumeAvailableBytes),
                formatBytes(process.volumeTotalBytes),
            ),
            fraction = volumeUsage,
            note = if (volumeUsage != null) {
                stringResource(
                    R.string.dusk_debug_text_background_volume_note_used,
                    formatPercent(volumeUsage),
                )
            } else {
                stringResource(R.string.dusk_debug_text_background_volume_note)
            },
        )
        if (process.state != LoadState.AVAILABLE) {
            Text(
                if (process.state == LoadState.UNSUPPORTED) {
                    stringResource(R.string.dusk_debug_text_background_process_unsupported)
                } else {
                    stringResource(R.string.dusk_debug_text_background_process_partial)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProcessMetric(title: String, value: String, fraction: Double?, note: String) {
    val scheme = MaterialTheme.colorScheme
    val palette = runtimePalette()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ).valueDirection(),
            color = scheme.onSurface,
        )
        if (fraction != null) {
            RuntimeProgressBar(
                fraction = fraction.toFloat().coerceIn(0f, 1f),
                track = scheme.surfaceVariant,
                fill = palette.accent.content,
            )
        }
        Text(note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun MiniValue(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ).valueDirection(),
            color = scheme.onSurface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagsHeaderCard(background: RuntimeBackgroundSnapshot) {
    val resources = LocalResources.current
    val scheme = MaterialTheme.colorScheme
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitle(stringResource(R.string.dusk_debug_text_background_flags_card_title), Modifier.weight(1f))
            StatusBadge(stringResource(background.flagState.labelRes()), loadStateTone(background.flagState))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniValue(stringResource(R.string.dusk_debug_text_background_flag_overrides_label), background.flagOverrideCount?.let(::formatCount) ?: "—")
            MiniValue(
                stringResource(R.string.dusk_debug_text_background_flag_last_refresh_label),
                formatWallClock(background.flagRefreshedAtMillis, resources),
            )
        }
        Text(
            stringResource(R.string.dusk_debug_text_background_flags_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PluginRow(plugin: RuntimePluginSnapshot) {
    val resources = LocalResources.current
    val scheme = MaterialTheme.colorScheme
    val tone = when (plugin.state) {
        "INSTALLED" -> RuntimeTone.GOOD
        "ROLLED_BACK" -> RuntimeTone.DANGER
        "PENDING_DEFERRED" -> RuntimeTone.WARN
        else -> RuntimeTone.NEUTRAL
    }
    // 内置插件用显示名作标题并保留原标识对照；未知标识本身就是标题，不再重复一行。
    val rawId = plugin.id.take(128)
    val nameRes = pluginDisplayNameRes(rawId)
    val name = if (nameRes != null) stringResource(nameRes) else rawId
    val stateRes = pluginStateLabelRes(plugin.state)
    val stateLabel = if (stateRes != null) stringResource(stateRes) else plugin.state.take(32)
    val stageDuration = stringResource(
        R.string.dusk_debug_text_background_plugin_meta_stage_duration,
        pluginStageLabel(plugin.stage, resources),
        formatDuration(plugin.durationMillis, resources),
    )
    val meta = buildString {
        if (name != rawId) {
            append(rawId)
            append(" · ")
        }
        append(stageDuration)
    }
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(stateLabel, tone)
        }
        Text(
            meta,
            style = MaterialTheme.typography.bodySmall.valueDirection(),
            color = scheme.onSurfaceVariant,
        )
    }
}
