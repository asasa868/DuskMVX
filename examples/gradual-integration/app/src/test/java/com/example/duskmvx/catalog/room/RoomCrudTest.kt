package com.example.duskmvx.catalog.room

import android.database.sqlite.SQLiteConstraintException
import com.lzq.dawn.room.BaseDao
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 对处理器真实生成的数据访问对象执行增删改、空批次与冲突断言。 */
@RunWith(RobolectricTestRunner::class)
class RoomCrudTest : RoomTestScope() {
    @Test
    fun inheritedCrudSupportsSingleVarargListAndEmptyInputs() = runBlocking(Dispatchers.IO) {
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))
        val dao: BaseDao<RoomCatalogNote> = db.notes()
        val first = RoomCatalogNote(1, "第一条", 11)
        val second = RoomCatalogNote(2, "第二条", 22)
        val third = RoomCatalogNote(3, "第三条", 33)
        val fourth = RoomCatalogNote(4, "第四条", 44)

        dao.insert()
        dao.insertAll(emptyList())
        dao.update()
        dao.delete()
        assertEquals(emptyList<RoomCatalogNote>(), db.notes().all())

        dao.insert(first)
        dao.insert(second, third)
        dao.insertAll(listOf(fourth))
        assertEquals(listOf(first, second, third, fourth), db.notes().all())
        dao.update(first.copy(title = "已改单条"))
        dao.update(second.copy(title = "已改批量"), third.copy(title = "已改批量"))
        assertEquals(listOf("已改单条", "已改批量", "已改批量", "第四条"),
            db.notes().all().map { it.title })
        dao.update(RoomCatalogNote(999, "不存在"))
        assertEquals(4, db.notes().all().size)
        dao.delete(first)
        dao.delete(second, third)
        dao.delete(RoomCatalogNote(999, "不存在"))
        assertEquals(listOf(fourth), db.notes().all())
    }

    @Test
    fun duplicatePrimaryKeyAbortsWholeInsertBatch() = runBlocking(Dispatchers.IO) {
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))
        val dao: BaseDao<RoomCatalogNote> = db.notes()
        val original = RoomCatalogNote(1, "保留原行")
        dao.insert(original)

        try {
            dao.insert(RoomCatalogNote(2, "同批新行"), RoomCatalogNote(1, "冲突行"))
            fail("重复主键必须中止批量插入")
        } catch (_: SQLiteConstraintException) {
            assertEquals(listOf(original), db.notes().all())
        }
    }

    @Test
    fun repositoryConsumesPublishedBaseDaoAndNamedInitializer() = runBlocking(Dispatchers.IO) {
        val name = uniqueName()
        val db = RoomCatalog.open(application, name)
        val repository = RoomCatalogRepository(db)
        val first = RoomCatalogNote(1, "接入已有应用")
        val second = RoomCatalogNote(2, "批量接入")

        repository.save(first, listOf(second))
        repository.update(first.copy(title = "已更新"))
        repository.delete(second)

        assertEquals(listOf(first.copy(title = "已更新")), db.notes().all())
        RoomCatalog.close(name)
        assertFalse(db.isOpen)
        assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>(name) }
        val reopened = RoomCatalog.open(application, name)
        assertEquals(listOf(first.copy(title = "已更新")), reopened.notes().all())
    }

    @Test
    fun transactionCommitsAllWritesAndClearKeepsDatabaseOpen() {
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))

        background {
            db.inTransaction<RoomCatalogDatabase> {
                it.notes().insertInTransaction(1, "事务一", 10)
                it.notes().insertInTransaction(2, "事务二", 20)
            }
            assertEquals(listOf(RoomCatalogNote(1, "事务一", 10), RoomCatalogNote(2, "事务二", 20)),
                db.notes().all())
            assertEquals(2, db.version())
            db.clear()
            assertEquals(emptyList<RoomCatalogNote>(), db.notes().all())
            assertEquals(2, db.version())
            assertTrue(db.isOpen)
        }
    }

    @Test
    fun transactionExceptionRollsBackOnlyUncommittedRows() {
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))

        background {
            db.notes().insertInTransaction(1, "事务前", 1)
            val failure = assertThrows(IllegalStateException::class.java) {
                db.inTransaction<RoomCatalogDatabase> {
                    it.notes().insertInTransaction(2, "必须回滚", 2)
                    throw IllegalStateException("模拟业务失败")
                }
            }
            assertEquals("模拟业务失败", failure.message)
            assertEquals(listOf(RoomCatalogNote(1, "事务前", 1)), db.notes().all())
        }
    }

    @Test
    fun transactionRejectsWrongDatabaseTypeBeforeEnteringBlock() {
        val db = DawnDatabaseManager.get(RoomCatalogDatabase::class.java,
            DatabaseConfig(uniqueName(), inMemory = true))
        var entered = false

        background {
            assertThrows(ClassCastException::class.java) {
                db.inTransaction<RoomFrozenDatabase> { entered = true }
            }
            assertFalse(entered)
            assertEquals(emptyList<RoomCatalogNote>(), db.notes().all())
        }
    }
}
