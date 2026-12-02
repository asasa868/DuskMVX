package com.example.duskmvx.catalog.room

import android.app.Application
import android.os.SystemClock
import androidx.room.InvalidationTracker
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** 需要真实安卓运行器；编译成功不能替代这些文件、空闲关闭与服务通知断言。 */
@RunWith(AndroidJUnit4::class)
class RoomDeviceTest {
    private lateinit var application: Application
    private val ownedNames = mutableSetOf<String>()

    @Before
    fun initializeApplication() {
        application = ApplicationProvider.getApplicationContext()
        DawnBridge.init(application)
    }

    private fun uniqueName(): String = ("task27-room-device-" + UUID.randomUUID() + ".db")
        .also { ownedNames.add(it) }

    @After
    fun releaseOwnedDatabases() {
        DawnRoom.clear(RoomAutoCloseDatabase::class.java)
        DawnRoom.clear(RoomMigrationDatabase::class.java)
        ownedNames.forEach {
            check(it.startsWith("task27-room-device-"))
            application.deleteDatabase(it)
        }
    }

    @Test
    fun migrationPreservesRowsOnAndroidStorage() {
        val name = uniqueName()
        val legacy = Room.databaseBuilder(application, RoomLegacyDatabase::class.java, name).build()
        try {
            legacy.notes().insert(17, "设备迁移前")
            assertEquals(1, legacy.version())
        } finally {
            legacy.close()
        }
        DawnRoom.register<RoomMigrationDatabase> { this.name = name; migrations(ROOM_MIGRATION_1_2) }

        val db = DawnRoom.get<RoomMigrationDatabase>(name)

        assertEquals(2, db.version())
        assertEquals(listOf(RoomCatalogNote(17, "设备迁移前", 0)), db.notes().all())
    }

    @Test
    fun configuredTruncateJournalModeIsAppliedOnAndroidStorage() {
        val db = DawnDatabaseManager.get(RoomAutoCloseDatabase::class.java,
            DatabaseConfig(uniqueName(), journalMode = RoomDatabase.JournalMode.TRUNCATE))

        db.openHelper.readableDatabase.query("PRAGMA journal_mode").use {
            assertTrue(it.moveToFirst())
            assertEquals("truncate", it.getString(0).lowercase())
        }
    }

    @Test
    fun idleAutoCloseReopensPersistentRowsAndInvokesOpenCallbackAgain() {
        val opened = AtomicInteger()
        val db = DawnDatabaseManager.get(RoomAutoCloseDatabase::class.java,
            DatabaseConfig(uniqueName(), autoCloseTimeoutMs = 100L, autoCloseTimeUnit = TimeUnit.MILLISECONDS,
                callback = object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) { opened.incrementAndGet() }
                }))
        db.notes().insertInTransaction(1, "自动关闭后仍在", 1)
        assertEquals(listOf(RoomCatalogNote(1, "自动关闭后仍在", 1)), db.notes().all())
        val firstOpenCount = opened.get()

        SystemClock.sleep(1500)

        assertEquals(listOf(RoomCatalogNote(1, "自动关闭后仍在", 1)), db.notes().all())
        assertTrue("空闲自动关闭后应重新打开底层文件", opened.get() > firstOpenCount)
    }

    @Test
    fun multiInstanceInvalidationNotifiesAnotherIndependentInstance() {
        val name = uniqueName()
        val first = DawnDatabaseManager.get(RoomAutoCloseDatabase::class.java,
            DatabaseConfig(name, enableMultiInstanceInvalidation = true))
        val second = Room.databaseBuilder(application, RoomAutoCloseDatabase::class.java, name)
            .enableMultiInstanceInvalidation().build()
        val invalidated = CountDownLatch(1)
        val observer = object : InvalidationTracker.Observer("catalog_notes") {
            override fun onInvalidated(tables: Set<String>) {
                if ("catalog_notes" in tables) invalidated.countDown()
            }
        }
        second.invalidationTracker.addObserver(observer)
        try {
            first.notes().all()
            second.notes().all()
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            SystemClock.sleep(250)

            first.notes().insertInTransaction(1, "另一实例的写入", 1)

            assertTrue("真实失效通知服务必须将表变更交给另一实例", invalidated.await(10, TimeUnit.SECONDS))
            assertEquals(listOf(RoomCatalogNote(1, "另一实例的写入", 1)), second.notes().all())
        } finally {
            second.invalidationTracker.removeObserver(observer)
            second.close()
        }
    }
}
