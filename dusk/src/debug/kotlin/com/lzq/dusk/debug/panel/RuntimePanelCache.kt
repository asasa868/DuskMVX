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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.RuntimeCacheStat
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.label

internal fun LazyListScope.cacheItems(partition: RuntimePartition<List<RuntimeCacheStat>>, paused: Boolean) {
    val stats = partition.data
    item { CacheHeading(partition, paused) }
    if (stats == null) {
        item {
            RuntimeEmptyState(
                title = "尚无缓存统计",
                hint = when {
                    partition.state == LoadState.ERROR ->
                        "读取缓存统计${runtimeFailureLabel(partition.failure?.classification)}，${retryAction(paused)}。"
                    paused -> "已暂停，尚未读取缓存统计；继续采样后自动读取。"
                    else -> "点击刷新扫描已知缓存目录；未提供或未初始化不代表空缓存。"
                },
            )
        }
        return
    }
    if (stats.isEmpty()) {
        item { RuntimeEmptyState(title = "没有缓存统计项", hint = "当前没有可展示的已知缓存目录。") }
        return
    }
    items(stats) { stat -> CacheStatCard(stat, paused) }
}

@Composable
private fun CacheHeading(partition: RuntimePartition<List<RuntimeCacheStat>>, paused: Boolean) {
    val stats = partition.data
    val state = partition.state
    val failure = partition.failure
    val label: String
    val tone: RuntimeTone
    val description: String
    when {
        paused && stats == null -> {
            label = "已暂停"
            tone = RuntimeTone.WARN
            description = "暂停期间不读取缓存统计；继续采样后自动读取。"
        }
        state == LoadState.ERROR && stats != null -> {
            label = "读取失败"
            tone = RuntimeTone.DANGER
            description = "本次${runtimeFailureLabel(failure?.classification)}，以下为上次成功统计。"
        }
        state == LoadState.ERROR -> {
            label = "读取失败"
            tone = RuntimeTone.DANGER
            description = "刷新缓存统计${runtimeFailureLabel(failure?.classification)}，${retryAction(paused)}。"
        }
        state == LoadState.PARTIAL -> {
            label = state.label()
            tone = RuntimeTone.WARN
            description = "部分目录读取失败或超出统计预算，数值不完整；只统计已知目录，不读取内容或创建缓存。"
        }
        else -> {
            label = state.label()
            tone = loadStateTone(state)
            description = "只统计已知目录，不读取内容或创建缓存；未知显示 —，估算单独标注。"
        }
    }
    // 「未初始化」「未提供」的含义只在引导处按出现的状态说明一次，不再逐卡重复。
    val legend = stats.orEmpty().mapNotNull { stat ->
        when (stat.state) {
            LoadState.NOT_INITIALIZED -> "未初始化表示对应缓存尚未创建，不代表空缓存"
            LoadState.NOT_PROVIDED -> "未提供表示宿主未提供该项统计，不代表空缓存"
            else -> null
        }
    }.distinct()
    val known = stats.orEmpty().filter { it.bytes != null }
    val total = if (known.isEmpty()) {
        null
    } else {
        val estimated = stats.orEmpty().count { it.estimated }
        "已知大小合计 ${formatBytes(known.sumOf { it.bytes ?: 0L })}" +
            if (estimated > 0) " · 含估算项 $estimated 个" else ""
    }
    val details = buildList {
        if (paused && stats != null) add("已暂停：暂停期间不刷新，刷新不可用；以下为暂停时的数据。")
        addAll(legend.map { "$it。" })
        total?.let { add("$it。") }
    }
    RuntimeSectionHeading(
        title = "本地缓存",
        stateLabel = label,
        stateTone = tone,
        description = description,
        details = details,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CacheStatCard(stat: RuntimeCacheStat, paused: Boolean) {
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
            StatusBadge(stat.state.label(), stateTone)
        }
        if (stat.estimated || stat.partial) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (stat.estimated) StatusBadge("估算值", RuntimeTone.ACCENT)
                if (stat.partial) StatusBadge("统计不完整", RuntimeTone.WARN)
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniStat("文件数量", stat.count?.let(::formatCount) ?: "—")
            MiniStat("占用大小", formatBytes(stat.bytes))
            stat.limitBytes?.let { MiniStat("容量上限", formatBytes(it)) }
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
                "已用 ${formatBytes(stat.bytes)} / ${formatBytes(limit)}（${formatPercent(usage)}）",
                style = MaterialTheme.typography.bodySmall.valueDirection(),
                color = scheme.onSurfaceVariant,
            )
        } else if (limit != null) {
            Text(
                "上限 ${formatBytes(limit)}；当前大小未知",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        // 只保留这张卡独有的说明；未初始化、未提供、未完成等状态的通用含义已在分区引导处说明。
        if (stat.state == LoadState.ERROR) {
            Text("读取失败，${retryAction(paused)}。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (stat.state == LoadState.UNSUPPORTED) {
            Text("当前系统或目录结构不支持统计。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (stat.estimated) {
            Text(
                "大小为文本内容长度估算，不代表真实内存占用。",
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
