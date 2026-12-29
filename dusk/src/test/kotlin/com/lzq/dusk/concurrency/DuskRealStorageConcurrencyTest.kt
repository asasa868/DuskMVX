/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 20:10
 * @version 2.12.0
 * @description: 真实 DataStore 文件、Room 数据库与 Tink 加密存储并发测试
 */
package com.lzq.dusk.concurrency

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import com.lzq.dusk.storage.room.DuskJournalMode
import com.lzq.dusk.storage.room.DuskRoomFactory
import com.lzq.dusk.storage.room.DuskRoomSafetyConfig
import com.lzq.dusk.support.runConcurrently
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Entity(tableName = "concurrency_items")
data class ConcurrencyItem(
    @PrimaryKey val id: Int,
    val value: String,
)

@Dao
interface ConcurrencyItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ConcurrencyItem)

    @Query("SELECT * FROM concurrency_items ORDER BY id")
    suspend fun all(): List<ConcurrencyItem>

    @Query("SELECT COUNT(*) FROM concurrency_items")
    suspend fun count(): Int
}

@Database(entities = [ConcurrencyItem::class], version = 1, exportSchema = false)
abstract class ConcurrencyItemDatabase : RoomDatabase() {
    abstract fun items(): ConcurrencyItemDao
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskRealStorageConcurrencyTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        runBlocking {
            DuskStorageRuntime.reset()
            DuskStorageRuntime.awaitPendingClosures()
            DuskContainer.reset()
        }
    }

    @Test
    fun preferenceDataStoreFileSurvivesConcurrentWritesAndCloseReopenBarrier() {
        val file = File(application.filesDir, "concurrent-${UUID.randomUUID()}.preferences_pb")
        val writers = 6
        val iterations = 40
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = PreferenceDataStoreFactory.create(scope = firstScope) { file }
        try {
            runConcurrently(writers, timeoutSeconds = 20) { thread ->
                runBlocking(Dispatchers.IO) {
                    val key = stringPreferencesKey("counter-$thread")
                    repeat(iterations) {
                        first.edit { preferences ->
                            val next = (preferences[key]?.toIntOrNull() ?: 0) + 1
                            preferences[key] = next.toString()
                        }
                        assertNotNull(first.data.first()[key])
                    }
                }
            }

            runBlocking(Dispatchers.IO) {
                val snapshot = first.data.first()
                repeat(writers) { thread ->
                    assertEquals(iterations.toString(), snapshot[stringPreferencesKey("counter-$thread")])
                }
                firstScope.coroutineContext[Job]!!.cancelAndJoin()
            }
            assertTrue("真实 DataStore 文件必须落盘", file.isFile)

            val reopenedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val reopened = PreferenceDataStoreFactory.create(scope = reopenedScope) { file }
            try {
                val snapshot = runBlocking(Dispatchers.IO) { reopened.data.first() }
                repeat(writers) { thread ->
                    assertEquals(iterations.toString(), snapshot[stringPreferencesKey("counter-$thread")])
                }
            } finally {
                runBlocking(Dispatchers.IO) {
                    reopenedScope.coroutineContext[Job]!!.cancelAndJoin()
                }
            }
        } finally {
            firstScope.cancel()
        }
    }

    @Test
    fun defaultStorageConcurrentReopenWaitsForCloseBarrier() {
        runBlocking(Dispatchers.IO) {
            StoragePlugin.install(context(), StoragePlugin.createConfig())
            val name = "reopen-${UUID.randomUUID()}"
            val token = stringPreferencesKey("token")
            val first = DuskStorageRuntime.dataStore(application, name)
            first.edit { preferences -> preferences[token] = "persisted" }

            DuskStorageRuntime.reset()
            StoragePlugin.install(context(), StoragePlugin.createConfig())

            val stores = runConcurrently(8, timeoutSeconds = 20) {
                DuskStorageRuntime.dataStore(application, name)
            }
            val reopened = stores.first()
            assertTrue("并发重开必须复用同一关闭屏障包装", stores.all { it === reopened })

            runConcurrently(8, timeoutSeconds = 20) { thread ->
                runBlocking(Dispatchers.IO) {
                    assertEquals("persisted", reopened.data.first()[token])
                    reopened.edit { preferences ->
                        preferences[stringPreferencesKey("thread-$thread")] = "value-$thread"
                    }
                }
            }

            val snapshot = reopened.data.first()
            assertEquals("persisted", snapshot[token])
            repeat(8) { thread ->
                assertEquals("value-$thread", snapshot[stringPreferencesKey("thread-$thread")])
            }
            DuskStorageRuntime.awaitPendingClosures()
        }
    }

    @Test
    fun roomFactoryConcurrentWritesAndReopenPreserveCommittedRows() {
        val name = "concurrent-room-${UUID.randomUUID()}.db"
        val database = openRoomDatabase(name)
        try {
            runConcurrently(6, timeoutSeconds = 30) { thread ->
                runBlocking(Dispatchers.IO) {
                    repeat(20) { index ->
                        val id = thread * 100 + index
                        database.items().upsert(ConcurrencyItem(id, "value-$thread-$index"))
                        assertTrue(database.items().count() in 1..120)
                    }
                }
            }
            val rows = runBlocking(Dispatchers.IO) { database.items().all() }
            assertEquals(120, rows.size)
        } finally {
            database.close()
        }

        val reopened = openRoomDatabase(name)
        try {
            val rows = runBlocking(Dispatchers.IO) { reopened.items().all() }
            assertEquals(120, rows.size)
            assertEquals("value-5-19", rows.first { it.id == 519 }.value)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun roomFactoryOpensQueriesAndClosesIndependentDatabasesConcurrently() {
        val names = (0 until 4).map { thread ->
            "independent-room-${UUID.randomUUID()}-$thread.db"
        }
        names.forEach { name ->
            application.getDatabasePath(name).apply {
                parentFile?.mkdirs()
                createNewFile()
            }
        }

        runConcurrently(names.size, timeoutSeconds = 30) { thread ->
            val database = openRoomDatabase(
                name = names[thread],
                journalMode = DuskJournalMode.TRUNCATE,
            )
            try {
                runBlocking(Dispatchers.IO) {
                    database.items().upsert(ConcurrencyItem(thread, "open-$thread"))
                    assertEquals(1, database.items().count())
                    assertEquals("open-$thread", database.items().all().single().value)
                }
            } finally {
                database.close()
            }
        }
    }

    @Test
    fun encryptedStoreConcurrentMemoryAndFileWritesRemainDecryptable() {
        val keyset = DuskTink.generateTestKeysetHandle()
        val memoryDelegate = MemoryKeyValueStore()
        val memoryStore = EncryptedKeyValueStore(memoryDelegate, keyset)

        runConcurrently(8, timeoutSeconds = 20) { thread ->
            runBlocking {
                repeat(20) { index ->
                    val key = "memory-$thread-$index"
                    val value = "secret-memory-$thread-$index"
                    memoryStore.write(key, value)
                    assertEquals(value, memoryStore.read(key))
                }
            }
        }
        assertFalse(
            "内存底层不得保存明文",
            memoryDelegate.snapshot.value.values.any { it.contains("secret-memory-") },
        )

        val file = File(application.filesDir, "encrypted-${UUID.randomUUID()}.preferences_pb")
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val encrypted = EncryptedKeyValueStore(
            DataStoreKeyValueStore(PreferenceDataStoreFactory.create(scope = firstScope) { file }),
            keyset,
        )
        try {
            runConcurrently(8, timeoutSeconds = 20) { thread ->
                runBlocking(Dispatchers.IO) {
                    repeat(20) { index ->
                        val key = "file-$thread-$index"
                        val value = "secret-file-$thread-$index"
                        encrypted.write(key, value)
                        assertEquals(value, encrypted.read(key))
                    }
                }
            }
            runBlocking(Dispatchers.IO) {
                firstScope.coroutineContext[Job]!!.cancelAndJoin()
            }
            assertTrue("加密数据必须持久化到真实文件", file.isFile)
            val raw = file.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse("加密文件不得包含明文值", raw.contains("secret-file-"))

            val reopenedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val reopened = EncryptedKeyValueStore(
                DataStoreKeyValueStore(PreferenceDataStoreFactory.create(scope = reopenedScope) { file }),
                keyset,
            )
            try {
                runBlocking(Dispatchers.IO) {
                    repeat(8) { thread ->
                        repeat(20) { index ->
                            val key = "file-$thread-$index"
                            assertEquals(
                                "secret-file-$thread-$index",
                                reopened.read(key),
                            )
                        }
                    }
                }
            } finally {
                runBlocking(Dispatchers.IO) {
                    reopenedScope.coroutineContext[Job]!!.cancelAndJoin()
                }
            }
        } finally {
            firstScope.cancel()
        }
    }

    private fun openRoomDatabase(
        name: String,
        journalMode: DuskJournalMode = DuskJournalMode.WAL,
    ): ConcurrencyItemDatabase =
        DuskRoomFactory.build(
            builder = Room.databaseBuilder(application, ConcurrencyItemDatabase::class.java, name),
            config = DuskRoomSafetyConfig(isDebug = true, journalMode = journalMode),
        )

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@DuskRealStorageConcurrencyTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }
}
