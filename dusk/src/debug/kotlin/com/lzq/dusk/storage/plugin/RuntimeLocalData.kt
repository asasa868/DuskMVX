/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:31
 * @version 2.11.0
 * @description 已登记本地数据的有界只读观测
 */
package com.lzq.dusk.storage.plugin

import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.os.CancellationSignal
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.RoomDatabase
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lzq.dusk.debug.plugin.DebugRuntime
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal enum class LocalDataLoadState {
    AVAILABLE, DISABLED, NOT_INSTALLED, NOT_INITIALIZED, NOT_PROVIDED, UNSUPPORTED, LOADING, ERROR, PARTIAL,
}

internal data class LocalDataFailure(val classification: String, val retryable: Boolean)

internal data class RuntimeLocalDataSnapshot(
    val state: LocalDataLoadState,
    val databases: List<RuntimeDatabaseSnapshot>,
    val stores: List<RuntimeStoreSnapshot>,
)

internal data class RuntimeDatabaseSnapshot(
    val name: String,
    val state: LocalDataLoadState,
    val tables: List<RuntimeTableSnapshot>,
    val failure: LocalDataFailure? = null,
)

internal data class RuntimeTableSnapshot(
    val name: String,
    val state: LocalDataLoadState,
    val count: Long?,
    val rows: List<Map<String, String?>>,
    val recentRows: List<Map<String, String?>>?,
    val orderColumn: String?,
    val failure: LocalDataFailure? = null,
)

internal data class RuntimeStoreSnapshot(
    val name: String,
    val state: LocalDataLoadState,
    val entries: List<RuntimeStoreEntry>,
    val failure: LocalDataFailure? = null,
)

internal data class RuntimeStoreEntry(val key: String, val value: String?, val type: String)

internal object RuntimeLocalData {
    private const val PARTITION_TIMEOUT_MILLIS = 2_000L
    private const val MAX_DATABASES = 16
    private const val MAX_STORES = 16
    private const val MAX_TABLES = 32
    private const val MAX_COLUMNS = 64
    private const val DEFAULT_ROWS = 20
    private const val MAX_ROWS = 100
    private const val MAX_ENTRIES = 100
    private const val MAX_KEY_LENGTH = 128
    private const val MAX_VALUE_LENGTH = 1_024
    private const val MAX_IDENTIFIER_LENGTH = 256
    private const val MAX_IN_FLIGHT_READS = 2
    private val lock = Any()
    private val orders = LinkedHashMap<Pair<String, String>, String>()
    private val inFlightReads = AtomicInteger()
    private var generation = 0L

