/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 示例本地数据库的打开、登记与示例数据
 *
 * 打开时统一走 `DuskStorageRuntime.configureRoom`，由框架应用默认日志模式与
 * Release 安全守卫；登记后调试面板才能枚举表与行。
 */
package com.example.duskmvx.wanandroid.data

import android.content.Context
import androidx.room.Room
import com.example.duskmvx.wanandroid.BuildConfig
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.storage.plugin.DuskStorageRuntime

/** 示例本地数据库入口。 */
object WanDemoLocalData {
    /** 登记到调试面板的数据库名称。 */
    const val DATABASE_NAME: String = "wanandroid"

    /** 数据库文件名。 */
    const val DATABASE_FILE: String = "wanandroid-demo.db"

    /** 阅读笔记表名，与 [WanDemoDatabase] 中的实体声明一致。 */
    const val READING_NOTES_TABLE: String = "reading_notes"

    /** 阅读笔记最近行排序列，对应 Room 实体 `savedAt` 字段的默认列名。 */
    const val READING_NOTES_ORDER_COLUMN: String = "savedAt"

    private val initialNotes = listOf(
        ReadingNote(title = "Compose 重组与稳定性", url = "https://wanandroid.com/blog/show/1", savedAt = 1_766_000_000_000L),
        ReadingNote(title = "协程结构化并发实践", url = "https://wanandroid.com/blog/show/2", savedAt = 1_766_000_100_000L),
        ReadingNote(title = "Room 与 Flow 的分页查询", url = "https://wanandroid.com/blog/show/3", savedAt = 1_766_000_200_000L),
    )

    /**
     * 打开示例数据库。
     *
     * 构建器在 `build()` 之前交给框架配置，确保 Release 构建不会放开主线程查询或破坏性迁移。
     */
    fun open(context: Context): WanDemoDatabase {
        val builder = Room.databaseBuilder(
            context.applicationContext,
            WanDemoDatabase::class.java,
            DATABASE_FILE,
        )
        DuskStorageRuntime.configureRoom(builder, isDebug = BuildConfig.DEBUG)
        return builder.build()
    }

    /** 把已打开的数据库登记到存储运行时，调试面板与运行观测据此展示表与行。 */
    fun register(database: WanDemoDatabase) {
        DuskStorageRuntime.registerDatabase(DATABASE_NAME, database)
        // 运行观测的本地数据区按保存时间倒序展示最近行；列不存在或调试关闭时框架自行忽略。
        DuskDebug.registerRoomPreviewOrder(DATABASE_NAME, READING_NOTES_TABLE, READING_NOTES_ORDER_COLUMN)
    }

    /** 仅在空库时写入示例行，重复调用不会产生重复数据。 */
    suspend fun seed(database: WanDemoDatabase) {
        if (database.readingNotes().count() > 0) return
        database.readingNotes().insertAll(initialNotes)
    }

    /** 追加一条示例行并返回最新条数，供设置页演示面板实时变化。 */
    suspend fun append(database: WanDemoDatabase): Int {
        val next = database.readingNotes().count() + 1
        database.readingNotes().insert(
            ReadingNote(
                title = "示例笔记 $next",
                url = "https://wanandroid.com/blog/show/$next",
                savedAt = System.currentTimeMillis(),
            ),
        )
        return database.readingNotes().count()
    }
}
