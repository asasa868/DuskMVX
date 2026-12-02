package com.example.duskmvx.catalog.room

import androidx.room.RoomDatabase
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnRoom
import com.lzq.dawn.room.DawnRoomBuilder
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** 逐项消费公开配置、构建器属性及数据类合成方法，不用反射代替调用。 */
@RunWith(RobolectricTestRunner::class)
class RoomConfigurationTest : RoomTestScope() {
    @Test
    fun builderDefaultsRequirePersistentNameAndKeepSafetyEnabled() {
        val builder = DawnRoomBuilder()
        val config = builder.toConfig()

        assertEquals("", builder.name)
        assertFalse(builder.allowMainThreadQueries)
        assertFalse(builder.inMemory)
        assertFalse(builder.destructiveMigration)
        assertTrue(builder.migrations.isEmpty())
        assertNull(builder.callback)
        assertNull(builder.journalMode)
        assertNull(builder.queryExecutor)
        assertNull(builder.transactionExecutor)
        assertFalse(builder.enableMultiInstanceInvalidation)
        assertNull(builder.autoCloseTimeoutMs)
        assertNull(builder.autoCloseTimeUnit)
        assertTrue(builder.enforceReleaseSafety)
        assertNull(builder.queryCallback)
        assertNull(builder.queryCallbackExecutor)
        assertEquals(DatabaseConfig(name = ""), config)
        assertThrows(IllegalArgumentException::class.java) {
            DawnRoom.manager.get(RoomCatalogDatabase::class.java, config)
        }
    }

    @Test
    fun builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration() {
        val query = executor()
        val transaction = executor()
        val observerExecutor = Executor { it.run() }
        val callback = object : RoomDatabase.Callback() {}
        val observer = RoomDatabase.QueryCallback { _, _ -> }
        val builder = DawnRoomBuilder().apply {
            name = "配置快照"
            allowMainThreadQueries = true
            inMemory = true
            destructiveMigration = true
            migrations(ROOM_MIGRATION_1_2, ROOM_MIGRATION_1_2)
            this.callback = callback
            journalMode = RoomDatabase.JournalMode.TRUNCATE
            queryExecutor = query
            transactionExecutor = transaction
            enableMultiInstanceInvalidation = true
            autoCloseTimeoutMs = 11L
            autoCloseTimeUnit = TimeUnit.SECONDS
            enforceReleaseSafety = false
            queryCallback = observer
            queryCallbackExecutor = observerExecutor
        }

        val config = builder.toConfig()

        assertEquals("配置快照", builder.name)
        assertTrue(builder.allowMainThreadQueries)
        assertTrue(builder.inMemory)
        assertTrue(builder.destructiveMigration)
        assertEquals(listOf(ROOM_MIGRATION_1_2), builder.migrations.toList())
        assertSame(callback, builder.callback)
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, builder.journalMode)
        assertSame(query, builder.queryExecutor)
        assertSame(transaction, builder.transactionExecutor)
        assertTrue(builder.enableMultiInstanceInvalidation)
        assertEquals(11L, builder.autoCloseTimeoutMs)
        assertEquals(TimeUnit.SECONDS, builder.autoCloseTimeUnit)
        assertFalse(builder.enforceReleaseSafety)
        assertSame(observer, builder.queryCallback)
        assertSame(observerExecutor, builder.queryCallbackExecutor)

