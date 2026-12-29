/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:45
 * @version 2.11.0
 * @description 本地缓存分区：分类卡片、字节单位与上限占比
 *
 * 只读渲染已知目录统计，不读取文件内容、不创建缓存、不提供清理操作；
 * 状态的通用含义只在分区引导说明一次，卡片只留名称、徽标与数值。
 */
package com.lzq.dusk.debug.panel

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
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
import com.lzq.dusk.debug.observe.RuntimeCacheStat
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.labelRes

internal fun LazyListScope.cacheItems(
    partition: RuntimePartition<List<RuntimeCacheStat>>,
    paused: Boolean,
    resources: Resources,
) {
    val stats = partition.data
    item { CacheHeading(partition, paused) }
    if (stats == null) {
        item {
            RuntimeEmptyState(
                title = stringResource(R.string.dusk_debug_text_cache_empty_title),
                hint = when {
                    partition.state == LoadState.ERROR -> stringResource(
                        R.string.dusk_debug_text_cache_empty_error_hint,
                        runtimeFailureLabel(partition.failure?.classification, resources),
                        retryAction(paused, resources),
                    )
                    paused -> stringResource(R.string.dusk_debug_text_cache_empty_paused_hint)
                    else -> stringResource(R.string.dusk_debug_text_cache_empty_default_hint)
                },
            )
        }
        return
    }
    if (stats.isEmpty()) {
        item {
            RuntimeEmptyState(
                title = stringResource(R.string.dusk_debug_text_cache_no_items_title),
                hint = stringResource(R.string.dusk_debug_text_cache_no_items_hint),
            )
        }
        return
    }
    items(stats) { stat -> CacheStatCard(stat, paused) }
}

@Composable
private fun CacheHeading(partition: RuntimePartition<List<RuntimeCacheStat>>, paused: Boolean) {
    val resources = LocalResources.current
    val stats = partition.data
    val state = partition.state
    val failure = partition.failure
    val label: String
    val tone: RuntimeTone
    val description: String
    when {
        paused && stats == null -> {
            label = stringResource(R.string.dusk_debug_text_state_paused)
            tone = RuntimeTone.WARN
            description = stringResource(R.string.dusk_debug_text_cache_paused_description)
        }
        state == LoadState.ERROR && stats != null -> {
            label = stringResource(R.string.dusk_debug_text_state_error)
            tone = RuntimeTone.DANGER
            description = stringResource(
                R.string.dusk_debug_text_cache_error_with_previous,
                runtimeFailureLabel(failure?.classification, resources),
            )
        }
        state == LoadState.ERROR -> {
            label = stringResource(R.string.dusk_debug_text_state_error)
            tone = RuntimeTone.DANGER
            description = stringResource(
                R.string.dusk_debug_text_cache_error_retry,
                runtimeFailureLabel(failure?.classification, resources),
                retryAction(paused, resources),
            )
        }
        state == LoadState.PARTIAL -> {
            label = stringResource(state.labelRes())
            tone = RuntimeTone.WARN
            description = stringResource(R.string.dusk_debug_text_cache_partial_description)
        }
        else -> {
            label = stringResource(state.labelRes())
            tone = loadStateTone(state)
            description = stringResource(R.string.dusk_debug_text_cache_default_description)
        }
    }
    // 「未初始化」「未提供」的含义只在引导处按出现的状态说明一次，不再逐卡重复。
    val legend = stats.orEmpty().mapNotNull { stat ->
        when (stat.state) {
            LoadState.NOT_INITIALIZED -> resources.getString(R.string.dusk_debug_text_cache_legend_not_initialized)
            LoadState.NOT_PROVIDED -> resources.getString(R.string.dusk_debug_text_cache_legend_not_provided)
            else -> null
        }
    }.distinct()
    val known = stats.orEmpty().filter { it.bytes != null }
    val total = if (known.isEmpty()) {
        null
    } else {
        val estimated = stats.orEmpty().count { it.estimated }
        val totalBytes = formatBytes(known.sumOf { it.bytes ?: 0L })
        if (estimated > 0) {
            resources.getString(R.string.dusk_debug_text_cache_total_known_with_estimated, totalBytes, estimated)
        } else {
            resources.getString(R.string.dusk_debug_text_cache_total_known, totalBytes)
        }
    }
    val details = buildList {
        if (paused && stats != null) add(resources.getString(R.string.dusk_debug_text_paused_snapshot_detail))
        addAll(legend)
        total?.let(::add)
    }
    RuntimeSectionHeading(
        title = stringResource(R.string.dusk_debug_text_section_cache_title),
        stateLabel = label,
        stateTone = tone,
        description = description,
        details = details,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CacheStatCard(stat: RuntimeCacheStat, paused: Boolean) {
    val resources = LocalResources.current
    val scheme = MaterialTheme.colorScheme
    val palette = runtimePalette()
    val stateTone = if (stat.partial && stat.state == LoadState.AVAILABLE) RuntimeTone.WARN else loadStateTone(stat.state)
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stat.category.take(128),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(stringResource(stat.state.labelRes()), stateTone)
        }
        if (stat.estimated || stat.partial) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (stat.estimated) StatusBadge(stringResource(R.string.dusk_debug_text_estimated_badge), RuntimeTone.ACCENT)
                if (stat.partial) StatusBadge(stringResource(R.string.dusk_debug_text_partial_stat_badge), RuntimeTone.WARN)
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniStat(stringResource(R.string.dusk_debug_text_cache_file_count_label), stat.count?.let(::formatCount) ?: "—")
            MiniStat(stringResource(R.string.dusk_debug_text_cache_size_label), formatBytes(stat.bytes))
            stat.limitBytes?.let { MiniStat(stringResource(R.string.dusk_debug_text_cache_limit_label), formatBytes(it)) }
        }
        val limit = stat.limitBytes
        val usage = ratio(stat.bytes, limit)
        if (usage != null) {
            val barTone = when {
                usage >= 0.9 -> RuntimeTone.DANGER
                usage >= 0.7 -> RuntimeTone.WARN
                else -> RuntimeTone.ACCENT
            }
            RuntimeProgressBar(
                fraction = usage.toFloat().coerceIn(0f, 1f),
                track = scheme.surfaceVariant,
                fill = palette.tone(barTone).content,
            )
            Text(
                stringResource(
                    R.string.dusk_debug_text_cache_usage,
                    formatBytes(stat.bytes),
                    formatBytes(limit),
                    formatPercent(usage),
                ),
                style = MaterialTheme.typography.bodySmall.valueDirection(),
                color = scheme.onSurfaceVariant,
            )
        } else if (limit != null) {
            Text(
                stringResource(R.string.dusk_debug_text_cache_limit_unknown, formatBytes(limit)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        // 只保留这张卡独有的说明；未初始化、未提供、未完成等状态的通用含义已在分区引导处说明。
        if (stat.state == LoadState.ERROR) {
            Text(
                stringResource(R.string.dusk_debug_text_error_retry_inline, retryAction(paused, resources)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (stat.state == LoadState.UNSUPPORTED) {
            Text(
                stringResource(R.string.dusk_debug_text_cache_unsupported_inline),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (stat.estimated) {
            Text(
                stringResource(R.string.dusk_debug_text_cache_estimate_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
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
