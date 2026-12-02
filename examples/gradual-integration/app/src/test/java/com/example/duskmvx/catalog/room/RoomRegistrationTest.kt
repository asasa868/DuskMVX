package com.example.duskmvx.catalog.room

import androidx.room.Room
import androidx.room.RoomDatabase
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicReference

/** 验证注册顺序、默认名、命名隔离、缓存复用、预热和关闭的实际行为。 */
@RunWith(RobolectricTestRunner::class)
class RoomRegistrationTest : RoomTestScope() {
    @Test
    fun generatedImplementationFactoryConstructsUsablePublicDatabaseAndDao() {
        val constructed = AtomicReference<RoomCatalogDatabase>()
        val db = Room.inMemoryDatabaseBuilder<RoomCatalogDatabase>(application,
            factory = { RoomCatalogDatabase_Impl().also { constructed.set(it) } }).build()
        try {
            assertSame(constructed.get(), db)
            assertFalse(db.isOpen)
            assertSame(db.notes(), db.notes())
            background {
                db.notes().insertInTransaction(1, "直接生成实现", 1)
                assertEquals(2, db.version())
                assertEquals(listOf(RoomCatalogNote(1, "直接生成实现", 1)), db.notes().all())
            }
        } finally {
            db.close()
        }
        assertFalse(db.isOpen)
    }

    @Test
    fun facadeRequiresRegistrationBeforeBothGetOverloadsAndStatus() {
        val name = uniqueName()

        val unnamed = assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>() }
        val named = assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>(name) }
        assertThrows(IllegalStateException::class.java) { DawnRoom.status(RoomCatalogDatabase::class.java, name) }

        assertTrue(unnamed.message!!.contains("Room not registered"))
        assertTrue(named.message!!.contains(name))
        assertSame(DawnDatabaseManager, DawnRoom.manager)
    }

    @Test
    fun defaultEmptyNameWorksOnlyForExplicitInMemoryRegistration() {
        DawnRoom.register<RoomCatalogDatabase> { inMemory = true }

        val db = DawnRoom.get<RoomCatalogDatabase>()

        assertSame(db, DawnRoom.get<RoomCatalogDatabase>(""))
        assertTrue(DawnRoom.configs.containsKey(RoomCatalogDatabase::class.java to ""))
        assertTrue(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to ""))
        background { assertEquals(2, db.version()) }
    }

    @Test
    fun namedDatabasesReuseSameKeyAndKeepDifferentNamesIsolated() {
        val firstName = uniqueName()
        val secondName = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> { name = firstName; inMemory = true }
        DawnRoom.register<RoomCatalogDatabase> { name = secondName; inMemory = true }

        val first = DawnRoom.get<RoomCatalogDatabase>(firstName)
        val second = DawnRoom.get<RoomCatalogDatabase>(secondName)

        assertSame(first, DawnRoom.get<RoomCatalogDatabase>(firstName))
        assertNotSame(first, second)
        val failure = assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>() }
        assertTrue(failure.message!!.contains("Multiple names registered"))
        background {
            first.notes().insertInTransaction(1, "只在第一库", 1)
            assertEquals(emptyList<RoomCatalogNote>(), second.notes().all())
            assertEquals(listOf(RoomCatalogNote(1, "只在第一库", 1)), first.notes().all())
        }
    }

    @Test
    fun initializedRegistrationIsIgnoredAndNamedClearLeavesOtherNameAlive() {
        val firstName = uniqueName()
        val secondName = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> { name = firstName; inMemory = true }
        DawnRoom.register<RoomCatalogDatabase> { name = secondName; inMemory = true }
        val first = DawnRoom.get<RoomCatalogDatabase>(firstName)
        val second = DawnRoom.get<RoomCatalogDatabase>(secondName)
        val original = DawnRoom.configs.getValue(RoomCatalogDatabase::class.java to firstName)
        background { first.version(); second.version() }

        DawnRoom.register<RoomCatalogDatabase> {
            name = firstName
            destructiveMigration = true
            migrations(ROOM_MIGRATION_1_2)
        }
        assertSame(original, DawnRoom.configs.getValue(RoomCatalogDatabase::class.java to firstName))
        DawnRoom.clear(RoomCatalogDatabase::class.java, firstName)

        assertFalse(first.isOpen)
        assertTrue(second.isOpen)
        assertFalse(DawnRoom.configs.containsKey(RoomCatalogDatabase::class.java to firstName))
        assertFalse(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to firstName))
        assertSame(second, DawnRoom.get<RoomCatalogDatabase>(secondName))
        assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>(firstName) }
        DawnRoom.clear(RoomCatalogDatabase::class.java)
        assertFalse(second.isOpen)
        assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>() }
    }

    @Test
    fun prewarmBuildsInstanceButOpeningAndStatusHaveSeparateEffects() {
        val name = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> {
            this.name = name
            inMemory = true
            journalMode = RoomDatabase.JournalMode.TRUNCATE
            migrations(ROOM_MIGRATION_1_2)
        }

        DawnRoom.prewarm<RoomCatalogDatabase>()
        val db = DawnRoom.get<RoomCatalogDatabase>()

        assertFalse("预热只构建实例，不保证已经打开数据库文件", db.isOpen)
        val status = background { DawnRoom.status(RoomCatalogDatabase::class.java, name) }
        assertEquals(name, status.name)
        assertTrue(status.initialized)
        assertEquals(1, status.migrationsCount)
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, status.journalMode)
        assertEquals(2, status.version)
        assertTrue(db.isOpen)
    }

    @Test
    fun statusBeforeGetOpensDatabaseButReportsFacadeInitializationSnapshot() {
        val name = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> { this.name = name; inMemory = true }

        val before = background { DawnRoom.status(RoomCatalogDatabase::class.java, name) }

        assertFalse(before.initialized)
        assertFalse(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to name))
        assertEquals(2, before.version)
        val db = DawnRoom.get<RoomCatalogDatabase>(name)
        assertTrue(db.isOpen)
        assertTrue(background { DawnRoom.status(RoomCatalogDatabase::class.java, name) }.initialized)
    }

    @Test
    fun managerSimpleAndFullGetReusePersistentDataAfterNamedClose() {
        val name = uniqueName()
        val first = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, name)
        val changedConfig = DatabaseConfig(name, inMemory = true, allowMainThreadQueries = true,
            enforceReleaseSafety = false)
        assertSame(first, DawnDatabaseManager.get(RoomCatalogDatabase::class.java, changedConfig))
        background { first.notes().insertInTransaction(1, "持久数据", 1) }

        DawnDatabaseManager.clear(RoomCatalogDatabase::class.java, name)
        assertFalse(first.isOpen)
        val reopened = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, name)

        assertNotSame(first, reopened)
        background { assertEquals(listOf(RoomCatalogNote(1, "持久数据", 1)), reopened.notes().all()) }
        DawnDatabaseManager.clear(RoomCatalogDatabase::class.java)
        assertFalse(reopened.isOpen)
    }
}
