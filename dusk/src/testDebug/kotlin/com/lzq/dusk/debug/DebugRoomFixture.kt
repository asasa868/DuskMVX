/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试本地数据用例的 Room 夹具
 *
 * 仅测试源使用的内存数据库，覆盖普通列、NULL 与 BLOB 的展示映射。
 */
package com.lzq.dusk.debug

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/** 调试行实体。 */
@Entity(tableName = "debug_rows")
internal data class DebugRowEntity(
    @PrimaryKey val id: Long,
    val name: String?,
    val payload: ByteArray?,
)

/** 调试行访问对象。 */
@Dao
internal interface DebugRowDao {
    @Insert
    suspend fun insert(row: DebugRowEntity)

    @Query("SELECT COUNT(*) FROM debug_rows")
    suspend fun count(): Int
}

/** 调试内存数据库。 */
@Database(entities = [DebugRowEntity::class], version = 1, exportSchema = false)
internal abstract class DebugRoomDatabase : RoomDatabase() {
    abstract fun rows(): DebugRowDao
}
