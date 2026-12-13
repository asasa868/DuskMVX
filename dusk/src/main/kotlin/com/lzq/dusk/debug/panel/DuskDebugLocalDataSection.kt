/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试面板的本地数据分区
 *
 * 展示已创建的 DataStore 键值与已登记 Room 数据库的表和行；敏感列默认遮罩，
 * 值只在此分区展示，导出诊断永远不包含原始值。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.data.DuskDataStoreEntry
import com.lzq.dusk.debug.plugin.DebugRuntime

/** 「本地数据」分区：DataStore 键值与 Room 表/行，支持刷新与敏感值开关。 */
@Composable
internal fun DuskDebugLocalDataSection() {
    var revealSensitive by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var localData by remember { mutableStateOf(DebugLocalData()) }

    LaunchedEffect(revision) {
        if (DuskDebug.enabled) localData = loadLocalData()
    }

    HorizontalDivider()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("本地数据", style = MaterialTheme.typography.titleMedium)
        TextButton(
            onClick = { revision += 1 },
            modifier = Modifier.testTag("debug-refresh-data"),
        ) { Text("刷新") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("显示敏感值", style = MaterialTheme.typography.bodySmall)
        Switch(
            checked = revealSensitive,
            onCheckedChange = { revealSensitive = it },
            modifier = Modifier.testTag("debug-reveal-sensitive"),
        )
    }
    if (localData.dataStores.isEmpty() && localData.roomTables.isEmpty()) {
        Text("未发现已创建的 DataStore 或已登记的 Room 数据库", style = MaterialTheme.typography.bodySmall)
    }
    localData.dataStores.forEach { (name, entries) ->
        Text("DataStore：$name（${entries.size} 条）", style = MaterialTheme.typography.bodyMedium)
        entries.forEach { entry ->
            Text(
                "${entry.key} = ${debugCellText(entry.key, entry.value, revealSensitive)}（${entry.type}）",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    localData.roomTables.forEach { (name, tables) ->
        Text("Room：$name（${tables.size} 张表）", style = MaterialTheme.typography.bodyMedium)
        tables.forEach { table ->
            Text("表 $table", style = MaterialTheme.typography.bodySmall)
            val rows = localData.roomRows["$name.$table"].orEmpty()
            if (rows.isEmpty()) {
                Text("（无数据）", style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    rows.first().keys.joinToString(" | "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                rows.forEach { row ->
                    Text(
                        row.entries.joinToString(" | ") { (column, value) ->
                            debugCellText(column, value, revealSensitive)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** 敏感值遮罩后的展示文本。 */
internal const val HIDDEN_VALUE: String = "<已隐藏>"

/** 面板单元格文本：敏感列默认遮罩，NULL 显示为 `null`。 */
internal fun debugCellText(key: String, value: String?, revealSensitive: Boolean): String =
    if (!revealSensitive && DebugRuntime.isSensitiveKey(key)) HIDDEN_VALUE else value ?: "null"

/** 面板一次刷新加载的本地数据快照。 */
internal data class DebugLocalData(
    val dataStores: Map<String, List<DuskDataStoreEntry>> = emptyMap(),
    val roomTables: Map<String, List<String>> = emptyMap(),
    val roomRows: Map<String, List<Map<String, String?>>> = emptyMap(),
)

private suspend fun loadLocalData(): DebugLocalData {
    val stores = DuskDebug.dataStoreNames().associateWith { name -> DuskDebug.dataStoreEntries(name) }
    val tables = DuskDebug.roomDatabaseNames().associateWith { name -> DuskDebug.roomTables(name) }
    val rows = buildMap {
        tables.forEach { (database, names) ->
            names.forEach { table -> put("$database.$table", DuskDebug.roomRows(database, table, 100)) }
        }
    }
    return DebugLocalData(dataStores = stores, roomTables = tables, roomRows = rows)
}
