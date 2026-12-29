/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:35
 * @version 2.11.0
 * @description 显式挂载的只读运行观测面板
 *
 * 仅当前前台分区采样，显隐只保留在会话内，退出和后台立即恢复遮罩；
 * 暂停后冻结暂停时刻的性能数值，暂停期间任何操作都不重新打开性能采样窗口。
 */
package com.lzq.dusk.debug.panel

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dusk.R
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.RuntimeSection
import com.lzq.dusk.debug.observe.RuntimeSnapshotLoader
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 展示性能、缓存、本地数据与后台状态；由宿主在开发入口显式挂载。
 *
 * 只允许查看、刷新、暂停和当前会话显隐；不执行清理、修改或导出。
 * [modifier] 用于宿主提供尺寸与安全区，发布构建调用无动作。
 */
@Composable
fun DuskRuntimePanel(modifier: Modifier = Modifier) {
    val enabled by DebugRuntime.enabledState.collectAsStateWithLifecycle()
    if (!enabled) return
    val session by DebugRuntime.sessionVersion.collectAsStateWithLifecycle()
    val consent by TelemetryRuntime.state().consent.collectAsStateWithLifecycle()
    key(session) { RuntimePanelContent(modifier, consentGranted = consent) }
}

/**
 * 面板主体。[suppliedLoader] 与 [consentGranted] 供测试注入；
 * [elapsedRealtime] 与 [wallClockMillis] 只用于把单调时刻换算成相对时间与当天时刻，默认取系统时钟。
 */
@Composable
internal fun RuntimePanelContent(
    modifier: Modifier = Modifier,
    suppliedLoader: RuntimeSnapshotLoader? = null,
    consentGranted: Boolean? = null,
    elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    wallClockMillis: () -> Long = System::currentTimeMillis,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val loader = remember(context, suppliedLoader) { suppliedLoader ?: RuntimeSnapshotLoader(context) }
    val snapshot by loader.state.collectAsStateWithLifecycle()
    val clock = rememberRuntimeClock(elapsedRealtime, wallClockMillis, lifecycle)
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(RuntimeSection.PERFORMANCE) }
    var paused by remember { mutableStateOf(false) }
    var pausedPerformance by remember { mutableStateOf<PerformanceWindowSnapshot?>(null) }
    var revealed by remember { mutableStateOf(emptySet<RuntimeSection>()) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    var selectedDatabase by remember { mutableStateOf<String?>(null) }
    var selectedTable by remember { mutableStateOf<String?>(null) }
    var selectedStore by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(consentGranted) {
        if (consentGranted == false) {
            pausedPerformance = null
            loader.clearPerformance()
        }
    }

    DisposableEffect(lifecycle, loader) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                revealed = emptySet()
                pausedPerformance = null
                refreshJob?.cancel()
                loader.clear()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); refreshJob?.cancel(); loader.clear() }
    }
    LaunchedEffect(section, paused, lifecycle, loader) {
        refreshJob?.cancelAndJoin()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                if (!paused) {
                    loader.refresh(section)
                    when (section) {
                        RuntimeSection.PERFORMANCE -> while (true) { delay(500); loader.refresh(section) }
                        RuntimeSection.BACKGROUND -> while (true) { delay(5_000); loader.refreshProcess() }
                        else -> awaitCancellation()
                    }
                } else awaitCancellation()
            } finally { loader.stopPerformance() }
        }
    }

    // 暂停期间只展示冻结的数值：有数据按「可用」渲染并标注已暂停，没有数据按「未启用」引导继续采样。
    val performanceShown: RuntimePartition<PerformanceWindowSnapshot> = if (paused) {
        pausedPerformance?.let { RuntimePartition(LoadState.AVAILABLE, it) } ?: RuntimePartition(LoadState.DISABLED)
    } else {
        snapshot.performance
    }
    val palette = runtimePalette()
    val (samplingLabel, samplingTone) = when {
        paused -> stringResource(R.string.dusk_debug_text_state_paused) to RuntimeTone.WARN
        section == RuntimeSection.PERFORMANCE -> stringResource(R.string.dusk_debug_text_status_collecting) to RuntimeTone.GOOD
        section == RuntimeSection.BACKGROUND -> stringResource(R.string.dusk_debug_text_status_periodic_refresh) to RuntimeTone.ACCENT
        else -> stringResource(R.string.dusk_debug_text_status_on_demand) to RuntimeTone.ACCENT
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.page)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("dusk-runtime-panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 分区标签与操作固定在顶部；标题和说明作为列表首项随内容滚动，大字号下不再挤占首屏。
        SectionTabs(selected = section, onSelect = { target -> refreshJob?.cancel(); section = target })
        ActionBar(
            refreshing = refreshing,
            paused = paused,
            onRefresh = {
                if (!refreshing && !paused) refreshJob = scope.launch {
                    refreshing = true
                    try {
                        loader.refresh(section)
                    } finally {
                        refreshing = false
                    }
                }
            },
            onTogglePause = {
                refreshJob?.cancel()
                if (paused) {
                    pausedPerformance = null
                    paused = false
                } else {
                    // 冻结已发布的性能数值并标记为停用；采样循环随后取消并关闭性能窗口。
                    pausedPerformance = loader.state.value.performance.data?.copy(active = false)
                    paused = true
                }
            },
        )
        val contentModifier = Modifier.weight(1f).fillMaxWidth().testTag("runtime-content")
        key(section) {
            LazyColumn(
                modifier = contentModifier,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                item {
                    PanelHeader(
                        statusLabel = samplingLabel,
                        statusTone = samplingTone,
                        updateMeta = formatUpdateMeta(snapshot.asOfElapsedMillis, clock.value, paused, resources),
                        // 帧率与帧耗时受面板自身绘制影响，只在性能分区提示；其余分区不挂无关口径。
                        includeOverhead = section == RuntimeSection.PERFORMANCE && !paused,
                    )
                }
                when (section) {
                    RuntimeSection.PERFORMANCE -> performanceItems(performanceShown, paused, clock, resources)
                    RuntimeSection.CACHE -> cacheItems(snapshot.cache, paused, resources)
                    RuntimeSection.LOCAL_DATA -> localDataItems(
                        partition = snapshot.localData,
                        paused = paused,
                        reveal = RuntimeSection.LOCAL_DATA in revealed,
                        selectedDatabase = selectedDatabase,
                        selectedTable = selectedTable,
                        selectedStore = selectedStore,
                        selectDatabase = { selectedDatabase = it; selectedTable = null },
                        selectTable = { selectedTable = it },
                        selectStore = { selectedStore = it },
                        onToggleReveal = {
                            revealed = if (RuntimeSection.LOCAL_DATA in revealed) {
                                revealed - RuntimeSection.LOCAL_DATA
                            } else {
                                revealed + RuntimeSection.LOCAL_DATA
                            }
                        },
                        resources = resources,
                    )
                    RuntimeSection.BACKGROUND -> backgroundItems(
                        partition = snapshot.background,
                        reveal = RuntimeSection.BACKGROUND in revealed,
                        paused = paused,
                        onToggleReveal = {
                            revealed = if (RuntimeSection.BACKGROUND in revealed) {
                                revealed - RuntimeSection.BACKGROUND
                            } else {
                                revealed + RuntimeSection.BACKGROUND
                            }
                        },
                        resources = resources,
                    )
                }
            }
        }
    }
}

