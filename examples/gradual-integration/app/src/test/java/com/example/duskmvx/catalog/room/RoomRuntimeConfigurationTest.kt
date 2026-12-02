package com.example.duskmvx.catalog.room

import android.os.Looper
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 不以配置快照代替运行语义，验证线程限制、执行器和真实查询回调。 */
@RunWith(RobolectricTestRunner::class)
class RoomRuntimeConfigurationTest : RoomTestScope() {
    @Test
    fun safetyGuardDisablesMainThreadQueriesEvenInDebugTests() {
        assertSame(Looper.getMainLooper(), Looper.myLooper())
        val db = DawnDatabaseManager.get(RoomSafetyDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true, allowMainThreadQueries = true))

        val failure = assertThrows(IllegalStateException::class.java) { db.notes().all() }

        assertTrue(failure.message!!.contains("main thread"))
        background { assertEquals(emptyList<RoomCatalogNote>(), db.notes().all()) }
    }

    @Test
    fun explicitSafetyOptOutAllowsRequestedMainThreadQueries() {
        assertSame(Looper.getMainLooper(), Looper.myLooper())
        val db = DawnDatabaseManager.get(RoomSafetyDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true, allowMainThreadQueries = true,
                enforceReleaseSafety = false))

        db.notes().insertInTransaction(1, "仅测试明确允许", 1)

        assertEquals(listOf(RoomCatalogNote(1, "仅测试明确允许", 1)), db.notes().all())
    }

    @Test
    fun callbackExecutorsObserveActualDatabaseWork() {
        val created = AtomicInteger()
        val opened = AtomicInteger()
        val queryDispatches = AtomicInteger()
        val transactionDispatches = AtomicInteger()
        val queryDelegate = executor()
        val transactionDelegate = executor()
        val statements = CopyOnWriteArrayList<String>()
        val observed = CountDownLatch(1)
        val queryExecutor = Executor { task -> queryDispatches.incrementAndGet(); queryDelegate.execute(task) }
        val transactionExecutor = Executor { task ->
            transactionDispatches.incrementAndGet()
            transactionDelegate.execute(task)
        }
        val callback = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) { created.incrementAndGet() }
            override fun onOpen(db: SupportSQLiteDatabase) { opened.incrementAndGet() }
        }
        val observer = RoomDatabase.QueryCallback { sql, _ ->
            statements.add(sql)
            if (sql.contains("SELECT id, title, createdAt")) observed.countDown()
        }
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), callback = callback,
                journalMode = RoomDatabase.JournalMode.TRUNCATE,
                queryExecutor = queryExecutor, transactionExecutor = transactionExecutor,
                queryCallback = observer, queryCallbackExecutor = Executor { it.run() }))

        runBlocking(Dispatchers.IO) {
            db.notes().insert(RoomCatalogNote(1, "执行器写入", 1))
            assertEquals(listOf(RoomCatalogNote(1, "执行器写入", 1)), db.notes().all())
        }

        assertEquals(1, created.get())
        assertEquals(1, opened.get())
        assertTrue(queryDispatches.get() > 0)
        assertTrue(transactionDispatches.get() > 0)
        assertTrue(observed.await(5, TimeUnit.SECONDS))
        assertTrue(statements.any { it.contains("INSERT", ignoreCase = true) })
    }

    @Test
    fun configuredTruncateJournalModeIsApplied() {
        // 对齐安卓默认回退模式，避免模拟环境的内存日志性能配置改变被测前提。
        org.robolectric.shadows.ShadowSQLiteConnection.setDefaultJournalMode("TRUNCATE")
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), journalMode = RoomDatabase.JournalMode.TRUNCATE))

        background {
            db.openHelper.readableDatabase.query("PRAGMA journal_mode").use {
                assertTrue(it.moveToFirst())
                assertEquals("truncate", it.getString(0).lowercase())
            }
        }
    }

    @Test
    fun queryCallbackWithoutExecutorIsNotInstalled() {
        val observed = AtomicInteger()
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true,
                queryCallback = RoomDatabase.QueryCallback { _, _ -> observed.incrementAndGet() }))

        background { db.notes().all() }

        assertEquals(0, observed.get())
    }

    @Test
    fun queryCallbackExecutorWithoutCallbackIsNotUsed() {
        val dispatches = AtomicInteger()
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true,
                queryCallbackExecutor = Executor { dispatches.incrementAndGet(); it.run() }))

        background { assertEquals(emptyList<RoomCatalogNote>(), db.notes().all()) }

        assertEquals(0, dispatches.get())
    }

    @Test
    fun autoCloseRequiresBothTimeoutAndUnitAndRejectsInvalidPairs() {
        val timeoutWithoutUnit = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true, autoCloseTimeoutMs = -1L))
        val unitWithoutTimeout = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true, autoCloseTimeUnit = TimeUnit.SECONDS))
        background {
            assertEquals(2, timeoutWithoutUnit.version())
            assertEquals(2, unitWithoutTimeout.version())
        }

        val negative = assertThrows(IllegalArgumentException::class.java) {
            DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
                DatabaseConfig(uniqueName(), autoCloseTimeoutMs = -1L, autoCloseTimeUnit = TimeUnit.SECONDS))
        }
        assertEquals("autoCloseTimeout must be >= 0", negative.message)
        val memory = assertThrows(IllegalArgumentException::class.java) {
            DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
                DatabaseConfig(uniqueName(), inMemory = true,
                    autoCloseTimeoutMs = 1L, autoCloseTimeUnit = TimeUnit.SECONDS))
        }
        assertEquals("Cannot create auto-closing database for an in-memory database.", memory.message)
    }

    @Test
    fun repeatedRegistrationKeepsExplicitSafetyOverrideOperational() {
        val name = uniqueName()
        DawnRoom.register<RoomSafetyDatabase> { this.name = name; inMemory = true }
        DawnRoom.register<RoomSafetyDatabase> {
            this.name = name
            allowMainThreadQueries = true
            enforceReleaseSafety = false
        }

        val db = DawnRoom.get<RoomSafetyDatabase>(name)

        assertEquals("二次注册后显式允许的主线程查询应可执行", emptyList<RoomCatalogNote>(), db.notes().all())
    }

    @Test
    fun repeatedRegistrationKeepsQueryObserverOperational() {
        val name = uniqueName()
        val statements = CopyOnWriteArrayList<String>()
        val observed = CountDownLatch(1)
        DawnRoom.register<RoomCatalogDatabase> { this.name = name; inMemory = true }
        DawnRoom.register<RoomCatalogDatabase> {
            this.name = name
            queryCallback = RoomDatabase.QueryCallback { sql, _ ->
                statements.add(sql)
                if (sql.contains("SELECT id, title, createdAt")) observed.countDown()
            }
            queryCallbackExecutor = Executor { it.run() }
        }

        val db = DawnRoom.get<RoomCatalogDatabase>(name)
        background { assertEquals(emptyList<RoomCatalogNote>(), db.notes().all()) }

        assertTrue("二次注册后真实查询必须到达所配置观察者", observed.await(5, TimeUnit.SECONDS))
        assertTrue(statements.any { it.contains("catalog_notes") })
    }
}
