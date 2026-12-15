/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: Compose 调试面板
 *
 * 展示抓包、本地数据（DataStore / Room）、插件快照、依赖绑定与功能开关覆盖，
 * 支持清空、刷新、敏感值遮罩与脱敏导出；不触碰导航、媒体等能力实现。
 */
package com.lzq.dusk.debug.panel

import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.telemetry.jank.DebugPerformance
import com.lzq.dusk.telemetry.jank.PerformanceSample
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.plugin.DebugRuntime
import androidx.compose.runtime.rememberCoroutineScope
import com.lzq.dusk.debug.export.DiagnosticBundle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 默认每半秒采样，防止展示触发的新帧反过来推动面板持续重绘。 */
@Composable
fun DuskPerformancePanel(
    content: @Composable (PerformanceSample) -> Unit = { sample ->
        Text("启动插件 "+ (sample.startupMillis ?: "—") + " ms · 完整绘制 " + (sample.fullyDrawnMillis ?: "—") + " ms")
        Text("卡顿帧 "+sample.jank+" / "+sample.frames+" · 最近一帧 "+(sample.lastFrameMillis ?: "—")+" ms")
    },
) {
    if (!DuskDebug.enabled) return
    val sample by produceState(PerformanceSample()) {
        while (true) {
            val startup = DuskDebug.initializationSnapshot()?.takeIf { it.isInitialized }?.plugins?.values
                ?.filter { it.stage == InitStage.STARTUP }?.sumOf { it.durationMs }
            value = DebugPerformance.state.value.copy(startupMillis = startup)
            delay(500)
        }
    }
    content(sample)
}

/** 全屏调试面板；未启用时只展示状态说明。 */
@Composable
fun DuskDebugPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records by DuskDebug.records().collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var flagKey by remember { mutableStateOf("") }
    var flagValue by remember { mutableStateOf("") }
    val snapshot = remember(revision) { DuskDebug.initializationSnapshot() }
    val bindings = remember(revision) { DuskDebug.diBindings() }
    val flagOverrides = remember(revision) { DebugRuntime.featureFlagOverrides() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("dusk-debug-panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("DuskMVX 调试面板", style = MaterialTheme.typography.headlineSmall)
        Text(
            "enabled=${DuskDebug.enabled} captureActive=${DuskDebug.captureActive}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!DuskDebug.enabled) {
            Text("调试未启用：仅在 Core.debug == true 且未显式关闭时可用。")
            return@Column
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    DuskDebug.clearRecords()
                    revision += 1
                },
                modifier = Modifier.testTag("debug-clear"),
            ) { Text("清空记录") }
            Button(
                onClick = {
                    scope.launch {
                        exportStatus = try {
                            val file = DiagnosticBundle.shared.export(context)
                            val intent = DuskShare.intent(context, listOf(file), "application/zip", "导出调试诊断")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                            "已生成：" + file.name
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            "导出失败，请检查可用空间与分享应用"
                        }
                    }
                },
                modifier = Modifier.testTag("debug-export"),
            ) { Text("导出诊断") }
        }
        exportStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        DuskPerformancePanel()
        HorizontalDivider()
        Text("网络抓包（${records.size}）", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("debug-records")) {
            items(records, key = { it.id }) { record ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        "${record.method} ${record.url}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "状态=${record.statusCode ?: "失败"} 耗时=${record.durationMillis}ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    record.bodyPreview?.let { preview ->
                        Text(
                            preview.take(160),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        HorizontalDivider()
        Text("插件快照", style = MaterialTheme.typography.titleMedium)
        snapshot?.plugins?.values?.sortedBy { it.id }?.forEach { plugin ->
            Text(
                "${plugin.id} · ${plugin.source} · ${plugin.state} · ${plugin.durationMs}ms",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        HorizontalDivider()
        Text("依赖绑定（${bindings.size}，不含实例值）", style = MaterialTheme.typography.titleMedium)
        bindings.take(50).forEach { binding ->
            Text(
                "${binding.type} · tag=${binding.tag ?: "-"} · ${binding.kind}",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        HorizontalDivider()
        Text("FeatureFlag 覆盖", style = MaterialTheme.typography.titleMedium)
        if (flagOverrides.isEmpty()) {
            Text("当前没有调试覆盖", style = MaterialTheme.typography.bodySmall)
        } else {
            flagOverrides.toSortedMap().forEach { (key, value) ->
                Text("$key = $value", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = flagKey,
                onValueChange = { flagKey = it },
                label = { Text("键") },
                singleLine = true,
                modifier = Modifier.testTag("debug-flag-key"),
            )
            OutlinedTextField(
                value = flagValue,
                onValueChange = { flagValue = it },
                label = { Text("值（空=清除）") },
                singleLine = true,
                modifier = Modifier.testTag("debug-flag-value"),
            )
            Button(
                onClick = {
                    DuskDebug.overrideFlag(flagKey, flagValue.ifBlank { null })
                    revision += 1
                },
                modifier = Modifier.testTag("debug-flag-apply"),
            ) { Text("写入") }
        }

        DuskDebugLocalDataSection()
    }
}
