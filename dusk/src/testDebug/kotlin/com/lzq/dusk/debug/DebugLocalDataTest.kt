/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 本地缓存数据调试测试
 *
 * 覆盖 DataStore 类型映射、Room 表与行（BLOB/NULL/limit）、Release 关闭与导出脱敏。
 */
package com.lzq.dusk.debug

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugPlugin
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DebugLocalDataTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskContainer.current().application = application
        DuskStorageRuntime.reset()
        DebugRuntime.reset()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        DuskStorageRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun dataStoreEntriesExposeValuesAndTypes() = runBlocking {
        seedDataStore("debug-types") { prefs ->
            prefs[stringPreferencesKey("username")] = "alice"
            prefs[intPreferencesKey("count")] = 7
            prefs[booleanPreferencesKey("enabled")] = true
            prefs[stringSetPreferencesKey("tags")] = setOf("a", "b")
        }
        installDebug(isDebug = true)

        assertTrue(DuskDebug.dataStoreNames().contains("debug-types"))
        val entries = DuskDebug.dataStoreEntries("debug-types").associateBy { it.key }

        assertEquals("alice", entries.getValue("username").value)
        assertEquals("String", entries.getValue("username").type)
        assertEquals("7", entries.getValue("count").value)
        assertEquals("Int", entries.getValue("count").type)
        assertEquals("true", entries.getValue("enabled").value)
        assertEquals("Boolean", entries.getValue("enabled").type)
        assertEquals("Set", entries.getValue("tags").type)
        assertTrue(entries.getValue("tags").value.contains("a"))
        assertTrue(entries.getValue("tags").value.contains("b"))
    }

    @Test
    fun roomTablesAndRowsMapBlobNullAndLimit() = runBlocking {
        val database = openRoom()
        try {
            database.rows().insert(DebugRowEntity(1, "alice", byteArrayOf(1, 2, 3)))
            database.rows().insert(DebugRowEntity(2, null, null))
            database.rows().insert(DebugRowEntity(3, "carol", byteArrayOf(9)))
            DuskStorageRuntime.registerDatabase("debug-db", database)
            installDebug(isDebug = true)

            assertTrue(DuskDebug.roomDatabaseNames().contains("debug-db"))
            val tables = DuskDebug.roomTables("debug-db")
            assertTrue("业务表必须被枚举", tables.contains("debug_rows"))
            assertTrue("系统表不得出现", tables.none { it.startsWith("sqlite_") || it.startsWith("room_") })

            val rows = DuskDebug.roomRows("debug-db", "debug_rows")
            assertEquals(3, rows.size)
            val first = rows.first { it["id"] == "1" }
            assertEquals("alice", first["name"])
            assertEquals("<BLOB 3 bytes>", first["payload"])
            val second = rows.first { it["id"] == "2" }
            assertEquals("null", second["name"])
            assertEquals("null", second["payload"])

            assertEquals(2, DuskDebug.roomRows("debug-db", "debug_rows", limit = 2).size)
            assertEquals(3, DuskDebug.roomRows("debug-db", "debug_rows", limit = 0).size)
            assertEquals(3, DuskDebug.roomRows("debug-db", "debug_rows", limit = -5).size)
            assertEquals(3, DuskDebug.roomRows("debug-db", "debug_rows", limit = 10_000).size)
            assertTrue("非枚举表不得查询", DuskDebug.roomRows("debug-db", "sqlite_master").isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun closedDatabaseIsNotReopenedOrRecreated() = runBlocking {
        val dbName = "debug-closed-${System.nanoTime()}.db"
        val database = Room.databaseBuilder(application, DebugRoomDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val dbFile = application.getDatabasePath(dbName)
        try {
            database.rows().insert(DebugRowEntity(1, "alice", byteArrayOf(1)))
            DuskStorageRuntime.registerDatabase("closed-db", database)
            installDebug(isDebug = true)
            database.close()
            dbFile.delete()
            assertFalse(dbFile.exists())

            assertTrue(DuskDebug.roomTables("closed-db").isEmpty())
            assertTrue(DuskDebug.roomRows("closed-db", "debug_rows").isEmpty())
            assertFalse("已关闭数据库不得被调试读取重新打开", database.isOpen)
            assertFalse("已关闭数据库不得被调试读取重新建库", dbFile.exists())
        } finally {
            try {
                database.close()
            } catch (_: Throwable) {
                // 已关闭时忽略，保证后续清理继续执行。
            }
            dbFile.delete()
        }
    }

    @Test
    fun oversizedTextAndBlobCellsAreBounded() = runBlocking {
        val database = openRoom()
        try {
            val longText = "x".repeat(DuskStorageRuntime.DEBUG_CELL_MAX_CHARS * 5)
            database.rows().insert(DebugRowEntity(1, longText, ByteArray(200_000)))
            DuskStorageRuntime.registerDatabase("debug-db", database)
            installDebug(isDebug = true)

            val row = DuskDebug.roomRows("debug-db", "debug_rows").single()

            assertEquals("<BLOB 200000 bytes>", row["payload"])
            assertEquals(DuskStorageRuntime.DEBUG_CELL_MAX_CHARS, row["name"]?.length)
            assertTrue(row["name"].orEmpty().startsWith("xxxx"))
        } finally {
            database.close()
        }
    }

    @Test
    fun resetAndReinstallReleaseOldDefaultDataStore() = runBlocking {
        installStorage()
        val first = DuskStorageRuntime.dataStore(application, "reinstall-shared")
        first.edit { prefs -> prefs[stringPreferencesKey("token")] = "persisted-value" }

        installStorage()
        val reinstalled = DuskStorageRuntime.dataStore(application, "reinstall-shared")
        assertEquals("persisted-value", reinstalled.data.first()[stringPreferencesKey("token")])

        DuskStorageRuntime.reset()
        assertTrue("重置后登记表必须清空", DuskStorageRuntime.dataStoreSnapshot().isEmpty())
        installStorage()
        val third = DuskStorageRuntime.dataStore(application, "reinstall-shared")
        assertEquals("persisted-value", third.data.first()[stringPreferencesKey("token")])
    }

    @Test
    fun resetClearsRegisteredDatabases() {
        val database = openRoom()
        try {
            DuskStorageRuntime.registerDatabase("debug-db", database)
            installDebug(isDebug = true)
            assertTrue(DuskDebug.roomDatabaseNames().contains("debug-db"))

            DuskStorageRuntime.reset()

            assertTrue(DuskDebug.roomDatabaseNames().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun disabledDebugReturnsEmptyLocalData() = runBlocking {
        seedDataStore("debug-off") { prefs -> prefs[stringPreferencesKey("token")] = "off-secret" }
        val database = openRoom()
        try {
            database.rows().insert(DebugRowEntity(1, "hidden", null))
            DuskStorageRuntime.registerDatabase("debug-db", database)
            installDebug(isDebug = false)

            assertFalse(DuskDebug.enabled)
            assertTrue(DuskDebug.dataStoreNames().isEmpty())
            assertTrue(DuskDebug.dataStoreEntries("debug-off").isEmpty())
            assertTrue(DuskDebug.roomDatabaseNames().isEmpty())
            assertTrue(DuskDebug.roomTables("debug-db").isEmpty())
            assertTrue(DuskDebug.roomRows("debug-db", "debug_rows").isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun exportDiagnosticsKeepsOnlyNamesTablesAndCounts() = runBlocking {
        seedDataStore("debug-export") { prefs ->
            prefs[stringPreferencesKey("token")] = "raw-token-value"
            prefs[stringPreferencesKey("username")] = "alice-secret"
        }
        val database = openRoom()
        try {
            database.rows().insert(DebugRowEntity(1, "row-secret", null))
            DuskStorageRuntime.registerDatabase("debug-db", database)
            installDebug(isDebug = true)

            val text = DuskDebug.exportDiagnostics()

            assertTrue(text.contains("[本地数据]"))
            assertTrue(text.contains("debug-export"))
            assertTrue(text.contains("- debug-export | 键数=未就绪"))
            assertFalse("同步导出不得把未读取的 DataStore 误报为空库", text.contains("键数=0"))
            assertTrue(text.contains("debug-db"))
            assertTrue(text.contains("debug_rows"))
            assertFalse("DataStore 原始值不得进入导出", text.contains("raw-token-value"))
            assertFalse("DataStore 原始值不得进入导出", text.contains("alice-secret"))
            assertFalse("Room 行值不得进入导出", text.contains("row-secret"))
            assertFalse("敏感键名不应以键值对形式出现", text.contains("token="))
        } finally {
            database.close()
        }
    }

    @Test
    fun exportDiagnosticsDoesNotBlockOrHideUnreadyDataStoreAsZero() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        installStorage {
            dataStoreFactory = { _, _ ->
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow {
                        gate.await()
                        throw IOException("DataStore 不可读")
                    }

                    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                        throw IOException("DataStore 不可写")
                }
            }
        }
        DuskStorageRuntime.dataStore(application, "unready-export")
        installDebug(isDebug = true)

        val startedAt = System.nanoTime()
        val text = DuskDebug.exportDiagnostics()
        val elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000

        assertTrue("同步诊断导出不得等待 DataStore，实际耗时 ${elapsedMillis}ms", elapsedMillis < 500)
        assertTrue(text.contains("- unready-export | 键数=未就绪"))
        assertFalse("读取失败或未读取不得显示为 0", text.contains("键数=0"))
    }

    private suspend fun seedDataStore(name: String, block: (MutablePreferences) -> Unit) {
        val store = DuskStorageRuntime.dataStore(application, name)
        store.edit { prefs -> block(prefs) }
    }

    private fun openRoom(): DebugRoomDatabase =
        Room.inMemoryDatabaseBuilder(application, DebugRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun installStorage(configure: com.lzq.dusk.storage.plugin.StorageConfig.() -> Unit = {}) {
        val config = StoragePlugin.createConfig().apply(configure)
        StoragePlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@DebugLocalDataTest.application
                override val container = DuskContainer.current()
                override val source = com.lzq.dusk.core.plugin.PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            config,
        )
    }

    private fun installDebug(isDebug: Boolean) {
        DuskContainer.current().isDebug = isDebug
        DebugPlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@DebugLocalDataTest.application
                override val container: DuskContainer = DuskContainer.current()
                override val source = com.lzq.dusk.core.plugin.PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            DebugConfig(),
        )
    }
}
