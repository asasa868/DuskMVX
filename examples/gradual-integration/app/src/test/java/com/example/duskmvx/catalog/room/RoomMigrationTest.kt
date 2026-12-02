package com.example.duskmvx.catalog.room

import androidx.room.Room
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 使用真实第一版数据库文件验证迁移数据、缺失路径与类型级冻结边界。 */
@RunWith(RobolectricTestRunner::class)
class RoomMigrationTest : RoomTestScope() {
    @Test
    fun facadeMigrationFromOneToTwoPreservesExistingRowsAndAddsDefaultColumn() {
        val name = uniqueName()
        seedVersionOne(name, 7, "必须保留")
        DawnRoom.register<RoomMigrationDatabase> {
            this.name = name
            migrations(ROOM_MIGRATION_1_2, ROOM_MIGRATION_1_2)
        }

        val db = DawnRoom.get<RoomMigrationDatabase>(name)

        background {
            assertEquals(2, db.version())
            assertEquals(listOf(RoomCatalogNote(7, "必须保留", 0)), db.notes().all())
        }
        assertEquals(1, DawnRoom.configs.getValue(RoomMigrationDatabase::class.java to name).migrations.size)
        DawnRoom.clear(RoomMigrationDatabase::class.java, name)
        assertFalse(db.isOpen)
        DawnRoom.register<RoomMigrationDatabase> { this.name = name; migrations(ROOM_MIGRATION_1_2) }
        val reopened = DawnRoom.get<RoomMigrationDatabase>(name)
        background { assertEquals(listOf(RoomCatalogNote(7, "必须保留", 0)), reopened.notes().all()) }
    }

    @Test
    fun managerRegisteredMigrationsAreAppliedBeforeFirstConstruction() {
        val name = uniqueName()
        seedVersionOne(name)
        DawnDatabaseManager.registerMigrations(RoomMigrationDatabase::class.java,
            ROOM_MIGRATION_1_2, ROOM_MIGRATION_1_2)

        val db = DawnDatabaseManager.get(RoomMigrationDatabase::class.java, name)

        background {
            assertEquals(2, db.version())
            assertEquals(listOf(RoomCatalogNote(7, "迁移前", 0)), db.notes().all())
        }
    }

    @Test
    fun firstBuildFreezesClassMigrationsAndNamedClearDoesNotThawClass() {
        val firstName = uniqueName()
        val oldName = uniqueName()
        seedVersionOne(oldName)
        val first = DawnDatabaseManager.get(RoomFrozenDatabase::class.java,
            DatabaseConfig(firstName, inMemory = true))
        assertFalse(first.isOpen)
        DawnDatabaseManager.registerMigrations(RoomFrozenDatabase::class.java, ROOM_MIGRATION_1_2)
        DawnDatabaseManager.clear(RoomFrozenDatabase::class.java, firstName)

        val withoutMigration = DawnDatabaseManager.get(RoomFrozenDatabase::class.java, oldName)
        val failure = background {
            assertThrows(IllegalStateException::class.java) { withoutMigration.version() }
        }

        assertTrue("实际迁移异常：" + failure.stackTraceToString(),
            failure.message!!.startsWith("A migration from 1 to 2 was required but not found."))
        DawnDatabaseManager.clear(RoomFrozenDatabase::class.java)
        DawnDatabaseManager.registerMigrations(RoomFrozenDatabase::class.java, ROOM_MIGRATION_1_2)
        val afterClassClear = DawnDatabaseManager.get(RoomFrozenDatabase::class.java, oldName)
        background {
            assertEquals(2, afterClassClear.version())
            assertEquals(listOf(RoomCatalogNote(7, "迁移前", 0)), afterClassClear.notes().all())
        }
    }

    @Test
    fun perNameConfigMigrationsRemainUsableAfterManagerRegistrationFreezes() {
        val first = DawnDatabaseManager.get(RoomFrozenDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))
        val secondName = uniqueName()
        seedVersionOne(secondName)
        assertFalse(first.isOpen)

        DawnRoom.register<RoomFrozenDatabase> { name = secondName; migrations(ROOM_MIGRATION_1_2) }
        val second = DawnRoom.get<RoomFrozenDatabase>(secondName)

        background {
            assertEquals(2, second.version())
            assertEquals(listOf(RoomCatalogNote(7, "迁移前", 0)), second.notes().all())
        }
    }

    @Test
    fun releaseSafetyRejectsMissingMigrationAndLeavesOldDataUntouched() {
        val name = uniqueName()
        seedVersionOne(name, 9, "安全策略必须保留")
        val db = DawnDatabaseManager.get(RoomSafetyDatabase::class.java,
            DatabaseConfig(name, destructiveMigration = true, enforceReleaseSafety = true))

        val failure = background { assertThrows(IllegalStateException::class.java) { db.version() } }

        assertTrue("实际迁移异常：" + failure.stackTraceToString(),
            failure.message!!.startsWith("A migration from 1 to 2 was required but not found."))
        DawnDatabaseManager.clear(RoomSafetyDatabase::class.java)
        background {
            val legacy = Room.databaseBuilder(application, RoomLegacyDatabase::class.java, name).build()
            try {
                assertEquals(1, legacy.version())
                legacy.openHelper.readableDatabase.query("SELECT id, title FROM catalog_notes").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(9L, it.getLong(0))
                    assertEquals("安全策略必须保留", it.getString(1))
                    assertFalse(it.moveToNext())
                }
            } finally {
                legacy.close()
            }
        }
    }

    @Test
    fun explicitUnsafeDestructiveFallbackRecreatesOnlyRoomTables() {
        val name = uniqueName()
        seedVersionOne(name)
        background {
            application.openOrCreateDatabase(name, 0, null).use {
                it.execSQL("CREATE TABLE external_state(value TEXT NOT NULL)")
                it.execSQL("INSERT INTO external_state(value) VALUES ('keep')")
            }
        }
        val db = DawnDatabaseManager.get(RoomSafetyDatabase::class.java,
            DatabaseConfig(name, destructiveMigration = true, enforceReleaseSafety = false))

        background {
            assertEquals(2, db.version())
            assertEquals(emptyList<RoomCatalogNote>(), db.notes().all())
            db.openHelper.readableDatabase.query("SELECT value FROM external_state").use {
                assertTrue(it.moveToFirst())
                assertEquals("keep", it.getString(0))
                assertFalse(it.moveToNext())
            }
        }
    }
}
