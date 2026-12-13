/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 示例 Room 数据库
 *
 * 只用于演示 2.4 的本地数据调试面板：启动时登记数据库并写入几条阅读笔记，
 * 调试面板的「本地数据」分区据此展示表结构与前 100 行。
 */
package com.example.duskmvx.wanandroid.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/**
 * 阅读笔记实体。
 *
 * @param id 自增主键。
 * @param title 笔记标题。
 * @param url 关联文章地址。
 * @param savedAt 保存时间戳（毫秒）。
 */
@Entity(tableName = "reading_notes")
data class ReadingNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val savedAt: Long,
)

/** 阅读笔记访问对象，全部为挂起查询，避免主线程访问数据库。 */
@Dao
interface ReadingNoteDao {
    /** 当前笔记条数。 */
    @Query("SELECT COUNT(*) FROM reading_notes")
    suspend fun count(): Int

    /** 按主键顺序返回全部笔记。 */
    @Query("SELECT * FROM reading_notes ORDER BY id")
    suspend fun all(): List<ReadingNote>

    /** 插入一条笔记。 */
    @Insert
    suspend fun insert(note: ReadingNote)

    /** 批量插入笔记。 */
    @Insert
    suspend fun insertAll(notes: List<ReadingNote>)
}

/** 示例本地数据库；`exportSchema = false`，示例不维护 schema 历史。 */
@Database(entities = [ReadingNote::class], version = 1, exportSchema = false)
abstract class WanDemoDatabase : RoomDatabase() {
    /** 阅读笔记访问对象。 */
    abstract fun readingNotes(): ReadingNoteDao
}