        assertEquals("配置快照", config.name)
        assertTrue(config.allowMainThreadQueries)
        assertTrue(config.inMemory)
        assertTrue(config.destructiveMigration)
        assertEquals(listOf(ROOM_MIGRATION_1_2), config.migrations)
        assertSame(callback, config.callback)
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, config.journalMode)
        assertSame(query, config.queryExecutor)
        assertSame(transaction, config.transactionExecutor)
        assertTrue(config.enableMultiInstanceInvalidation)
        assertEquals(11L, config.autoCloseTimeoutMs)
        assertEquals(TimeUnit.SECONDS, config.autoCloseTimeUnit)
        assertFalse(config.enforceReleaseSafety)
        assertSame(observer, config.queryCallback)
        assertSame(observerExecutor, config.queryCallbackExecutor)
    }

    @Test
    fun databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields() {
        val callback = object : RoomDatabase.Callback() {}
        val query = executor()
        val transaction = executor()
        val observer = RoomDatabase.QueryCallback { _, _ -> }
        val observerExecutor = Executor { it.run() }
        val config = DatabaseConfig(
            "完整配置", true, true, true, listOf(ROOM_MIGRATION_1_2), callback,
            RoomDatabase.JournalMode.TRUNCATE, query, transaction, true, 13L,
            TimeUnit.SECONDS, false, observer, observerExecutor,
        )

        assertEquals("完整配置", config.component1())
        assertTrue(config.component2())
        assertTrue(config.component3())
        assertTrue(config.component4())
        assertEquals(listOf(ROOM_MIGRATION_1_2), config.component5())
        assertSame(callback, config.component6())
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, config.component7())
        assertSame(query, config.component8())
        assertSame(transaction, config.component9())
        assertTrue(config.component10())
        assertEquals(13L, config.component11())
        assertEquals(TimeUnit.SECONDS, config.component12())
        assertFalse(config.component13())
        assertSame(observer, config.component14())
        assertSame(observerExecutor, config.component15())

        val duplicate = config.copy(
            name = "完整配置", allowMainThreadQueries = true, inMemory = true,
            destructiveMigration = true, migrations = listOf(ROOM_MIGRATION_1_2),
            callback = callback, journalMode = RoomDatabase.JournalMode.TRUNCATE,
            queryExecutor = query, transactionExecutor = transaction,
            enableMultiInstanceInvalidation = true, autoCloseTimeoutMs = 13L,
            autoCloseTimeUnit = TimeUnit.SECONDS, enforceReleaseSafety = false,
            queryCallback = observer, queryCallbackExecutor = observerExecutor,
        )
        assertTrue(config.equals(duplicate))
        assertEquals(config.hashCode(), duplicate.hashCode())
        assertFalse(config.equals(null))
        assertFalse(config.equals(config.copy(name = "其他库")))
        val expectedText = "DatabaseConfig(name=完整配置, allowMainThreadQueries=true, " +
            "inMemory=true, destructiveMigration=true, migrations=[$ROOM_MIGRATION_1_2], " +
            "callback=$callback, journalMode=TRUNCATE, queryExecutor=$query, " +
            "transactionExecutor=$transaction, enableMultiInstanceInvalidation=true, " +
            "autoCloseTimeoutMs=13, autoCloseTimeUnit=SECONDS, enforceReleaseSafety=false, " +
            "queryCallback=$observer, queryCallbackExecutor=$observerExecutor)"
        assertEquals(expectedText, config.toString())
    }

    @Test
    fun statusConstructorComponentsCopyEqualityAndTextPreserveAllFields() {
        val status = DawnRoom.DawnRoomStatus("状态快照", true, 1, RoomDatabase.JournalMode.TRUNCATE, 2)

        assertEquals("状态快照", status.component1())
        assertTrue(status.component2())
        assertEquals(1, status.component3())
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, status.component4())
        assertEquals(2, status.component5())
        assertEquals("状态快照", status.name)
        assertTrue(status.initialized)
        assertEquals(1, status.migrationsCount)
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, status.journalMode)
        assertEquals(2, status.version)
        val duplicate = status.copy("状态快照", true, 1, RoomDatabase.JournalMode.TRUNCATE, 2)
        assertTrue(status.equals(duplicate))
        assertEquals(status.hashCode(), duplicate.hashCode())
        assertFalse(status.equals(null))
        assertFalse(status.equals(status.copy(version = 3)))
        assertEquals("DawnRoomStatus(name=状态快照, initialized=true, migrationsCount=1, journalMode=TRUNCATE, version=2)", status.toString())
    }

    @Test
    fun mergeWithNoPreviousRegistrationReusesCompleteConfiguration() {
        val config = DatabaseConfig("原配置", enforceReleaseSafety = false)

        assertSame(config, DawnRoom.merge(null, config))
    }

    @Test
    fun mergeCombinesExistingFieldsAndUsesLatestNonNullValues() {
        val query = executor()
        val transaction = executor()
        val firstCallback = object : RoomDatabase.Callback() {}
        val secondCallback = object : RoomDatabase.Callback() {}
        val first = DatabaseConfig("原名称", allowMainThreadQueries = true, inMemory = true,
            migrations = listOf(ROOM_MIGRATION_1_2), callback = firstCallback,
            journalMode = RoomDatabase.JournalMode.TRUNCATE, queryExecutor = query,
            autoCloseTimeoutMs = 4L, autoCloseTimeUnit = TimeUnit.SECONDS)
        val second = DatabaseConfig("", destructiveMigration = true,
            migrations = listOf(ROOM_MIGRATION_1_2), callback = secondCallback,
            transactionExecutor = transaction, enableMultiInstanceInvalidation = true)

        val merged = DawnRoom.merge(first, second)

        assertEquals("原名称", merged.name)
        assertTrue(merged.allowMainThreadQueries)
        assertTrue(merged.inMemory)
        assertTrue(merged.destructiveMigration)
        assertEquals(listOf(ROOM_MIGRATION_1_2), merged.migrations)
        assertSame(secondCallback, merged.callback)
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, merged.journalMode)
        assertSame(query, merged.queryExecutor)
        assertSame(transaction, merged.transactionExecutor)
        assertTrue(merged.enableMultiInstanceInvalidation)
        assertEquals(4L, merged.autoCloseTimeoutMs)
        assertEquals(TimeUnit.SECONDS, merged.autoCloseTimeUnit)
    }

    @Test
    fun mergePreservesExplicitReleaseSafetyOverride() {
        val previous = DatabaseConfig("同名")
        val next = DatabaseConfig("同名", enforceReleaseSafety = false)

        val merged = DawnRoom.merge(previous, next)

        assertFalse("显式关闭安全守卫的配置在合并后应保留", merged.enforceReleaseSafety)
    }

    @Test
    fun mergePreservesLatestQueryCallback() {
        val previous = DatabaseConfig("同名")
        val observer = RoomDatabase.QueryCallback { _, _ -> }
        val next = DatabaseConfig("同名", queryCallback = observer)

        val merged = DawnRoom.merge(previous, next)

        assertSame("合并后应保留查询观察者", observer, merged.queryCallback)
    }

    @Test
    fun mergePreservesLatestQueryCallbackExecutor() {
        val previous = DatabaseConfig("同名")
        val observerExecutor = Executor { it.run() }
        val next = DatabaseConfig("同名", queryCallbackExecutor = observerExecutor)

        val merged = DawnRoom.merge(previous, next)

        assertSame("合并后应保留查询观察执行器", observerExecutor, merged.queryCallbackExecutor)
    }
}
