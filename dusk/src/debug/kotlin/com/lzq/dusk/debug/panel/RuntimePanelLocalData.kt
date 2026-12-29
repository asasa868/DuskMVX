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

import android.content.res.Resources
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lzq.dusk.R
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.debug.observe.RuntimePartition
import com.lzq.dusk.debug.observe.labelRes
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
    resources: Resources,
) {
    val data = partition.data
    item { RuntimePrivacyStrip(revealed = reveal, onToggle = onToggleReveal) }
    item { LocalDataHeading(partition, paused) }
    if (data == null) {
        item {
            RuntimeEmptyState(
                title = stringResource(R.string.dusk_debug_text_local_data_empty_title),
                hint = when {
                    partition.state == LoadState.ERROR -> stringResource(
                        R.string.dusk_debug_text_local_data_read_error_hint,
                        runtimeFailureLabel(partition.failure?.classification, resources),
                        retryAction(paused, resources),
                    )
                    paused -> stringResource(R.string.dusk_debug_text_local_data_empty_paused_hint)
                    else -> stringResource(R.string.dusk_debug_text_local_data_empty_default_hint)
                },
            )
        }
        return
    }

    val databases = data.databases
    if (databases.isEmpty()) {
        item { RuntimeInlineNote(stringResource(R.string.dusk_debug_text_local_data_no_databases)) }
    } else {
        val database = databases.firstOrNull { it.name == selectedDatabase } ?: databases.firstOrNull()
        item {
            RuntimeGroupHeader(
                stringResource(R.string.dusk_debug_text_local_data_databases_group),
                meta = resources.getString(R.string.dusk_debug_text_count_items, databases.size),
            )
        }
        item {
            RuntimeSelectorRow {
                databases.forEachIndexed { index, db ->
                    val stateLabel = localDataStateLabel(db.state, resources)
                    RuntimeSelectorOption(
                        label = db.name.take(128),
                        meta = if (db.tables.isNotEmpty()) {
                            resources.getString(R.string.dusk_debug_text_local_data_database_meta, stateLabel, db.tables.size)
                        } else {
                            stateLabel
                        },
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
                item { RuntimeInlineNote(databaseEmptyHint(database, resources)) }
            } else {
                val table = tables.firstOrNull { it.name == selectedTable } ?: tables.firstOrNull()
                item {
                    RuntimeGroupHeader(
                        stringResource(R.string.dusk_debug_text_local_data_tables_group),
                        meta = resources.getString(R.string.dusk_debug_text_count_rows_short, tables.size),
                    )
                }
                item {
                    RuntimeSelectorRow {
                        tables.forEachIndexed { index, tableItem ->
                            RuntimeSelectorOption(
                                label = tableItem.name.take(128),
                                meta = resources.getString(
                                    R.string.dusk_debug_text_local_data_table_meta,
                                    formatCount(tableItem.count),
                                    localDataStateLabel(tableItem.state, resources),
                                ),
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
                        item { RuntimeInlineNote(tableEmptyHint(table, resources)) }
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
        item { RuntimeInlineNote(stringResource(R.string.dusk_debug_text_local_data_no_stores)) }
    } else {
        val store = stores.firstOrNull { it.name == selectedStore } ?: stores.firstOrNull()
        item {
            RuntimeGroupHeader(
                stringResource(R.string.dusk_debug_text_local_data_stores_group),
                meta = resources.getString(R.string.dusk_debug_text_count_items, stores.size),
            )
        }
        item {
            RuntimeSelectorRow {
                stores.forEachIndexed { index, storeItem ->
                    RuntimeSelectorOption(
                        label = storeItem.name.take(128),
                        meta = resources.getString(
                            R.string.dusk_debug_text_local_data_store_meta,
                            localDataStateLabel(storeItem.state, resources),
                            storeItem.entries.size,
                        ),
                        selected = storeItem.name == store?.name,
                        onClick = { selectStore(storeItem.name) },
                        modifier = Modifier.testTag("runtime-store-$index"),
                    )
                }
            }
        }
        if (store != null) {
            if (store.entries.isEmpty()) {
                item { RuntimeInlineNote(storeEmptyHint(store, resources)) }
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
    val resources = LocalResources.current
    val data = partition.data
    val state = partition.state
    val label: String
    val tone: RuntimeTone
    val description: String
    val details = mutableListOf<String>()
    when {
        paused && data == null -> {
            label = stringResource(R.string.dusk_debug_text_state_paused)
            tone = RuntimeTone.WARN
            description = stringResource(R.string.dusk_debug_text_local_data_paused_description)
        }
        state == LoadState.ERROR -> {
            label = stringResource(R.string.dusk_debug_text_state_error)
            tone = RuntimeTone.DANGER
            description = if (data != null) {
                stringResource(
                    R.string.dusk_debug_text_local_data_error_with_previous,
                    runtimeFailureLabel(partition.failure?.classification, resources),
                    retryAction(paused, resources),
                )
            } else {
                stringResource(
                    R.string.dusk_debug_text_local_data_read_error_hint,
                    runtimeFailureLabel(partition.failure?.classification, resources),
                    retryAction(paused, resources),
                )
            }
        }
        data == null -> {
            label = stringResource(state.labelRes())
            tone = loadStateTone(state)
            description = stringResource(R.string.dusk_debug_text_local_data_default_description)
        }
        else -> {
            label = stringResource(localDataStateLabelRes(data.state))
            tone = localDataStateTone(data.state)
            description = stringResource(R.string.dusk_debug_text_local_data_readonly_description)
            when (data.state) {
                LocalDataLoadState.PARTIAL -> details += stringResource(R.string.dusk_debug_text_local_data_partial_detail)
                LocalDataLoadState.ERROR -> details += stringResource(
                    R.string.dusk_debug_text_error_retry_inline,
                    retryAction(paused, resources),
                )
                LocalDataLoadState.UNSUPPORTED -> details += stringResource(R.string.dusk_debug_text_local_data_unsupported_detail)
                LocalDataLoadState.NOT_INSTALLED -> details += stringResource(R.string.dusk_debug_text_local_data_not_installed_detail)
                LocalDataLoadState.DISABLED -> details += stringResource(R.string.dusk_debug_text_local_data_disabled_detail)
                else -> Unit
            }
        }
    }
    if (paused && data != null) details.add(0, stringResource(R.string.dusk_debug_text_paused_snapshot_detail))
    RuntimeSectionHeading(
        title = stringResource(R.string.dusk_debug_text_section_local_data_title),
        stateLabel = label,
        stateTone = tone,
        description = description,
        details = details,
    )
}

private fun databaseEmptyHint(database: RuntimeDatabaseSnapshot, resources: Resources): String {
    val state = localDataStateLabel(database.state, resources)
    val failure = database.failure
    return if (failure != null) {
        resources.getString(
            R.string.dusk_debug_text_local_data_database_empty_with_reason,
            database.name.take(64),
            state,
            localDataFailureLabel(failure.classification, resources),
        )
    } else {
        resources.getString(R.string.dusk_debug_text_local_data_database_empty, database.name.take(64), state)
    }
}

private fun tableEmptyHint(table: RuntimeTableSnapshot, resources: Resources): String {
    val hasFailure = table.failure
    return when {
        table.state == LocalDataLoadState.AVAILABLE && (table.count ?: 0L) == 0L ->
            resources.getString(R.string.dusk_debug_text_local_data_table_empty_zero_rows)
        hasFailure != null -> resources.getString(
            R.string.dusk_debug_text_local_data_rows_unavailable,
            localDataFailureLabel(hasFailure.classification, resources),
        )
        table.state == LocalDataLoadState.AVAILABLE -> resources.getString(
            R.string.dusk_debug_text_local_data_rows_empty,
            formatCount(table.count),
        )
        else -> resources.getString(
            R.string.dusk_debug_text_local_data_rows_unavailable,
            localDataStateLabel(table.state, resources),
        )
    }
}

private fun storeEmptyHint(store: RuntimeStoreSnapshot, resources: Resources): String {
    val failure = store.failure
    return when {
        store.state == LocalDataLoadState.AVAILABLE ->
            resources.getString(R.string.dusk_debug_text_local_data_store_empty_zero)
        failure != null -> resources.getString(
            R.string.dusk_debug_text_local_data_store_entries_unavailable,
            localDataFailureLabel(failure.classification, resources),
        )
        else -> resources.getString(
            R.string.dusk_debug_text_local_data_store_entries_unavailable,
            localDataStateLabel(store.state, resources),
        )
    }
}

@Composable
private fun TablePreviewHeader(databaseName: String, table: RuntimeTableSnapshot) {
    val resources = LocalResources.current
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
                stringResource(R.string.dusk_debug_text_local_data_table_title, table.name.take(128)),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(stringResource(localDataStateLabelRes(table.state)), localDataStateTone(table.state))
        }
        Text(
            stringResource(
                R.string.dusk_debug_text_local_data_table_caption,
                databaseName.take(128),
                formatCount(table.count),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        val recentText = if (recent != null) {
            val order = table.orderColumn?.take(64)
            if (order != null) {
                stringResource(R.string.dusk_debug_text_local_data_latest_rows_with_order, recent.size, order)
            } else {
                stringResource(R.string.dusk_debug_text_local_data_latest_rows_registered_order, recent.size)
            }
        } else if (rows.isNotEmpty()) {
            stringResource(R.string.dusk_debug_text_local_data_latest_rows_unavailable_with_rows, rows.size)
        } else {
            stringResource(R.string.dusk_debug_text_local_data_latest_rows_unavailable)
        }
        Text(recentText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        table.failure?.let { failure ->
            Text(
                localDataFailureLabel(failure.classification, resources),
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
            stringResource(R.string.dusk_debug_text_local_data_row_index, index + 1),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        if (row.isEmpty()) {
            Text(
                stringResource(R.string.dusk_debug_text_local_data_no_columns),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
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