/**
 * 展示用的当前时刻，按 [CLOCK_TICK_MILLIS] 刷新，只驱动相对时间文案，不读取任何数据。
 * 时刻放在独立的 [State] 里，读取方只有头部说明与告警时间，计时刻度变化不会重组整张列表。
 */
@Composable
private fun rememberRuntimeClock(
    elapsedRealtime: () -> Long,
    wallClockMillis: () -> Long,
    lifecycle: Lifecycle,
): State<RuntimeClock> {
    val clock = remember { mutableStateOf(RuntimeClock(elapsedRealtime(), wallClockMillis())) }
    LaunchedEffect(lifecycle, elapsedRealtime, wallClockMillis) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                clock.value = RuntimeClock(elapsedRealtime(), wallClockMillis())
                delay(CLOCK_TICK_MILLIS)
            }
        }
    }
    return clock
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelHeader(statusLabel: String, statusTone: RuntimeTone, updateMeta: String, includeOverhead: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(R.string.dusk_debug_text_runtime_panel_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
            )
            StatusBadge(statusLabel, statusTone)
        }
        // 两行说明在 2.0 字号下各保持一行，首屏才放得下两张指标卡。
        Text(
            stringResource(R.string.dusk_debug_text_runtime_panel_readonly_hint),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Text(
            if (includeOverhead) {
                stringResource(R.string.dusk_debug_text_runtime_panel_overhead_suffix, updateMeta)
            } else {
                updateMeta
            },
            // 文案常以数字开头（「3 秒前更新」），固定从左到右阅读。
            style = MaterialTheme.typography.labelMedium.valueDirection(),
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTabs(selected: RuntimeSection, onSelect: (RuntimeSection) -> Unit) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = palette.subtle) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RuntimeSection.entries.forEach { target ->
                val active = target == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) scheme.primary else Color.Transparent)
                        .selectable(selected = active, role = Role.Tab) { onSelect(target) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("runtime-tab-${target.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(target.tabLabelRes()),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionBar(
    refreshing: Boolean,
    paused: Boolean,
    onRefresh: () -> Unit,
    onTogglePause: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 暂停期间禁用刷新：性能分区若在暂停态重读会重新打开采样窗口，其余分区也不应绕过暂停更新数值。
        Button(
            onClick = onRefresh,
            enabled = !refreshing && !paused,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("runtime-refresh"),
        ) {
            Text(
                if (refreshing) {
                    stringResource(R.string.dusk_debug_text_action_refreshing)
                } else {
                    stringResource(R.string.dusk_debug_text_action_refresh)
                },
            )
        }
        FilledTonalButton(
            onClick = onTogglePause,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("runtime-pause"),
        ) {
            Text(
                if (paused) {
                    stringResource(R.string.dusk_debug_text_action_resume_sampling)
                } else {
                    stringResource(R.string.dusk_debug_text_action_pause_sampling)
                },
            )
        }
    }
}
