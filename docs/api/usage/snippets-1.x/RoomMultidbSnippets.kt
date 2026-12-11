/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: Room 多库示例
 *
 * 演示多数据库配置、合并与预热入口。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lzq.dawn.room.BaseDao
import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import com.lzq.dawn.room.DawnRoomDatabase
import com.lzq.dawn.util.encrypt.EncryptUtils
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: Room 多库注册、迁移冻结、进阶配置与加密边界的可编译代码片段
 */

// region snippet:room.multidb.entity-dao
@Entity
data class SnippetNote(
    @PrimaryKey val id: Int,
    val title: String,
    val cipherNote: String = "",
)

@Dao
interface SnippetNoteDao : BaseDao<SnippetNote> {
    @Query("SELECT * FROM SnippetNote ORDER BY id")
    suspend fun queryAll(): List<SnippetNote>
}

@Database(entities = [SnippetNote::class], version = 1, exportSchema = false)
abstract class SnippetNoteDatabase : DawnRoomDatabase() {
    abstract fun noteDao(): SnippetNoteDao
}
// endregion snippet:room.multidb.entity-dao

// region snippet:room.multidb.register-and-use
/** 注册同名类的多个隔离实例（磁盘库与内存库共存），并演示事务与状态查询。 */
suspend fun registerAndOperateMultiDb(): String {
    val m1To2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE SnippetNote ADD COLUMN cipherNote TEXT NOT NULL DEFAULT ''")
        }
    }

    DawnRoom.register<SnippetNoteDatabase> {
        name = "snippet_primary.db"
        inMemory = true
        migrations(m1To2)
        journalMode = RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING
        enforceReleaseSafety = true
        callback = object : RoomDatabase.Callback() {}
    }
    DawnRoom.register<SnippetNoteDatabase> {
        name = "snippet_guest.db"
        inMemory = true
    }

    try {
        // 多实例场景必须显式传入 name 获取，不能使用无参 get()
        val primary = DawnRoom.get<SnippetNoteDatabase>("snippet_primary.db")
        val guest = DawnRoom.get<SnippetNoteDatabase>("snippet_guest.db")

        primary.noteDao().insert(SnippetNote(1, "主实例笔记"))
        primary.noteDao().insertAll(listOf(SnippetNote(2, "批量插入")))
        primary.noteDao().update(SnippetNote(1, "已更新笔记"))
        primary.noteDao().delete(SnippetNote(2, "批量插入"))

        primary.inTransaction<SnippetNoteDatabase> { db ->
            check(db.version() >= 1)
        }
        val status: DawnRoom.DawnRoomStatus = DawnRoom.status(SnippetNoteDatabase::class.java, "snippet_primary.db")
        guest.clear()
        return "库=${status.name}, 版本=${status.version}, 迁移数=${status.migrationsCount}, 已初始化=${status.initialized}"
    } finally {
        DawnRoom.clear(SnippetNoteDatabase::class.java, "snippet_guest.db")
        DawnRoom.clear(SnippetNoteDatabase::class.java)
    }
}
// endregion snippet:room.multidb.register-and-use

// region snippet:room.multidb.advanced-config
/** 进阶调优配置：查询回调与自动关闭时间均需成对设置。 */
fun buildAdvancedRoomConfig(): DatabaseConfig {
    val ioExecutor = Executors.newSingleThreadExecutor()
    val builder = DawnRoom.run {
        val b = com.lzq.dawn.room.DawnRoomBuilder()
        b.name = "snippet_tuned.db"
        b.inMemory = true
        b.queryExecutor = ioExecutor
        b.transactionExecutor = ioExecutor
        b.enableMultiInstanceInvalidation = true
        b.autoCloseTimeoutMs = 30_000L
        b.autoCloseTimeUnit = TimeUnit.MILLISECONDS
        b.queryCallback = RoomDatabase.QueryCallback { sqlQuery, _ -> check(sqlQuery.isNotBlank()) }
        b.queryCallbackExecutor = ioExecutor
        b.toConfig()
    }
    return builder
}

fun directManagerExample(config: DatabaseConfig) {
    // 也可直接通过 DawnDatabaseManager 管理（单实例预热可直接用 DawnRoom.prewarm）
    DawnDatabaseManager.registerMigrations(SnippetNoteDatabase::class.java)
    val db = DawnDatabaseManager.get(SnippetNoteDatabase::class.java, config)
    check(db.version() >= 1)
    DawnDatabaseManager.clear(SnippetNoteDatabase::class.java)
}
// endregion snippet:room.multidb.advanced-config

// region snippet:room.multidb.failure-boundaries
/** 失败边界：多实例无参歧义异常、安全守卫覆盖开关与列级加密替代方案。 */
fun verifyRoomBoundaries(aesKey16Bytes: ByteArray): Boolean {
    DawnRoom.register<SnippetNoteDatabase> { name = "db_a"; inMemory = true }
    DawnRoom.register<SnippetNoteDatabase> {
        name = "db_b"
        inMemory = true
        // enforceReleaseSafety 默认为 true 会无条件关闭以下两项；仅显式 false 时放行
        enforceReleaseSafety = false
        allowMainThreadQueries = true
        destructiveMigration = true
    }

    return try {
        val ambiguousThrown = try {
            DawnRoom.get<SnippetNoteDatabase>()
            false
        } catch (_: IllegalStateException) {
            true
        }
        check(ambiguousThrown) { "多库场景调用无参 get() 必须抛出 IllegalStateException" }

        // DawnRoom 无 openHelperFactory 注入点；需要加密时在应用层做敏感列加密（此处展示 AES/ECB/PKCS5Padding 工具调用）
        val plain = "敏感正文".toByteArray(Charsets.UTF_8)
        val cipherHex = EncryptUtils.encryptAES2HexString(plain, aesKey16Bytes, "AES/ECB/PKCS5Padding", null)
        val restored = EncryptUtils.decryptHexStringAES(cipherHex, aesKey16Bytes, "AES/ECB/PKCS5Padding", null)
        String(restored ?: ByteArray(0), Charsets.UTF_8) == "敏感正文"
    } finally {
        DawnRoom.clear(SnippetNoteDatabase::class.java)
    }
}
// endregion snippet:room.multidb.failure-boundaries
