/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:31
 * @version 2.11.0
 * @description 本地数据只读快照的边界与取消测试
 */
package com.lzq.dusk.storage.plugin

import android.app.Application
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.debug.DebugRoomDatabase
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RuntimeLocalDataTest {
    private lateinit var application: Application
    private val databases = ArrayList<DebugRoomDatabase>()
    private val storeFlows = HashMap<String, Flow<Preferences>>()
    private val factoryCalls = AtomicInteger()

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        DebugRuntime.reset()
        RuntimeLocalData.reset()
        installStorage()
        DuskContainer.current().isDebug = true
        DebugRuntime.install(DuskContainer.current(), DebugConfig())
    }

    @After
    fun tearDown() {
        RuntimeLocalData.reset()
        DebugRuntime.reset()
        DuskStorageRuntime.reset()
        databases.forEach { it.close() }
        DuskContainer.reset()
    }

    @Test
    fun loadDoesNotInitializeUnregisteredStorage() = runBlocking {
        val before = application.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(application.filesDir).path }.toSet()

        val snapshot = RuntimeLocalData.load { true }

        assertEquals(LocalDataLoadState.NOT_INITIALIZED, snapshot.state)
        assertTrue(snapshot.databases.isEmpty())
        assertTrue(snapshot.stores.isEmpty())
        assertEquals(0, factoryCalls.get())
        assertEquals(0, DuskStorageRuntime.storeCreations)
        assertEquals(before, application.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(application.filesDir).path }.toSet())
    }

    @Test
    fun missingPluginAndDisabledDebugHaveDistinctStates() = runBlocking {
        DuskStorageRuntime.reset()
        assertEquals(LocalDataLoadState.NOT_INSTALLED, RuntimeLocalData.load { true }.state)

        DebugRuntime.reset()

        assertEquals(LocalDataLoadState.DISABLED, RuntimeLocalData.load { false }.state)
        assertEquals(0, factoryCalls.get())
    }

    @Test
    fun registeredUnopenedDatabaseStaysUnopened() = runBlocking {
        val database = openDatabase(open = false)
        DuskStorageRuntime.registerDatabase("unopened", database)

        val snapshot = RuntimeLocalData.load { true }.databases.single()

        assertEquals(LocalDataLoadState.NOT_INITIALIZED, snapshot.state)
        assertTrue(snapshot.tables.isEmpty())
        assertFalse(database.isOpen)
    }

    @Test
    fun rowsPreserveNullAndOnlyExposeBlobLength() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("INSERT INTO debug_rows VALUES (1, NULL, X'010203')")
        DuskStorageRuntime.registerDatabase("db", database)

        val table = table()

        assertEquals(LocalDataLoadState.AVAILABLE, table.state)
        assertEquals(1L, table.count)
        assertNull(table.rows.single()["name"])
        assertEquals("<BLOB 3 bytes>", table.rows.single()["payload"])
        assertNull(table.recentRows)
        assertNull(table.orderColumn)
        assertTrue(RuntimeLocalData.load { true }.databases.single().tables.none { it.name.startsWith("room_") || it.name.startsWith("sqlite_") })

        database.openHelper.writableDatabase.execSQL("INSERT INTO debug_rows VALUES (2, 'synthetic-name', NULL)")
        val populatedTable = table()
        assertEquals("synthetic-name", populatedTable.rows.single { it["id"] == "2" }["name"])
    }

    @Test
    fun platformMetadataIsExcludedBeforeReadingBusinessTables() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        database.openHelper.writableDatabase.execSQL("CREATE TABLE IF NOT EXISTS android_metadata (locale TEXT)")
        DuskStorageRuntime.registerDatabase("db", database)

        val snapshot = RuntimeLocalData.load { true }.databases.single()

        assertEquals(listOf("debug_rows"), snapshot.tables.map { it.name })
        assertTrue(probe.calls.none { it.startsWith("PRAGMA table_info(\"android_metadata\")") || it.contains("FROM \"android_metadata\"") })
        assertEquals(0L, snapshot.tables.single().count)
    }

    @Test
    fun emptyTableHasKnownZeroAndNoRecentRows() = runBlocking {
        DuskStorageRuntime.registerDatabase("db", openDatabase())

        val table = table()

        assertEquals(0L, table.count)
        assertTrue(table.rows.isEmpty())
        assertNull(table.recentRows)
        assertEquals(LocalDataLoadState.AVAILABLE, table.state)
    }

    @Test
    fun recentRowsUseDescendingColumnAndPrimaryKeyTieBreaker() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("INSERT INTO debug_rows VALUES (1, 'z', NULL), (2, 'z', NULL), (3, 'a', NULL)")
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows", "name")

        val table = table()

        assertEquals("name", table.orderColumn)
        assertEquals(listOf("2", "1", "3"), table.recentRows!!.map { it["id"] })
        assertEquals(3L, table.count)
    }

    @Test
    fun compositePrimaryKeyProvidesStableTieBreaks() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("CREATE TABLE compound (a INTEGER NOT NULL, b INTEGER NOT NULL, stamp INTEGER, PRIMARY KEY(a,b))")
        database.openHelper.writableDatabase.execSQL("INSERT INTO compound VALUES (1,1,9), (1,2,9), (2,1,9)")
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "compound", "stamp")

        val rows = table("compound").recentRows!!

        assertEquals(listOf("2:1", "1:2", "1:1"), rows.map { "${it["a"]}:${it["b"]}" })
    }

    @Test
    fun missingPrimaryKeyDoesNotPretendRowsAreRecent() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("CREATE TABLE unkeyed (stamp INTEGER)")
        database.openHelper.writableDatabase.execSQL("INSERT INTO unkeyed VALUES (9)")
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "unkeyed", "stamp")

        val table = table("unkeyed")

        assertEquals(LocalDataLoadState.UNSUPPORTED, table.state)
        assertEquals("NO_PRIMARY_KEY", table.failure?.classification)
        assertEquals(1L, table.count)
        assertNull(table.recentRows)
        assertNull(table.orderColumn)
    }

    @Test
    fun invalidOrderIsNotSqlAndDoesNotChangeData() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("INSERT INTO debug_rows VALUES (1, 'kept', NULL)")
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows", "id DESC; DROP TABLE debug_rows; --")

        val table = table()

        assertEquals(LocalDataLoadState.UNSUPPORTED, table.state)
        assertEquals("INVALID_ORDER", table.failure?.classification)
        assertEquals(1L, table.count)
        assertEquals("kept", table.rows.single()["name"])
        assertNull(table.recentRows)
    }

    @Test
    fun quotedIdentifiersAreValidatedAgainstMetadata() = runBlocking {
        val database = openDatabase()
        database.openHelper.writableDatabase.execSQL("CREATE TABLE \"odd\"\"table\" (\"odd\"\"column\" INTEGER PRIMARY KEY)")
        database.openHelper.writableDatabase.execSQL("INSERT INTO \"odd\"\"table\" VALUES (1), (2)")
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "odd\"table", "odd\"column")

        val table = table("odd\"table")

        assertEquals(listOf("2", "1"), table.recentRows!!.map { it["odd\"column"] })
    }

    @Test
    fun registrationIsMemoryOnlyAndResetClearsOrder() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        DuskStorageRuntime.registerDatabase("db", database)
        probe.calls.clear()
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows", "id")
        RuntimeLocalData.registerOrder({ true }, "missing", "debug_rows", "id")

        assertTrue(probe.calls.isEmpty())
        assertEquals("id", table().orderColumn)
        RuntimeLocalData.reset()

        assertNull(table().recentRows)
        assertNull(table().orderColumn)
    }

    @Test
    fun disabledRegistrationIsIgnored() = runBlocking {
        DuskStorageRuntime.registerDatabase("db", openDatabase())
        DebugRuntime.reset()
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows", "id")
        DuskContainer.current().isDebug = true
        DebugRuntime.install(DuskContainer.current(), DebugConfig())

        assertNull(table().recentRows)
    }

    @Test
    fun largeTableCountIsIndependentFromBoundedPreview() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        database.openHelper.writableDatabase.execSQL(
            "WITH RECURSIVE numbers(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM numbers WHERE n<2501)" +
                " INSERT INTO debug_rows SELECT n, 'synthetic', NULL FROM numbers",
        )
        DuskStorageRuntime.registerDatabase("db", database)

        val table = table()

        assertEquals(2501L, table.count)
        assertEquals(20, table.rows.size)
        assertTrue(probe.calls.filter { it.startsWith("SELECT CASE") }.all { it.endsWith("LIMIT 20") })
    }

    @Test
    fun countsRetainLongPrecision() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        probe.handler.set { sql, _ -> if (sql.startsWith("SELECT COUNT")) MatrixCursor(arrayOf("count")).apply { addRow(arrayOf(3_000_000_000L)) } else null }
        DuskStorageRuntime.registerDatabase("db", database)

        assertEquals(3_000_000_000L, table().count)
    }

    @Test
    fun longRowsAndColumnNamesAreTruncatedWithoutLosingNulls() = runBlocking {
        val database = openDatabase()
        val longKey = "k".repeat(300)
        database.openHelper.writableDatabase.execSQL("CREATE TABLE long_values (id INTEGER PRIMARY KEY, \"$longKey\" TEXT, missing TEXT, binary BLOB)")
        database.openHelper.writableDatabase.execSQL("INSERT INTO long_values VALUES (1, ?, NULL, zeroblob(2000000))", arrayOf("v".repeat(5000)))
        DuskStorageRuntime.registerDatabase("db", database)

        val table = table("long_values")
        val row = table.rows.single()

        assertEquals(LocalDataLoadState.PARTIAL, table.state)
        assertTrue(row.keys.all { it.length <= 128 })
        assertEquals(1024, row.entries.single { it.key.startsWith("kkkk") }.value!!.length)
        assertNull(row["missing"])
        assertEquals("<BLOB 2000000 bytes>", row["binary"])
    }

    @Test
    fun databaseAndTableListsAreBounded() = runBlocking {
        val database = openDatabase(open = false)
        repeat(20) { DuskStorageRuntime.registerDatabase("db-$it", database) }

        val snapshot = RuntimeLocalData.load { true }

        assertEquals(LocalDataLoadState.PARTIAL, snapshot.state)
        assertEquals(16, snapshot.databases.size)
        assertFalse(database.isOpen)
        DuskStorageRuntime.reset()
        val opened = openDatabase()
        repeat(40) { opened.openHelper.writableDatabase.execSQL("CREATE TABLE t_$it (id INTEGER PRIMARY KEY)") }
        DuskStorageRuntime.registerDatabase("db", opened)

        val tables = RuntimeLocalData.load { true }.databases.single()

        assertEquals(32, tables.tables.size)
        assertEquals(LocalDataLoadState.PARTIAL, tables.state)
    }

    @Test
    fun dataStoreEntriesRetainTypesAndBoundKeysAndValues() = runBlocking {
        val preferences = mutablePreferencesOf(
            intPreferencesKey("count") to 7,
            stringPreferencesKey("k".repeat(300)) to "v".repeat(5000),
            stringSetPreferencesKey("tags") to setOf("a", "b"),
        )
        registerStore("store", flowOf(preferences))

        val store = RuntimeLocalData.load { true }.stores.single()

        assertEquals(LocalDataLoadState.PARTIAL, store.state)
        assertEquals("7", store.entries.single { it.key == "count" }.value)
        assertEquals("Int", store.entries.single { it.key == "count" }.type)
        assertEquals("Set", store.entries.single { it.key == "tags" }.type)
        assertTrue(store.entries.all { it.key.length <= 128 && it.value!!.length <= 1024 })
    }

    @Test
    fun dataStoreListAndEntriesHaveIndependentBounds() = runBlocking {
        val preferences = mutablePreferencesOf()
        repeat(150) { preferences[intPreferencesKey("key-$it")] = it }
        repeat(20) { registerStore("store-$it", flowOf(preferences)) }

        val snapshot = RuntimeLocalData.load { true }

        assertEquals(16, snapshot.stores.size)
        assertEquals(LocalDataLoadState.PARTIAL, snapshot.state)
        assertTrue(snapshot.stores.all { it.entries.size == 100 && it.state == LocalDataLoadState.PARTIAL })
    }

    @Test
    fun emptyPreferencesAreAvailableButMissingFirstEmissionIsAnError() = runBlocking {
        registerStore("empty", flowOf(emptyPreferences()))
        registerStore("missing", emptyFlow())

        val stores = RuntimeLocalData.load { true }.stores.associateBy { it.name }

        assertEquals(LocalDataLoadState.AVAILABLE, stores.getValue("empty").state)
        assertEquals(LocalDataLoadState.ERROR, stores.getValue("missing").state)
        assertEquals("EMPTY_FLOW", stores.getValue("missing").failure?.classification)
    }

    @Test
    fun dataStoreFailureIsClassifiedWithoutLeakingExceptionText() = runBlocking {
        registerStore("bad", flow { throw IOException("sensitive-path-and-token") })

        val store = RuntimeLocalData.load { true }.stores.single()

        assertEquals(LocalDataLoadState.ERROR, store.state)
        assertEquals(LocalDataFailure("IO", true), store.failure)
        assertFalse(store.toString().contains("sensitive-path-and-token"))
    }

    @Test
    fun dataStoreTimeoutPreservesAlreadyLoadedStores() = runBlocking {
        registerStore("a-ready", flowOf(emptyPreferences()))
        val cancelled = CountDownLatch(1)
        registerStore("z-wait", flow { try { awaitCancellation() } finally { cancelled.countDown() } })
        val started = System.nanoTime()

        val snapshot = withTimeout(4_000) { RuntimeLocalData.load { true } }

        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 3_500)
        assertEquals(LocalDataLoadState.PARTIAL, snapshot.state)
        assertEquals(LocalDataLoadState.AVAILABLE, snapshot.stores.first().state)
        assertEquals(LocalDataFailure("TIMEOUT", true), snapshot.stores.last().failure)
        assertTrue(cancelled.await(1, TimeUnit.SECONDS))
    }

    @Test
    fun callerCancellationStopsDataStoreCollection() = runBlocking {
        val started = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        registerStore("wait", flow { try { started.countDown(); awaitCancellation() } finally { cancelled.countDown() } })
        val loading = async(Dispatchers.Default) { RuntimeLocalData.load { true } }
        try {
            assertTrue(withContext(Dispatchers.IO) { started.await(2, TimeUnit.SECONDS) })

            loading.cancelAndJoin()

            assertTrue(cancelled.await(1, TimeUnit.SECONDS))
            assertTrue(loading.isCancelled)
        } finally {
            loading.cancelAndJoin()
        }
    }

    @Test
    fun roomTimeoutCancelsUnderlyingQueryAndKeepsPreview() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        database.openHelper.writableDatabase.execSQL("INSERT INTO debug_rows VALUES (1, 'kept', NULL)")
        val cancelled = CountDownLatch(1)
        val exited = CountDownLatch(1)
        probe.handler.set { sql, signal ->
            if (sql.startsWith("SELECT COUNT")) {
                assertNotNull(signal)
                signal!!.setOnCancelListener { cancelled.countDown() }
                try {
                    assertTrue(cancelled.await(4, TimeUnit.SECONDS))
                    signal.throwIfCanceled()
                } finally {
                    exited.countDown()
                }
            }
            null
        }
        DuskStorageRuntime.registerDatabase("db", database)
        val started = System.nanoTime()

        val snapshot = withTimeout(4_000) { RuntimeLocalData.load { true } }

        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 3_500)
        assertEquals("TIMEOUT", snapshot.databases.single().failure?.classification)
        assertEquals("kept", snapshot.databases.single().tables.single().rows.single()["name"])
        assertNull(snapshot.databases.single().tables.single().count)
        assertTrue(cancelled.await(1, TimeUnit.SECONDS))
        assertTrue(exited.await(1, TimeUnit.SECONDS))
    }

    @Test
    fun callerCancellationCancelsRoomSignal() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        val started = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val exited = CountDownLatch(1)
        probe.handler.set { _, signal ->
            assertNotNull(signal)
            signal!!.setOnCancelListener { cancelled.countDown() }
            started.countDown()
            try {
                assertTrue(cancelled.await(4, TimeUnit.SECONDS))
                signal.throwIfCanceled()
            } finally {
                exited.countDown()
            }
            null
        }
        DuskStorageRuntime.registerDatabase("db", database)
        val loading = async(Dispatchers.Default) { RuntimeLocalData.load { true } }
        try {
            assertTrue(withContext(Dispatchers.IO) { started.await(2, TimeUnit.SECONDS) })

            loading.cancelAndJoin()

            assertTrue(cancelled.await(1, TimeUnit.SECONDS))
            assertTrue(exited.await(1, TimeUnit.SECONDS))
        } finally {
            loading.cancelAndJoin()
        }
    }

    @Test
    fun nonCooperativeDriverCannotGrowUnboundedWorkOrHoldCancelledCallers() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        val started = CountDownLatch(2)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(2)
        probe.handler.set { _, _ ->
            started.countDown()
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS))
            } finally {
                exited.countDown()
            }
            null
        }
        DuskStorageRuntime.registerDatabase("db", database)
        val first = async(Dispatchers.Default) { RuntimeLocalData.load { true } }
        val second = async(Dispatchers.Default) { RuntimeLocalData.load { true } }
        try {
            assertTrue(withContext(Dispatchers.IO) { started.await(1, TimeUnit.SECONDS) })

            val third = withTimeout(1_000) { RuntimeLocalData.load { true } }

            assertEquals("BUSY", third.databases.single().failure?.classification)
            withTimeout(1_000) { first.cancelAndJoin(); second.cancelAndJoin() }
            assertEquals(2L, exited.count)
            assertEquals(2, probe.calls.size)
        } finally {
            release.countDown()
            first.cancelAndJoin()
            second.cancelAndJoin()
            assertTrue(exited.await(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun roomTimeoutReturnsBeforeNonCooperativeDriverFinishes() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(1)
        probe.handler.set { _, _ ->
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS))
            } finally {
                exited.countDown()
            }
            null
        }
        DuskStorageRuntime.registerDatabase("db", database)
        val started = System.nanoTime()
        try {
            val snapshot = withTimeout(4_000) { RuntimeLocalData.load { true } }

            assertEquals("TIMEOUT", snapshot.databases.single().failure?.classification)
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 3_500)
            assertEquals(1L, exited.count)
        } finally {
            release.countDown()
            assertTrue(exited.await(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun invalidTableIntentNeverBecomesQueryText() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        DuskStorageRuntime.registerDatabase("db", database)
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows; DROP TABLE debug_rows", "id")
        RuntimeLocalData.registerOrder({ true }, "db", "debug_rows", "x".repeat(257))

        val table = table()

        assertEquals(LocalDataLoadState.AVAILABLE, table.state)
        assertNull(table.recentRows)
        assertTrue(probe.calls.none { it.contains("DROP TABLE") })
    }

    @Test
    fun oversizedColumnListsAreUnsupportedRatherThanUnbounded() = runBlocking {
        val database = openDatabase()
        val columns = (0..64).joinToString(", ") { "col_$it TEXT" }
        database.openHelper.writableDatabase.execSQL("CREATE TABLE wide ($columns)")
        DuskStorageRuntime.registerDatabase("db", database)

        val table = table("wide")

        assertEquals(LocalDataLoadState.UNSUPPORTED, table.state)
        assertEquals("COLUMN_LIMIT", table.failure?.classification)
        assertTrue(table.rows.isEmpty())
        assertNull(table.count)
    }

    @Test
    fun failedTableDoesNotDiscardAnotherTable() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        database.openHelper.writableDatabase.execSQL("CREATE TABLE healthy (id INTEGER PRIMARY KEY)")
        probe.handler.set { sql, _ ->
            if (sql.startsWith("PRAGMA table_info") && sql.contains("debug_rows")) throw IOException("private-message")
            null
        }
        DuskStorageRuntime.registerDatabase("db", database)

        val snapshot = RuntimeLocalData.load { true }.databases.single()

        assertEquals(LocalDataLoadState.PARTIAL, snapshot.state)
        assertEquals(LocalDataLoadState.ERROR, snapshot.tables.single { it.name == "debug_rows" }.state)
        assertEquals(0L, snapshot.tables.single { it.name == "healthy" }.count)
        assertFalse(snapshot.toString().contains("private-message"))
    }

    @Test
    fun unsupportedQueriesAreExplicitAndDoNotAffectOtherPartition() = runBlocking {
        val probe = QueryProbe()
        val database = openDatabase(probe)
        probe.handler.set { _, _ -> throw UnsupportedOperationException("sensitive-driver-message") }
        DuskStorageRuntime.registerDatabase("db", database)
        registerStore("ready", flowOf(emptyPreferences()))

        val snapshot = RuntimeLocalData.load { true }

        assertEquals(LocalDataLoadState.PARTIAL, snapshot.state)
        assertEquals(LocalDataLoadState.UNSUPPORTED, snapshot.databases.single().state)
        assertEquals(LocalDataLoadState.AVAILABLE, snapshot.stores.single().state)
        assertFalse(snapshot.toString().contains("sensitive-driver-message"))
    }

    @Test
    fun closedDatabaseIsNotReopened() = runBlocking {
        val database = openDatabase()
        DuskStorageRuntime.registerDatabase("closed", database)
        database.close()

        val snapshot = RuntimeLocalData.load { true }.databases.single()

        assertEquals(LocalDataLoadState.NOT_INITIALIZED, snapshot.state)
        assertFalse(database.isOpen)
        assertTrue(snapshot.tables.isEmpty())
    }

    @Test
    fun resetDuringLoadDiscardsValuesFromPreviousGeneration() = runBlocking {
        val entered = CountDownLatch(1)
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        registerStore("store", flow { entered.countDown(); release.await(); emit(mutablePreferencesOf(stringPreferencesKey("token") to "secret")) })
        var enabled = true
        val loading = async(Dispatchers.Default) { RuntimeLocalData.load { enabled } }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(2, TimeUnit.SECONDS) })
            enabled = false
            RuntimeLocalData.reset()
            release.complete(Unit)

            val snapshot = loading.await()

            assertEquals(LocalDataLoadState.DISABLED, snapshot.state)
            assertTrue(snapshot.stores.isEmpty())
        } finally {
            loading.cancelAndJoin()
        }
    }

    private suspend fun table(name: String = "debug_rows"): RuntimeTableSnapshot =
        RuntimeLocalData.load { true }.databases.single().tables.single { it.name == name }

    private fun installStorage() {
        StoragePlugin.install(object : DuskPluginContext {
            override val application: Application = this@RuntimeLocalDataTest.application
            override val container: DuskContainer = DuskContainer.current()
            override val source: PluginSource = PluginSource.DEFAULT
            override val isMainProcess: Boolean = true
            override fun onRollback(action: () -> Unit) = Unit
        }, StoragePlugin.createConfig().apply {
            dataStoreFactory = { _, name ->
                factoryCalls.incrementAndGet()
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = storeFlows.getValue(name)
                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                        throw AssertionError("观测不得写入数据")
                    }
                }
            }
        })
    }

    private fun registerStore(name: String, values: Flow<Preferences>) {
        storeFlows[name] = values
        DuskStorageRuntime.dataStore(application, name)
    }

    private fun openDatabase(probe: QueryProbe? = null, open: Boolean = true): DebugRoomDatabase {
        val builder = Room.inMemoryDatabaseBuilder(application, DebugRoomDatabase::class.java).allowMainThreadQueries()
        if (probe != null) builder.openHelperFactory(probe.factory())
        val database = builder.build()
        databases.add(database)
        if (open) database.openHelper.writableDatabase
        probe?.active = true
        return database
    }

    private class QueryProbe {
        val calls = CopyOnWriteArrayList<String>()
        val handler = AtomicReference<((String, CancellationSignal?) -> Cursor?)?>(null)
        @Volatile var active = false

        fun factory(): SupportSQLiteOpenHelper.Factory = object : SupportSQLiteOpenHelper.Factory {
            override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
                val factory = Class.forName("androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory")
                    .getDeclaredConstructor().newInstance() as SupportSQLiteOpenHelper.Factory
                val delegate = factory.create(configuration)
                return Proxy.newProxyInstance(SupportSQLiteOpenHelper::class.java.classLoader, arrayOf(SupportSQLiteOpenHelper::class.java)) { _, method, arguments ->
                    try {
                        val result = method.invoke(delegate, *(arguments ?: emptyArray()))
                        if (result is SupportSQLiteDatabase) wrap(result) else result
                    } catch (error: InvocationTargetException) {
                        throw error.targetException
                    }
                } as SupportSQLiteOpenHelper
            }
        }

        private fun wrap(database: SupportSQLiteDatabase): SupportSQLiteDatabase =
            Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, method, arguments ->
                val query = arguments?.firstOrNull() as? SupportSQLiteQuery
                if (active && method.name == "query" && query != null) {
                    calls.add(query.sql)
                    val cursor = handler.get()?.invoke(query.sql, arguments.getOrNull(1) as? CancellationSignal)
                    if (cursor != null) return@newProxyInstance cursor
                }
                try {
                    method.invoke(database, *(arguments ?: emptyArray()))
                } catch (error: InvocationTargetException) {
                    throw error.targetException
                }
            } as SupportSQLiteDatabase
    }
}
