/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:55
 * @version 2.11.0
 * @description 后台状态分区：任务、遥测、抓包、进程、开关与插件
 *
 * 只读展示已有后台快照；开关值默认遮罩，进程数值每 5 秒随快照更新；
 * 内置插件按标识显示中文名，未知标识保留原值。
 */
package com.lzq.dusk.debug.panel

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.RuntimeBackgroundSnapshot
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.RuntimePluginSnapshot
import com.lzq.dusk.debug.observe.RuntimeProcessSnapshot
import com.lzq.dusk.debug.observe.label
import com.lzq.dusk.debug.observe.runtimeValue

internal fun LazyListScope.backgroundItems(
    partition: RuntimePartition<RuntimeBackgroundSnapshot>,
    reveal: Boolean,
    paused: Boolean,
    onToggleReveal: () -> Unit,
) {
    val background = partition.data
    item { RuntimePrivacyStrip(revealed = reveal, onToggle = onToggleReveal) }
    item { BackgroundHeading(partition, paused) }
    if (background == null) {
        item {
            RuntimeEmptyState(
                title = "尚无后台快照",
                hint = when {
                    partition.state == LoadState.ERROR ->
                        "读取后台状态${runtimeFailureLabel(partition.failure?.classification)}，${retryAction(paused)}。"
                    paused -> "已暂停，尚未读取后台状态；继续采样后自动读取。"
                    else -> "点击刷新读取任务、遥测、抓包、开关与进程状态。"
                },
            )
        }
        return
    }
    item {
        RuntimeCard {
            CardTitle("任务与队列")
            RuntimeStatusLine("后台任务（WorkManager）", background.workState.label(), loadStateTone(background.workState))
            RuntimeStatusLine("全局协程队列", background.coroutineState.label(), loadStateTone(background.coroutineState))
            RuntimeStatusLine("遥测持久缓冲", background.telemetryBufferState.label(), loadStateTone(background.telemetryBufferState))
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
                    "宿主未提供功能开关中心，暂无开关值。"
                } else {
                    "当前没有功能开关项。"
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
                CardTitle("插件状态", Modifier.weight(1f))
                StatusBadge("${background.plugins.size} 个", RuntimeTone.NEUTRAL)
            }
            Text(
                "不含插件实例与实例配置；耗时来自初始化快照。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (background.plugins.isEmpty()) {
        item { RuntimeInlineNote("暂无插件快照；插件尚未初始化或宿主未提供。") }
    } else {
        items(background.plugins) { plugin -> PluginRow(plugin) }
    }
}

@Composable
private fun BackgroundHeading(partition: RuntimePartition<RuntimeBackgroundSnapshot>, paused: Boolean) {
    val background = partition.data
    val title = "后台状态"
    when {
        paused && background == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = "已暂停",
            stateTone = RuntimeTone.WARN,
            description = "暂停期间不读取后台状态；继续采样后自动读取。",
        )
        partition.state == LoadState.ERROR -> RuntimeSectionHeading(
            title = title,
            stateLabel = "读取失败",
            stateTone = RuntimeTone.DANGER,
            description = if (background != null) {
                "本次${runtimeFailureLabel(partition.failure?.classification)}，以下为上次成功快照。"
            } else {
                "刷新后台状态${runtimeFailureLabel(partition.failure?.classification)}，${retryAction(paused)}。"
            },
        )
        paused -> RuntimeSectionHeading(
            title = title,
            stateLabel = "已暂停",
            stateTone = RuntimeTone.WARN,
            description = "进程数值不再定时刷新，以下为暂停时的数据；暂停期间刷新不可用。",
        )
        background == null -> RuntimeSectionHeading(
            title = title,
            stateLabel = partition.state.label(),
            stateTone = loadStateTone(partition.state),
            description = "点击刷新读取后台状态与进程数值。",
        )
        else -> RuntimeSectionHeading(
            title = title,
            stateLabel = partition.state.label(),
            stateTone = loadStateTone(partition.state),
            description = "进程数值每 5 秒更新，其余需手动刷新。",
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
        CardTitle("遥测")
        RuntimeStatusLine(
            "遥测服务",
            if (background.telemetryInstalled) "已安装" else "未安装",
            if (background.telemetryInstalled) RuntimeTone.GOOD else RuntimeTone.NEUTRAL,
        )
        RuntimeStatusLine(
            "遥测采集",
            if (background.telemetryEnabled) "已启用" else "未启用",
            if (background.telemetryEnabled) RuntimeTone.GOOD else RuntimeTone.NEUTRAL,
        )
        RuntimeStatusLine(
            "用户同意",
            if (background.consent) "已同意" else "未同意",
            if (background.consent) RuntimeTone.GOOD else RuntimeTone.WARN,
        )
        RuntimeStatusLine("下游接收方", "${background.sinkCount} 个", RuntimeTone.NEUTRAL)
        RuntimeStatusLine(
            "性能监控",
            if (background.monitoring) "运行中" else "未运行",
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
            CardTitle("抓包缓冲", Modifier.weight(1f))
            StatusBadge(
                if (background.captureActive) "抓包中" else "未抓包",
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
            "已缓冲 ${formatCount(background.captureCount)} / ${formatCount(background.captureCapacity)} 条" +
                (usage?.let { "（${formatPercent(it)}）" } ?: ""),
            style = MaterialTheme.typography.bodyMedium.valueDirection(),
            color = scheme.onSurface,
        )
        Text(
            "只展示数量；原始地址、请求头与正文不展示。",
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
            CardTitle("进程内存与数据卷", Modifier.weight(1f))
            StatusBadge(process.state.label(), loadStateTone(process.state))
        }
        val heapUsage = ratio(process.heapUsedBytes, process.heapTotalBytes)
        ProcessMetric(
            title = "虚拟机堆",
            value = "${formatBytes(process.heapUsedBytes)} / ${formatBytes(process.heapTotalBytes)}",
            fraction = heapUsage,
            note = "上限 ${formatBytes(process.heapMaxBytes)}" +
                (heapUsage?.let { " · 已用 ${formatPercent(it)}" } ?: ""),
        )
        Text(
            "进程内存（PSS）",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniValue("总计", formatBytes(process.totalPssBytes))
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
            title = "应用数据卷",
            value = "可用 ${formatBytes(process.volumeAvailableBytes)} / ${formatBytes(process.volumeTotalBytes)}",
            fraction = volumeUsage,
            note = "可用空间不等于本应用目录占用" +
                (volumeUsage?.let { " · 已用 ${formatPercent(it)}" } ?: ""),
        )
        if (process.state != LoadState.AVAILABLE) {
            Text(
                if (process.state == LoadState.UNSUPPORTED) {
                    "当前环境未提供内存或数据卷数值。"
                } else {
                    "部分内存或数据卷数值未提供，未知显示 —。"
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
    val scheme = MaterialTheme.colorScheme
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitle("功能开关", Modifier.weight(1f))
            StatusBadge(background.flagState.label(), loadStateTone(background.flagState))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniValue("覆盖项", background.flagOverrideCount?.let(::formatCount) ?: "—")
            MiniValue("最近刷新", formatWallClock(background.flagRefreshedAtMillis))
        }
        Text(
            "键名可见，开关值默认遮罩；仅当前会话可临时显示。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PluginRow(plugin: RuntimePluginSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val tone = when (plugin.state) {
        "INSTALLED" -> RuntimeTone.GOOD
        "ROLLED_BACK" -> RuntimeTone.DANGER
        "PENDING_DEFERRED" -> RuntimeTone.WARN
        else -> RuntimeTone.NEUTRAL
    }
    // 内置插件用中文名作标题并保留原标识对照；未知标识本身就是标题，不再重复一行。
    val rawId = plugin.id.take(128)
    val name = pluginDisplayName(rawId)
    val meta = buildString {
        if (name != rawId) {
            append(rawId)
            append(" · ")
        }
        append(pluginStageLabel(plugin.stage))
        append(" · 耗时 ")
        append(formatDuration(plugin.durationMillis))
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
            StatusBadge(pluginStateLabel(plugin.state), tone)
        }
        Text(
            meta,
            style = MaterialTheme.typography.bodySmall.valueDirection(),
            color = scheme.onSurfaceVariant,
        )
    }
}
