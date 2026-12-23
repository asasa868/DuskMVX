/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:35
 * @version 2.11.0
 * @description 显式挂载的只读运行观测面板
 *
 * 仅当前前台分区采样，显隐只保留在会话内，退出和后台立即恢复遮罩。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimeBackgroundSnapshot
import com.lzq.dusk.debug.observe.RuntimeCacheStat
import com.lzq.dusk.debug.observe.RuntimeSection
import com.lzq.dusk.debug.observe.RuntimeSnapshotLoader
import com.lzq.dusk.debug.observe.label
import com.lzq.dusk.debug.observe.runtimeValue
import com.lzq.dusk.debug.observe.stateIn
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuntimePanelContent(
    modifier: Modifier = Modifier, suppliedLoader: RuntimeSnapshotLoader? = null, consentGranted: Boolean? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val loader = remember(context, suppliedLoader) { suppliedLoader ?: RuntimeSnapshotLoader(context) }
    val snapshot by loader.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(RuntimeSection.PERFORMANCE) }
    var paused by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(emptySet<RuntimeSection>()) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    var selectedDatabase by remember { mutableStateOf<String?>(null) }
    var selectedTable by remember { mutableStateOf<String?>(null) }
    var selectedStore by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(consentGranted) { if (consentGranted == false) loader.clearPerformance() }

    DisposableEffect(lifecycle, loader) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                revealed = emptySet()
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

    Column(modifier.fillMaxSize().padding(12.dp).testTag("dusk-runtime-panel"),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("运行观测", style = MaterialTheme.typography.headlineSmall)
        Text("含面板开销 · 只读 · 采样可暂停", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RuntimeSection.entries.forEach { target ->
                TextButton(onClick = { refreshJob?.cancel(); section = target }, modifier = Modifier.testTag("runtime-tab-${target.name}")) {
                    Text(target.title())
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = {
                if (!refreshing) refreshJob = scope.launch {
                    refreshing = true
                    try { loader.refresh(section) } finally {
                        if (paused && section == RuntimeSection.PERFORMANCE) loader.stopPerformance()
                        refreshing = false
                    }
                }
            }, enabled = !refreshing, modifier = Modifier.testTag("runtime-refresh")) { Text("刷新") }
            TextButton(onClick = { refreshJob?.cancel(); paused = !paused }, modifier = Modifier.testTag("runtime-pause")) {
                Text(if (paused) "继续采样" else "暂停采样")
            }
            if (section == RuntimeSection.LOCAL_DATA || section == RuntimeSection.BACKGROUND) {
                TextButton(onClick = {
                    revealed = if (section in revealed) revealed - section else revealed + section
                }, modifier = Modifier.testTag("runtime-reveal")) {
                    Text(if (section in revealed) "隐藏本区值" else "显示本区值")
                }
            }
        }
        Text("${section.title()} · ${section.stateIn(snapshot).label()} · 单调时刻 ${snapshot.asOfElapsedMillis} ms",
            style = MaterialTheme.typography.bodySmall)
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().testTag("runtime-content"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (section) {
                RuntimeSection.PERFORMANCE -> performanceRows(snapshot.performance.data)
                RuntimeSection.CACHE -> cacheRows(snapshot.cache.data.orEmpty())
                RuntimeSection.BACKGROUND -> backgroundRows(snapshot.background.data, section in revealed)
                RuntimeSection.LOCAL_DATA -> localRows(
                    snapshot.localData.data, section in revealed, selectedDatabase, selectedTable, selectedStore,
                    { selectedDatabase = it; selectedTable = null }, { selectedTable = it }, { selectedStore = it },
                )
            }
        }
    }
}

private fun RuntimeSection.title(): String = when (this) {
    RuntimeSection.PERFORMANCE -> "性能与告警"
    RuntimeSection.CACHE -> "本地缓存"
    RuntimeSection.LOCAL_DATA -> "本地数据"
    RuntimeSection.BACKGROUND -> "后台状态"
}

private fun LazyListScope.performanceRows(sample: PerformanceWindowSnapshot?) {
    item { Text("性能沿用业务窗口原采集器；当前窗口包含面板开销") }
    if (sample == null) { item { Text("尚无快照") }; return }
    item { Text("遥测可用=${sample.available} · 已同意=${sample.consented} · 采集中=${sample.active}") }
    item { Text("启动插件累计安装耗时 ${sample.startupMillis ?: "—"} ms") }
    item { Text("进程至宿主首次报告完整绘制 ${sample.fullyDrawnMillis ?: "未报告"} ms") }
    item { Text("观测窗 ${sample.windowMillis} ms · 帧 ${sample.frames} · 卡顿 ${sample.jank} · FPS ${sample.fps?.let { String.format(java.util.Locale.ROOT, "%.1f", it) } ?: "—"}") }
    item { Text("慢帧 ${sample.slowFrameCount} · 主线程阻塞 ${sample.mainStallCount}") }
    item { PerformanceTrend(sample) }
    items(sample.alerts.takeLast(100)) { alert ->
        Text("${alert.kind} · ${alert.durationMillis} ms / 阈值 ${alert.thresholdMillis} ms · ${alert.atElapsedMillis} ms")
    }
}

