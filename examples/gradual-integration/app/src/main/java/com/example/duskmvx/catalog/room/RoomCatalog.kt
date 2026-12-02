package com.example.duskmvx.catalog.room

import android.app.Application
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.room.BaseDao
import com.lzq.dawn.room.DawnRoom
import com.lzq.dawn.room.DawnRoomDatabase

/** 当前版本的笔记；新增列有数据库默认值，便于旧数据无损迁移。 */
@Entity(tableName = "catalog_notes")
data class RoomCatalogNote(
    @PrimaryKey val id: Long,
    val title: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0,
)

/** 旧版本的笔记，仅供迁移种子库使用。 */
@Entity(tableName = "catalog_notes")
data class RoomLegacyNote(@PrimaryKey val id: Long, val title: String)

/** 继承公开增删改接口；同步查询和事务内写入须在工作线程执行。 */
@Dao
interface RoomCatalogDao : BaseDao<RoomCatalogNote> {
    /** 按主键读取全部数据，用于断言内容与顺序。 */
    @Query("SELECT id, title, createdAt FROM catalog_notes ORDER BY id")
    fun all(): List<RoomCatalogNote>

    /** 事务代码块不能挂起，因此提供事务内部使用的同步写入。 */
    @Query("INSERT INTO catalog_notes(id, title, createdAt) VALUES (:id, :title, :createdAt)")
    fun insertInTransaction(id: Long, title: String, createdAt: Long)
}

/** 旧版种子库的数据访问接口。 */
@Dao
interface RoomLegacyDao {
    /** 在工作线程写入迁移前的数据。 */
    @Query("INSERT INTO catalog_notes(id, title) VALUES (:id, :title)")
    fun insert(id: Long, title: String)
}

/** 普通业务库；公开抽象类型使运行时能找到处理器生成的实现。 */
@Database(entities = [RoomCatalogNote::class], version = 2, exportSchema = false)
abstract class RoomCatalogDatabase : DawnRoomDatabase() {
    /** 返回处理器实现的数据访问对象。 */
    abstract fun notes(): RoomCatalogDao
}

/** 迁移回归使用独立类型，避免其他测试的类型级迁移冻结干扰。 */
@Database(entities = [RoomCatalogNote::class], version = 2, exportSchema = false)
abstract class RoomMigrationDatabase : DawnRoomDatabase() {
    /** 返回迁移后的数据访问对象。 */
    abstract fun notes(): RoomCatalogDao
}

/** 迁移冻结回归使用独立类型。 */
@Database(entities = [RoomCatalogNote::class], version = 2, exportSchema = false)
abstract class RoomFrozenDatabase : DawnRoomDatabase() {
    /** 返回冻结行为回归的数据访问对象。 */
    abstract fun notes(): RoomCatalogDao
}

/** 安全守卫与破坏性迁移回归使用独立类型。 */
@Database(entities = [RoomCatalogNote::class], version = 2, exportSchema = false)
abstract class RoomSafetyDatabase : DawnRoomDatabase() {
    /** 返回安全策略回归的数据访问对象。 */
    abstract fun notes(): RoomCatalogDao
}

/** 自动关闭和失效通知设备回归使用独立类型。 */
@Database(entities = [RoomCatalogNote::class], version = 2, exportSchema = false)
abstract class RoomAutoCloseDatabase : DawnRoomDatabase() {
    /** 返回设备条件回归的数据访问对象。 */
    abstract fun notes(): RoomCatalogDao
}

/** 真实旧版本库；写入后必须先关闭，再由新版类型打开同一文件。 */
@Database(entities = [RoomLegacyNote::class], version = 1, exportSchema = false)
abstract class RoomLegacyDatabase : DawnRoomDatabase() {
    /** 返回旧版本种子库的数据访问对象。 */
    abstract fun notes(): RoomLegacyDao
}

/** 从第一版升到第二版，仅增加默认值为零的时间列，不删除旧行。 */
val ROOM_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE catalog_notes ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
    }
}

/** 可移植到已有应用的数据仓库；调用者管理数据库关闭和协程作用域。 */
class RoomCatalogRepository(private val database: RoomCatalogDatabase) {
    /** 写入单条与批量笔记；主键重复时公开接口的默认策略会中止写入。 */
    suspend fun save(first: RoomCatalogNote, remaining: List<RoomCatalogNote>) {
        val dao: BaseDao<RoomCatalogNote> = database.notes()
        dao.insert(first)
        dao.insertAll(remaining)
    }

    /** 修改指定行；不存在的主键不会隐式插入。 */
    suspend fun update(vararg notes: RoomCatalogNote) {
        val dao: BaseDao<RoomCatalogNote> = database.notes()
        dao.update(*notes)
    }

    /** 按主键删除指定行。 */
    suspend fun delete(vararg notes: RoomCatalogNote) {
        val dao: BaseDao<RoomCatalogNote> = database.notes()
        dao.delete(*notes)
    }
}

/** 已有应用的显式初始化入口，不要求改用框架的应用基类。 */
object RoomCatalog {
    /** 初始化应用上下文并注册命名库；必须在首次取库前提供完整迁移。 */
    fun open(application: Application, databaseName: String): RoomCatalogDatabase {
        require(databaseName.isNotBlank()) { "持久化数据库必须使用非空名称" }
        DawnBridge.init(application)
        DawnRoom.register<RoomCatalogDatabase> {
            name = databaseName
            migrations(ROOM_MIGRATION_1_2)
        }
        return DawnRoom.get(databaseName)
    }

    /** 释放本入口管理的指定库；关闭不会删除文件中的持久化数据。 */
    fun close(databaseName: String) {
        DawnRoom.clear(RoomCatalogDatabase::class.java, databaseName)
    }
}
