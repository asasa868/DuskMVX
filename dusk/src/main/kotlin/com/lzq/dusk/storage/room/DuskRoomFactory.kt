/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:22
 * @version 2.0.0
 * @description: Room 安全工厂与 Release 守卫
 *
 * 在 `RoomDatabase.Builder` 之上统一应用默认日志模式与安全约束：
 * Release 构建禁止主线程查询与破坏性迁移；宿主可通过扩展点注入自定义
 * Builder 与 SQLiteDriver 安装器，框架不直接绑定具体驱动版本。
 */
package com.lzq.dusk.storage.room

import androidx.room.RoomDatabase

/** 日志模式，默认使用 WAL；仅暴露 Android 平台真实支持的三种模式。 */
enum class DuskJournalMode { AUTOMATIC, TRUNCATE, WAL }

/** Room 安全约束配置。 */
data class DuskRoomSafetyConfig(
    /** 是否处于调试构建。 */
    val isDebug: Boolean,
    /** 是否启用 Release 安全守卫，默认启用。 */
    val enforceReleaseSafety: Boolean = true,
    /** 宿主是否显式允许主线程查询。 */
    val allowMainThreadQueries: Boolean = false,
    /** 宿主是否启用了破坏性迁移。 */
    val fallbackToDestructiveMigration: Boolean = false,
    /** 默认日志模式。 */
    val journalMode: DuskJournalMode = DuskJournalMode.WAL,
)

/** Release 安全违规项。 */
enum class DuskRoomViolation(
    /** 面向开发者的中文说明。 */
    val message: String,
) {
    /** Release 下允许主线程查询。 */
    MAIN_THREAD_QUERIES_IN_RELEASE("Release 构建禁止开启主线程查询"),

    /** Release 下启用破坏性迁移。 */
    DESTRUCTIVE_MIGRATION_IN_RELEASE("Release 构建禁止使用破坏性迁移"),
}

/** Room 安全守卫。 */
object DuskRoomSafety {
    /** 返回当前配置下的全部违规项；Release 且启用守卫时才可能非空。 */
    fun violations(config: DuskRoomSafetyConfig): List<DuskRoomViolation> {
        if (config.isDebug || !config.enforceReleaseSafety) return emptyList()
        return buildList {
            if (config.allowMainThreadQueries) add(DuskRoomViolation.MAIN_THREAD_QUERIES_IN_RELEASE)
            if (config.fallbackToDestructiveMigration) add(DuskRoomViolation.DESTRUCTIVE_MIGRATION_IN_RELEASE)
        }
    }

    /** 校验配置，存在违规时抛出带中文说明的异常。 */
    fun requireSafe(config: DuskRoomSafetyConfig) {
        val violations = violations(config)
        check(violations.isEmpty()) {
            "Room 安全守卫拒绝当前配置：" + violations.joinToString("；") { it.message }
        }
    }
}

/** Room 构建工厂。 */
object DuskRoomFactory {
    /**
     * 应用默认日志模式与安全守卫。
     *
     * @param builder 宿主创建的 Room 构建器。
     * @param config 安全配置。
     * @param sqliteDriverInstaller 可选的 SQLiteDriver 安装器，用于 Room 2.8+ 的驱动注入。
     */
    fun <T : RoomDatabase> configure(
        builder: RoomDatabase.Builder<T>,
        config: DuskRoomSafetyConfig,
        sqliteDriverInstaller: ((RoomDatabase.Builder<*>) -> Unit)? = null,
    ): RoomDatabase.Builder<T> {
        DuskRoomSafety.requireSafe(config)
        builder.setJournalMode(config.journalMode.toRoomJournalMode())
        // 守卫通过后必须把宿主声明的行为真正落到 Builder，否则校验只是纸面约束。
        if (config.allowMainThreadQueries) builder.allowMainThreadQueries()
        if (config.fallbackToDestructiveMigration) builder.fallbackToDestructiveMigration(dropAllTables = true)
        if (sqliteDriverInstaller != null) {
            @Suppress("UNCHECKED_CAST")
            sqliteDriverInstaller(builder as RoomDatabase.Builder<*>)
        }
        return builder
    }

    /** 应用默认配置并构建数据库。 */
    fun <T : RoomDatabase> build(
        builder: RoomDatabase.Builder<T>,
        config: DuskRoomSafetyConfig,
        sqliteDriverInstaller: ((RoomDatabase.Builder<*>) -> Unit)? = null,
    ): T = configure(builder, config, sqliteDriverInstaller).build()
}

/** 把框架日志模式映射为 Room 日志模式。 */
internal fun DuskJournalMode.toRoomJournalMode(): RoomDatabase.JournalMode = when (this) {
    DuskJournalMode.AUTOMATIC -> RoomDatabase.JournalMode.AUTOMATIC
    DuskJournalMode.TRUNCATE -> RoomDatabase.JournalMode.TRUNCATE
    DuskJournalMode.WAL -> RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING
}