    /** 只记录意图，真实表列与主键在后台读取时验证，登记调用不查询数据库。 */
    fun registerOrder(database: String, table: String, column: String) {
        if (!DebugRuntime.enabled || !validIdentifier(database) || !validIdentifier(table) || !validIdentifier(column)) return
        if (database !in DuskStorageRuntime.databaseSnapshot()) return
        synchronized(lock) {
            if (DebugRuntime.enabled && ((database to table) in orders || orders.size < MAX_DATABASES * MAX_TABLES)) {
                orders[database to table] = column
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            orders.clear()
            generation++
        }
    }

    suspend fun load(): RuntimeLocalDataSnapshot {
        if (!DebugRuntime.enabled) return emptySnapshot(LocalDataLoadState.DISABLED)
        val version = synchronized(lock) { generation }
        val databases = DuskStorageRuntime.databaseSnapshot()
        val stores = DuskStorageRuntime.dataStoreSnapshot()
        if (databases.isEmpty() && stores.isEmpty()) {
            return emptySnapshot(if (DuskStorageRuntime.isInstalled) LocalDataLoadState.NOT_INITIALIZED else LocalDataLoadState.NOT_INSTALLED)
        }
        val orderSnapshot = synchronized(lock) { orders.toMap() }
        val result = withContext(Dispatchers.IO) {
            coroutineScope {
                val databaseResult = async { loadDatabases(databases, orderSnapshot) }
                val storeResult = async { loadStores(stores) }
                val loadedDatabases = databaseResult.await()
                val loadedStores = storeResult.await()
                val states = loadedDatabases.map { it.state } + loadedStores.map { it.state }
                RuntimeLocalDataSnapshot(
                    state = aggregate(states, databases.size > MAX_DATABASES || stores.size > MAX_STORES),
                    databases = loadedDatabases,
                    stores = loadedStores,
                )
            }
        }
        currentCoroutineContext().ensureActive()
        return if (!DebugRuntime.enabled || synchronized(lock) { generation != version }) {
            emptySnapshot(LocalDataLoadState.DISABLED)
        } else result
    }

    private suspend fun loadDatabases(
        databases: Map<String, RoomDatabase>,
        orderSnapshot: Map<Pair<String, String>, String>,
    ): List<RuntimeDatabaseSnapshot> {
        val selected = databases.entries.take(MAX_DATABASES)
        val result = ArrayList<RuntimeDatabaseSnapshot>()
        val progress = AtomicReference<RuntimeDatabaseSnapshot?>(null)
        try {
            withTimeout(PARTITION_TIMEOUT_MILLIS) {
                for ((name, database) in selected) {
                    val initial = RuntimeDatabaseSnapshot(clip(name, MAX_KEY_LENGTH), LocalDataLoadState.LOADING, emptyList())
                    progress.set(initial)
                    val snapshot = try {
                        cancellableRead { signal -> readDatabase(name, database, orderSnapshot, signal, progress) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        val failure = classify(error)
                        initial.copy(state = failureState(failure), failure = failure)
                    }
                    result.add(snapshot)
                    progress.set(null)
                }
            }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            val current = progress.get()
            if (current != null) {
                result.add(current.copy(
                    state = if (current.tables.isEmpty()) LocalDataLoadState.ERROR else LocalDataLoadState.PARTIAL,
                    tables = current.tables.map { table ->
                        if (table.state == LocalDataLoadState.LOADING) table.copy(
                            state = LocalDataLoadState.PARTIAL, failure = timeoutFailure(),
                        ) else table
                    },
                    failure = timeoutFailure(),
                ))
            }
            selected.drop(result.size).forEach { (name, _) ->
                result.add(RuntimeDatabaseSnapshot(clip(name, MAX_KEY_LENGTH), LocalDataLoadState.ERROR, emptyList(), timeoutFailure()))
            }
        }
        return result.toList()
    }

    private fun readDatabase(
        name: String,
        database: RoomDatabase,
        orderSnapshot: Map<Pair<String, String>, String>,
        signal: CancellationSignal,
        progress: AtomicReference<RuntimeDatabaseSnapshot?>,
    ): RuntimeDatabaseSnapshot {
        val initial = RuntimeDatabaseSnapshot(clip(name, MAX_KEY_LENGTH), LocalDataLoadState.NOT_INITIALIZED, emptyList())
        // 未打开的已登记实例也不能为观测而打开。
        if (!database.isOpen) return initial.copy(failure = LocalDataFailure("NOT_OPEN", true))
        val connection = try {
            database.openHelper.readableDatabase
        } catch (error: IllegalStateException) {
            return if (database.isOpen) {
                initial.copy(state = LocalDataLoadState.UNSUPPORTED, failure = LocalDataFailure("UNSUPPORTED_DRIVER", false))
            } else {
                initial.copy(failure = LocalDataFailure("NOT_OPEN", true))
            }
        }
        val tableNames = query(connection, signal,
            "SELECT name FROM sqlite_master WHERE type='table'" +
                " AND name NOT GLOB 'sqlite_*' AND name NOT GLOB 'room_*'" +
                " AND name != 'android_metadata'" +
                " ORDER BY name LIMIT ${MAX_TABLES + 1}",
        ) { cursor -> buildList { while (cursor.moveToNext()) { signal.throwIfCanceled(); add(cursor.getString(0)) } } }
        val tables = ArrayList<RuntimeTableSnapshot>()
        for (table in tableNames.take(MAX_TABLES)) {
            signal.throwIfCanceled()
            val emptyTable = RuntimeTableSnapshot(clip(table, MAX_KEY_LENGTH), LocalDataLoadState.LOADING, null, emptyList(), null, null)
            var current = emptyTable
            fun publish() {
                progress.set(initial.copy(state = LocalDataLoadState.LOADING, tables = tables.toList() + current))
            }
            publish()
            current = try {
                val columns = query(connection, signal, "PRAGMA table_info(${quote(table)})") { cursor ->
                    buildList {
                        while (cursor.moveToNext() && size <= MAX_COLUMNS) {
                            signal.throwIfCanceled()
                            add(Column(cursor.getString(cursor.getColumnIndexOrThrow("name")), cursor.getInt(cursor.getColumnIndexOrThrow("pk"))))
                        }
                    }
                }
                if (columns.isEmpty() || columns.size > MAX_COLUMNS) {
                    emptyTable.copy(state = LocalDataLoadState.UNSUPPORTED, failure = LocalDataFailure("COLUMN_LIMIT", false))
                } else {
                    val rows = readRows(connection, signal, table, columns, null)
                    current = current.copy(rows = rows.values)
                    publish()
                    val requestedOrder = orderSnapshot[name to table]
                    val primaryKey = columns.filter { it.primaryKeyPosition > 0 }.sortedBy { it.primaryKeyPosition }
                    val orderFailure = when {
                        requestedOrder == null -> null
                        columns.none { it.name == requestedOrder } -> LocalDataFailure("INVALID_ORDER", false)
                        primaryKey.isEmpty() -> LocalDataFailure("NO_PRIMARY_KEY", false)
                        else -> null
                    }
                    val order = if (requestedOrder != null && orderFailure == null) {
                        (listOf(requestedOrder) + primaryKey.map { it.name }).distinct().joinToString(", ") { "${quote(it)} DESC" }
                    } else null
                    val recent = order?.let { readRows(connection, signal, table, columns, it) }
                    current = current.copy(recentRows = recent?.values, orderColumn = if (order != null) requestedOrder?.let { clip(it, MAX_KEY_LENGTH) } else null)
                    publish()
                    val count = query(connection, signal, "SELECT COUNT(*) FROM ${quote(table)}") { cursor ->
                        if (cursor.moveToFirst()) cursor.getLong(0) else null
                    }
                    current.copy(
                        state = when {
                            orderFailure != null -> LocalDataLoadState.UNSUPPORTED
                            rows.truncated || recent?.truncated == true -> LocalDataLoadState.PARTIAL
                            else -> LocalDataLoadState.AVAILABLE
                        },
                        count = count,
                        failure = orderFailure,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                signal.throwIfCanceled()
                val failure = classify(error)
                current.copy(state = if (current.rows.isEmpty()) failureState(failure) else LocalDataLoadState.PARTIAL, failure = failure)
            }
            tables.add(current)
            progress.set(initial.copy(state = LocalDataLoadState.LOADING, tables = tables.toList()))
        }
        return initial.copy(state = aggregate(tables.map { it.state }, tableNames.size > MAX_TABLES), tables = tables.toList())
    }

    private fun readRows(
        database: SupportSQLiteDatabase,
        signal: CancellationSignal,
        table: String,
        columns: List<Column>,
        order: String?,
        limit: Int = DEFAULT_ROWS,
    ): Rows {
        // 在数据库侧截断文本、计算二进制长度，避免将完整大字段装入游标窗口。
        val projection = columns.joinToString(", ") { column ->
            val identifier = quote(column.name)
            "CASE WHEN typeof($identifier)='blob' THEN '<BLOB ' || length($identifier) || ' bytes>'" +
                " ELSE substr(CAST($identifier AS TEXT), 1, ${MAX_VALUE_LENGTH + 1}) END"
        }
        val labels = ArrayList<String>()
        columns.forEachIndexed { index, column ->
            var label = clip(column.name, MAX_KEY_LENGTH)
            var suffix = index
            while (label in labels) {
                label = clip(column.name, MAX_KEY_LENGTH - 12) + "…${suffix++}"
            }
            labels.add(label)
        }
        return query(database, signal, "SELECT $projection FROM ${quote(table)}" +
            (order?.let { " ORDER BY $it" } ?: "") + " LIMIT ${limit.coerceIn(1, MAX_ROWS)}",
        ) { cursor ->
            var truncated = columns.any { it.name.length > MAX_KEY_LENGTH }
            val rows = buildList {
                while (cursor.moveToNext()) {
                    signal.throwIfCanceled()
                    add(buildMap {
                        labels.forEachIndexed { index, label ->
                            val value = if (cursor.isNull(index)) null else cursor.getString(index)
                            if (value != null && value.length > MAX_VALUE_LENGTH) truncated = true
                            put(label, value?.let { clip(it, MAX_VALUE_LENGTH) })
                        }
                    })
                }
            }
            Rows(rows, truncated)
        }
    }

    private suspend fun loadStores(stores: Map<String, DataStore<Preferences>>): List<RuntimeStoreSnapshot> {
        val selected = stores.entries.take(MAX_STORES)
        val result = ArrayList<RuntimeStoreSnapshot>()
        try {
            withTimeout(PARTITION_TIMEOUT_MILLIS) {
                for ((name, store) in selected) {
                    val snapshot = try {
                        val preferences = store.data.first().asMap()
                        var truncated = preferences.size > MAX_ENTRIES
                        val entries = preferences.entries.take(MAX_ENTRIES).map { (key, value) ->
                            currentCoroutineContext().ensureActive()
                            val text = preferenceText(value)
                            if (key.name.length > MAX_KEY_LENGTH || text.length > MAX_VALUE_LENGTH) truncated = true
                            RuntimeStoreEntry(clip(key.name, MAX_KEY_LENGTH), clip(text, MAX_VALUE_LENGTH), preferenceType(value))
                        }
                        RuntimeStoreSnapshot(clip(name, MAX_KEY_LENGTH), if (truncated) LocalDataLoadState.PARTIAL else LocalDataLoadState.AVAILABLE, entries)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        val failure = classify(error)
                        RuntimeStoreSnapshot(clip(name, MAX_KEY_LENGTH), failureState(failure), emptyList(), failure)
                    }
                    result.add(snapshot)
                }
            }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            selected.drop(result.size).forEach { (name, _) ->
                result.add(RuntimeStoreSnapshot(clip(name, MAX_KEY_LENGTH), LocalDataLoadState.ERROR, emptyList(), timeoutFailure()))
            }
        }
        return result.toList()
    }

    private suspend fun <T> cancellableRead(block: (CancellationSignal) -> T): T = suspendCancellableCoroutine { continuation ->
        if (inFlightReads.incrementAndGet() > MAX_IN_FLIGHT_READS) {
            inFlightReads.decrementAndGet()
            continuation.resumeWithException(ReadBusyException())
        } else {
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            // 取消直接中断底层查询，调用方不等待阻塞线程退出；在途上限约束异常驱动造成的遗留工作。
            try {
                Dispatchers.IO.dispatch(continuation.context, Runnable {
                    try {
                        signal.throwIfCanceled()
                        continuation.resume(block(signal))
                    } catch (error: Throwable) {
                        continuation.resumeWithException(error)
                    } finally {
                        inFlightReads.decrementAndGet()
                    }
                })
            } catch (error: Exception) {
                inFlightReads.decrementAndGet()
                continuation.resumeWithException(error)
            }
        }
    }

    private inline fun <T> query(
        database: SupportSQLiteDatabase,
        signal: CancellationSignal,
        sql: String,
        block: (Cursor) -> T,
    ): T {
        signal.throwIfCanceled()
        return database.query(SimpleSQLiteQuery(sql), signal).use { cursor ->
            signal.throwIfCanceled()
            block(cursor)
        }
    }

    private fun preferenceText(value: Any): String = when (value) {
        is ByteArray -> "<BLOB ${value.size} bytes>"
        is Set<*> -> buildString {
            append('[')
            for (item in value) {
                if (length > 1) append(", ")
                append((item as? String).orEmpty().take(MAX_VALUE_LENGTH + 1 - length.coerceAtMost(MAX_VALUE_LENGTH)))
                if (length > MAX_VALUE_LENGTH) break
            }
            append(']')
        }
        is String, is Boolean, is Int, is Long, is Float, is Double -> value.toString()
        else -> "<unsupported>"
    }

    private fun preferenceType(value: Any): String = when (value) {
        is String -> "String"
        is Boolean -> "Boolean"
        is Int -> "Int"
        is Long -> "Long"
        is Float -> "Float"
        is Double -> "Double"
        is Set<*> -> "Set"
        is ByteArray -> "ByteArray"
        else -> "Unsupported"
    }

    private fun classify(error: Exception): LocalDataFailure = when (error) {
        is ReadBusyException -> LocalDataFailure("BUSY", true)
        is NoSuchElementException -> LocalDataFailure("EMPTY_FLOW", true)
        is IOException -> LocalDataFailure("IO", true)
        is SQLiteException -> LocalDataFailure("DATABASE", true)
        is UnsupportedOperationException -> LocalDataFailure("UNSUPPORTED_DRIVER", false)
        is IllegalStateException -> LocalDataFailure("CLOSED", true)
        else -> LocalDataFailure("READ", true)
    }

    private fun failureState(failure: LocalDataFailure): LocalDataLoadState =
        if (failure.classification == "UNSUPPORTED_DRIVER") LocalDataLoadState.UNSUPPORTED else LocalDataLoadState.ERROR

    private fun aggregate(states: List<LocalDataLoadState>, truncated: Boolean = false): LocalDataLoadState = when {
        truncated -> LocalDataLoadState.PARTIAL
        states.all { it == LocalDataLoadState.AVAILABLE } -> LocalDataLoadState.AVAILABLE
        states.distinct().size == 1 -> states.first()
        else -> LocalDataLoadState.PARTIAL
    }

    private fun timeoutFailure() = LocalDataFailure("TIMEOUT", true)
    private fun emptySnapshot(state: LocalDataLoadState) = RuntimeLocalDataSnapshot(state, emptyList(), emptyList())
    private fun validIdentifier(value: String) = value.isNotBlank() && value.length <= MAX_IDENTIFIER_LENGTH && value.none { it.code == 0 }
    private fun quote(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    private fun clip(value: String, limit: Int) = if (value.length > limit) value.take(limit - 1) + "…" else value
    private data class Column(val name: String, val primaryKeyPosition: Int)
    private data class Rows(val values: List<Map<String, String?>>, val truncated: Boolean)
    private class ReadBusyException : Exception()
}
