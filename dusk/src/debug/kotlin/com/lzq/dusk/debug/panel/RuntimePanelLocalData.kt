/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:50
 * @version 2.11.0
 * @description 本地数据分区：数据库、表预览与键值存储
 *
 * 只读展示已登记实例；键值与行数据默认遮罩，显露仅作用于当前会话。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.label
import com.lzq.dusk.debug.observe.runtimeValue
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import com.lzq.dusk.storage.plugin.RuntimeDatabaseSnapshot
import com.lzq.dusk.storage.plugin.RuntimeLocalDataSnapshot
import com.lzq.dusk.storage.plugin.RuntimeStoreSnapshot
import com.lzq.dusk.storage.plugin.RuntimeTableSnapshot

internal fun LazyListScope.localDataItems(
    partition: RuntimePartition<RuntimeLocalDataSnapshot>,
    paused: Boolean,
    reveal: Boolean,
    selectedDatabase: String?,
    selectedTable: String?,
    selectedStore: String?,
    selectDatabase: (String) -> Unit,
    selectTable: (String) -> Unit,
    selectStore: (String) -> Unit,
    onToggleReveal: () -> Unit,
) {
    val data = partition.data
    item { RuntimePrivacyStrip(revealed = reveal, onToggle = onToggleReveal) }
    item { LocalDataHeading(partition, paused) }
    if (data == null) {
        item {
            RuntimeEmptyState(
                title = "尚无本地数据快照",
                hint = when {
                    partition.state == LoadState.ERROR ->
                        "读取本地数据${runtimeFailureLabel(partition.failure?.classification)}，${retryAction(paused)}。"
                    paused -> "已暂停，尚未读取本地数据；继续采样后自动读取。"
                    else -> "点击刷新读取已登记实例；不自动创建数据库或数据存储。"
                },
            )
        }
        return
    }

    val databases = data.databases
    if (databases.isEmpty()) {
        item { RuntimeInlineNote("数据库未登记，不自动建库。") }
    } else {
        val database = databases.firstOrNull { it.name == selectedDatabase } ?: databases.firstOrNull()
        item { RuntimeGroupHeader("数据库", meta = "${databases.size} 个") }
        item {
            RuntimeSelectorRow {
                databases.forEachIndexed { index, db ->
                    RuntimeSelectorOption(
                        label = db.name.take(128),
                        meta = localDataStateLabel(db.state) +
                            if (db.tables.isNotEmpty()) " · ${db.tables.size} 张表" else "",
                        selected = db.name == database?.name,
                        onClick = { selectDatabase(db.name) },
                        modifier = Modifier.testTag("runtime-db-$index"),
                    )
                }
            }
        }
        if (database != null) {
            val tables = database.tables
            if (tables.isEmpty()) {
                item { RuntimeInlineNote(databaseEmptyHint(database)) }
            } else {
                val table = tables.firstOrNull { it.name == selectedTable } ?: tables.firstOrNull()
                item { RuntimeGroupHeader("数据表", meta = "${tables.size} 张") }
                item {
                    RuntimeSelectorRow {
                        tables.forEachIndexed { index, tableItem ->
                            RuntimeSelectorOption(
                                label = tableItem.name.take(128),
                                meta = "行数 ${formatCount(tableItem.count)} · ${localDataStateLabel(tableItem.state)}",
                                selected = tableItem.name == table?.name,
                                onClick = { selectTable(tableItem.name) },
                                modifier = Modifier.testTag("runtime-table-$index"),
                            )
                        }
                    }
                }
                if (table != null) {
                    item { TablePreviewHeader(database.name, table) }
                    val rows = table.recentRows ?: table.rows
                    if (rows.isEmpty()) {
                        item { RuntimeInlineNote(tableEmptyHint(table)) }
                    } else {
                        items(rows.size) { index ->
                            RowPreviewCard(index = index, row = rows[index], reveal = reveal)
                        }
                    }
                }
            }
        }
    }

    val stores = data.stores
    if (stores.isEmpty()) {
        item { RuntimeInlineNote("键值存储未创建，不自动初始化或写入。") }
    } else {
        val store = stores.firstOrNull { it.name == selectedStore } ?: stores.firstOrNull()
        item { RuntimeGroupHeader("键值存储", meta = "${stores.size} 个") }
        item {
            RuntimeSelectorRow {
                stores.forEachIndexed { index, storeItem ->
                    RuntimeSelectorOption(
                        label = storeItem.name.take(128),
                        meta = "${localDataStateLabel(storeItem.state)} · ${storeItem.entries.size} 项",
                        selected = storeItem.name == store?.name,
                        onClick = { selectStore(storeItem.name) },
                        modifier = Modifier.testTag("runtime-store-$index"),
                    )
                }
            }
        }
        if (store != null) {
            if (store.entries.isEmpty()) {
                item { RuntimeInlineNote(storeEmptyHint(store)) }
            } else {
                items(store.entries) { entry ->
                    RuntimeValueCard(
                        keyText = entry.key.take(128),
                        displayValue = runtimeValue(entry.value, reveal),
                        masked = !reveal,
                        badge = entry.type.take(32),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalDataHeading(partition: RuntimePartition<RuntimeLocalDataSnapshot>, paused: Boolean) {
    val data = partition.data
    val state = partition.state
    val label: String
    val tone: RuntimeTone
    val description: String
    val details = mutableListOf<String>()
    when {
        paused && data == null -> {
            label = "已暂停"
            tone = RuntimeTone.WARN
            description = "暂停期间不读取本地数据；继续采样后自动读取。"
        }
        state == LoadState.ERROR -> {
            label = "读取失败"
            tone = RuntimeTone.DANGER
            description = if (data != null) {
                "本次${runtimeFailureLabel(partition.failure?.classification)}，以下为上次成功快照，${retryAction(paused)}。"
            } else {
                "读取本地数据${runtimeFailureLabel(partition.failure?.classification)}，${retryAction(paused)}。"
            }
        }
        data == null -> {
            label = state.label()
            tone = loadStateTone(state)
            description = "只读查看已登记实例，点击刷新读取。"
        }
        else -> {
            label = localDataStateLabel(data.state)
            tone = localDataStateTone(data.state)
            description = "只读查看已登记实例"
            when (data.state) {
                LocalDataLoadState.PARTIAL -> details += "部分实例读取失败或超出上限，数值可能不完整。"
                LocalDataLoadState.ERROR -> details += "读取失败，${retryAction(paused)}。"
                LocalDataLoadState.UNSUPPORTED -> details += "当前驱动不支持只读预览。"
                LocalDataLoadState.NOT_INSTALLED -> details += "存储能力未安装。"
                LocalDataLoadState.DISABLED -> details += "存储读取未启用。"
                else -> Unit
            }
        }
    }
    if (paused && data != null) details.add(0, "已暂停：暂停期间不刷新，刷新不可用；以下为暂停时的数据。")
    RuntimeSectionHeading(
        title = "本地数据",
        stateLabel = label,
        stateTone = tone,
        description = description,
        details = details,
    )
}

private fun databaseEmptyHint(database: RuntimeDatabaseSnapshot): String {
    val state = localDataStateLabel(database.state)
    val reason = database.failure?.let { "：${localDataFailureLabel(it.classification)}" }.orEmpty()
    return "${database.name.take(64)} 暂无数据表（$state$reason）"
}

private fun tableEmptyHint(table: RuntimeTableSnapshot): String {
    val hasFailure = table.failure
    return when {
        table.state == LocalDataLoadState.AVAILABLE && (table.count ?: 0L) == 0L -> "空表（0 行）"
        hasFailure != null -> "行预览不可用：${localDataFailureLabel(hasFailure.classification)}"
        table.state == LocalDataLoadState.AVAILABLE -> "行预览为空：当前行数 ${formatCount(table.count)}"
        else -> "行预览不可用：${localDataStateLabel(table.state)}"
    }
}

private fun storeEmptyHint(store: RuntimeStoreSnapshot): String {
    val failure = store.failure
    return when {
        store.state == LocalDataLoadState.AVAILABLE -> "空存储（0 项）"
        failure != null -> "键值项不可用：${localDataFailureLabel(failure.classification)}"
        else -> "键值项不可用：${localDataStateLabel(store.state)}"
    }
}

@Composable
private fun TablePreviewHeader(databaseName: String, table: RuntimeTableSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val recent = table.recentRows
    val rows = recent ?: table.rows
    RuntimeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "表 ${table.name.take(128)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(localDataStateLabel(table.state), localDataStateTone(table.state))
        }
        Text(
            "数据库 ${databaseName.take(128)} · 行数 ${formatCount(table.count)}",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        val recentText = if (recent != null) {
            val order = table.orderColumn?.take(64)
            "最近 ${recent.size} 行" + if (order != null) "（按 $order 降序，附主键次序）" else "（已登记排序，附主键次序）"
        } else if (rows.isNotEmpty()) {
            "最近行不可用（未登记排序或排序不支持）；以下 ${rows.size} 行不保证最近"
        } else {
            "最近行不可用（未登记排序或排序不支持）"
        }
        Text(recentText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        table.failure?.let { failure ->
            Text(
                localDataFailureLabel(failure.classification),
                style = MaterialTheme.typography.bodySmall,
                color = runtimePalette().warn.content,
            )
        }
    }
}

@Composable
private fun RowPreviewCard(index: Int, row: Map<String, String?>, reveal: Boolean) {
    val scheme = MaterialTheme.colorScheme
    RuntimeCard {
        Text(
            "第 ${index + 1} 行",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        if (row.isEmpty()) {
            Text("（无列）", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        row.forEach { (key, value) ->
            RuntimeValuePair(
                keyText = key.take(128),
                displayValue = runtimeValue(value, reveal),
                masked = !reveal,
            )
        }
    }
}

