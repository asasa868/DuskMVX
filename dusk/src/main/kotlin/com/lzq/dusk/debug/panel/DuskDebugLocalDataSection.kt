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

import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.R
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.debug.data.DuskDataStoreEntry
import com.lzq.dusk.debug.plugin.DebugRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 「本地数据」分区：DataStore 键值与 Room 表/行，支持刷新与敏感值开关。 */
@UiThread
@Composable
internal fun DuskDebugLocalDataSection() {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled by DebugRuntime.enabledState.collectAsStateWithLifecycle()
    var revealSensitive by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var localData by remember { mutableStateOf(DebugLocalData()) }

    // 后台、销毁与停用调试时恢复遮罩，避免敏感值跨页面保留。
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                revealSensitive = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(enabled) {
        if (!enabled) revealSensitive = false
    }
    LaunchedEffect(revision) {
        if (DuskDebug.enabled) {
            localData = loadLocalData()
        } else {
            revealSensitive = false
        }
    }

    HorizontalDivider()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.dusk_text_debug_panel_local_data), style = MaterialTheme.typography.titleMedium)
        TextButton(
            onClick = { revision += 1 },
            modifier = Modifier.testTag("debug-refresh-data"),
        ) { Text(stringResource(R.string.dusk_text_debug_panel_refresh)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.dusk_text_debug_panel_show_sensitive_values), style = MaterialTheme.typography.bodySmall)
        Switch(
            checked = revealSensitive,
            onCheckedChange = { revealSensitive = it },
            modifier = Modifier.testTag("debug-reveal-sensitive"),
        )
    }
    val hasAnyData = localData.dataStores.isNotEmpty() || localData.roomTables.isNotEmpty() ||
        localData.dataStoreErrors.isNotEmpty() || localData.roomErrors.isNotEmpty() || localData.tableErrors.isNotEmpty()
    if (!hasAnyData) {
        Text(stringResource(R.string.dusk_text_debug_no_local_data), style = MaterialTheme.typography.bodySmall)
    }
    localData.dataStoreErrors.forEach { name ->
        Text(stringResource(R.string.dusk_text_debug_panel_datastore_read_failed, name), style = MaterialTheme.typography.bodySmall)
    }
    localData.roomErrors.forEach { name ->
        Text(stringResource(R.string.dusk_text_debug_panel_room_read_failed, name), style = MaterialTheme.typography.bodySmall)
    }
    val hiddenValue = stringResource(R.string.dusk_text_debug_panel_hidden)
    localData.dataStores.forEach { (name, entries) ->
        Text(
            stringResource(R.string.dusk_text_debug_panel_datastore_entries, name, entries.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        entries.forEach { entry ->
            Text(
                stringResource(
                    R.string.dusk_text_debug_local_entry,
                    entry.key,
                    debugCellText(entry.key, entry.value, revealSensitive, hiddenValue),
                    entry.type,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    localData.roomTables.forEach { (name, tables) ->
        Text(
            stringResource(R.string.dusk_text_debug_panel_room_tables, name, tables.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        tables.forEach { table ->
            Text(stringResource(R.string.dusk_text_debug_panel_table, table), style = MaterialTheme.typography.bodySmall)
            val rows = localData.roomRows["$name.$table"].orEmpty()
            if ("$name.$table" in localData.tableErrors) {
                Text(stringResource(R.string.dusk_text_debug_panel_read_failed), style = MaterialTheme.typography.bodySmall)
            } else if (rows.isEmpty()) {
                Text(stringResource(R.string.dusk_text_debug_panel_no_data), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    rows.first().keys.joinToString(" | "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                rows.forEach { row ->
                    Text(
                        row.entries.joinToString(" | ") { (column, value) ->
                            debugCellText(column, value, revealSensitive, hiddenValue)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
    if (localData.truncated) {
        Text(stringResource(R.string.dusk_text_debug_panel_data_exceeds_panel_limit_only_first_part), style = MaterialTheme.typography.bodySmall)
    }
}

/** 面板单元格文本：敏感列默认遮罩，NULL 显示为 `null`。 */
internal fun debugCellText(key: String, value: String?, revealSensitive: Boolean, hiddenValue: String): String =
    if (!revealSensitive && DebugRuntime.isSensitiveKey(key)) hiddenValue else value ?: "null"

/** 面板一次刷新加载的本地数据快照。 */
internal data class DebugLocalData(
    val dataStores: Map<String, List<DuskDataStoreEntry>> = emptyMap(),
    val dataStoreErrors: Set<String> = emptySet(),
    val roomTables: Map<String, List<String>> = emptyMap(),
    val roomErrors: Set<String> = emptySet(),
    val roomRows: Map<String, List<Map<String, String?>>> = emptyMap(),
    val tableErrors: Set<String> = emptySet(),
    val truncated: Boolean = false,
)

private const val PANEL_READ_TIMEOUT_MILLIS = 2_000L
private const val MAX_PANEL_STORES = 16
private const val MAX_PANEL_DATABASES = 16
private const val MAX_PANEL_TABLES_PER_DATABASE = 32
private const val PANEL_ROWS_PER_TABLE = 100

/**
 * 在 IO 线程按分区隔离加载本地数据。
 *
 * 单个 DataStore / 数据库 / 表读取失败只记录错误标记，不让异常逃逸到 Compose 协程；
 * 读取数量与超时受面板上限约束，避免超大宿主数据拖垮调试界面。
 */
private suspend fun loadLocalData(): DebugLocalData = withContext(Dispatchers.IO) {
    val allStoreNames = DuskDebug.dataStoreNames()
    val storeNames = allStoreNames.take(MAX_PANEL_STORES)
    val stores = LinkedHashMap<String, List<DuskDataStoreEntry>>()
    val storeErrors = LinkedHashSet<String>()
    for (name in storeNames) {
        try {
            val entries = withTimeoutOrNull(PANEL_READ_TIMEOUT_MILLIS) { DuskDebug.dataStoreEntries(name) }
            if (entries == null) storeErrors += name else stores[name] = entries
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            storeErrors += name
        }
    }

    val allDatabaseNames = DuskDebug.roomDatabaseNames()
    val databaseNames = allDatabaseNames.take(MAX_PANEL_DATABASES)
    val tables = LinkedHashMap<String, List<String>>()
    val roomErrors = LinkedHashSet<String>()
    var truncated = storeNames.size < allStoreNames.size || databaseNames.size < allDatabaseNames.size
    for (database in databaseNames) {
        try {
            val names = DuskDebug.roomTables(database)
            val selected = names.take(MAX_PANEL_TABLES_PER_DATABASE)
            if (selected.size < names.size) truncated = true
            tables[database] = selected
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            roomErrors += database
        }
    }

    val rows = LinkedHashMap<String, List<Map<String, String?>>>()
    val tableErrors = LinkedHashSet<String>()
    tables.forEach { (database, names) ->
        names.forEach { table ->
            val key = "$database.$table"
            try {
                rows[key] = DuskDebug.roomRows(database, table, PANEL_ROWS_PER_TABLE)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                tableErrors += key
            }
        }
    }

    DebugLocalData(
        dataStores = stores,
        dataStoreErrors = storeErrors,
        roomTables = tables,
        roomErrors = roomErrors,
        roomRows = rows,
        tableErrors = tableErrors,
        truncated = truncated,
    )
}