@Composable
private fun PerformanceTrend(sample: PerformanceWindowSnapshot) {
    val values = sample.buckets.takeLast(120).map { it.averageFrameMillis ?: 0.0 }
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = "有限帧耗时趋势，共 ${values.size} 桶" }) {
        val maximum = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        values.zipWithNext().forEachIndexed { index, (first, second) ->
            val denominator = (values.size - 1).coerceAtLeast(1)
            drawLine(color, Offset(size.width * index / denominator, size.height * (1 - first / maximum).toFloat()),
                Offset(size.width * (index + 1) / denominator, size.height * (1 - second / maximum).toFloat()), strokeWidth = 2.dp.toPx())
        }
    }
}

private fun LazyListScope.cacheRows(stats: List<RuntimeCacheStat>) {
    item { Text("只统计已知目录，不读取内容或创建缓存；未知数值显示 —") }
    items(stats) { stat ->
        Text("${stat.category} · ${stat.state.label()}\n数量 ${stat.count ?: "—"} · 字节 ${stat.bytes ?: "—"}" +
            (stat.limitBytes?.let { " / 上限 $it" } ?: "") +
            (if (stat.estimated) " · 估算" else "") + (if (stat.partial) " · 统计不完整" else ""))
    }
}

private fun LazyListScope.backgroundRows(background: RuntimeBackgroundSnapshot?, reveal: Boolean) {
    if (background == null) { item { Text("尚无快照") }; return }
    item { Text("后台任务 ${background.workState.label()} · 全局协程队列 ${background.coroutineState.label()}") }
    item { Text("遥测安装=${background.telemetryInstalled} · 启用=${background.telemetryEnabled} · 同意=${background.consent} · 下游 ${background.sinkCount} · 监控=${background.monitoring}") }
    item { Text("遥测持久缓冲 ${background.telemetryBufferState.label()}") }
    item { Text("抓包激活=${background.captureActive} · ${background.captureCount}/${background.captureCapacity} 条；原始地址、头与正文不展示") }
    item {
        val p = background.process
        Text("进程内存/数据卷 · ${p.state.label()}\n虚拟机堆 ${p.heapUsedBytes ?: "—"}/${p.heapTotalBytes ?: "—"}，上限 ${p.heapMaxBytes ?: "—"} 字节\n比例内存 ${p.totalPssBytes ?: "—"} 字节；Java ${p.javaPssBytes ?: "—"} / native ${p.nativePssBytes ?: "—"}\n数据卷可用 ${p.volumeAvailableBytes ?: "—"}/${p.volumeTotalBytes ?: "—"} 字节（非应用目录大小）")
    }
    item { Text("功能开关 ${background.flagState.label()} · 覆盖 ${background.flagOverrideCount ?: "—"} · 最近刷新 ${background.flagRefreshedAtMillis ?: "未刷新"}") }
    items(background.flags.entries.toList()) { (key, value) -> Text("${key.take(128)} = ${runtimeValue(value, reveal)}") }
    item { Text("插件状态（不含实例）") }
    items(background.plugins) { plugin -> Text("${plugin.id} · ${plugin.stage} · ${plugin.state} · ${plugin.durationMillis} ms") }
}

private fun LazyListScope.localRows(
    data: RuntimeLocalDataSnapshot?, reveal: Boolean, databaseName: String?, tableName: String?, storeName: String?,
    selectDatabase: (String) -> Unit, selectTable: (String) -> Unit, selectStore: (String) -> Unit,
) {
    if (data == null) { item { Text("尚无快照") }; return }
    if (data.databases.isEmpty()) item { Text("数据库未登记，不自动打开数据库") }
    items(data.databases) { db ->
        TextButton(onClick = { selectDatabase(db.name) }) { Text("数据库 ${db.name.take(128)} · ${db.state}") }
    }
    val database = data.databases.firstOrNull { it.name == databaseName } ?: data.databases.firstOrNull()
    items(database?.tables.orEmpty()) { table ->
        TextButton(onClick = { selectTable(table.name) }) { Text("表 ${table.name.take(128)} · 行数 ${table.count ?: "—"} · ${table.state}") }
    }
    val table = database?.tables?.firstOrNull { it.name == tableName } ?: database?.tables?.firstOrNull()
    if (table != null) {
        item { Text(if (table.recentRows == null) "最近行不可用（未登记排序或排序不支持）；前 ${table.rows.size} 行，不保证最近"
            else "最近 ${table.recentRows.size} 行 · 已登记列降序与主键次序") }
        items(table.recentRows ?: table.rows) { row ->
            Text(row.entries.joinToString("\n") { (key, value) -> "${key.take(128)} = ${runtimeValue(value, reveal)}" })
        }
        if (table.rows.isEmpty()) item { Text(if (table.state.name == "AVAILABLE") "空表" else "预览不可用") }
    }
    if (data.stores.isEmpty()) item { Text("键值存储未创建，不自动初始化") }
    items(data.stores) { store ->
        TextButton(onClick = { selectStore(store.name) }) { Text("键值存储 ${store.name.take(128)} · ${store.state}") }
    }
    val store = data.stores.firstOrNull { it.name == storeName } ?: data.stores.firstOrNull()
    items(store?.entries.orEmpty()) { entry -> Text("${entry.key.take(128)} (${entry.type}) = ${runtimeValue(entry.value, reveal)}") }
}
