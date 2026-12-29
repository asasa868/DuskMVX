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

import androidx.annotation.AnyThread
import androidx.room.RoomDatabase
import com.lzq.dusk.core.i18n.DuskErrorText

/** 日志模式，默认使用 WAL；仅暴露 Android 平台真实支持的三种模式。 */
enum class DuskJournalMode { AUTOMATIC, TRUNCATE, WAL }

/** Room 安全约束配置；构造后不可变，可跨线程读取。 */
@AnyThread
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
    private val messageKey: String,
) {
    /** Release 下允许主线程查询。 */
    MAIN_THREAD_QUERIES_IN_RELEASE("dusk_error_room_release_builds_cannot_enable_main_thread_queries"),

    /** Release 下启用破坏性迁移。 */
    DESTRUCTIVE_MIGRATION_IN_RELEASE("dusk_error_room_release_builds_cannot_use_destructive_migration");

    /** 面向开发者的当前语言说明。 */
    val message: String
        get() = DuskErrorText.resolveKey(messageKey)
}

/** Room 安全守卫；只读配置，可跨线程调用。 */
@AnyThread
object DuskRoomSafety {
    /** 返回当前配置下的全部违规项；Release 且启用守卫时才可能非空。 */
    fun violations(config: DuskRoomSafetyConfig): List<DuskRoomViolation> {
        if (config.isDebug || !config.enforceReleaseSafety) return emptyList()
        return buildList {
            if (config.allowMainThreadQueries) add(DuskRoomViolation.MAIN_THREAD_QUERIES_IN_RELEASE)
            if (config.fallbackToDestructiveMigration) add(DuskRoomViolation.DESTRUCTIVE_MIGRATION_IN_RELEASE)
        }
    }

    /** 校验配置，存在违规时抛出带当前语言说明的异常。 */
    fun requireSafe(config: DuskRoomSafetyConfig) {
        val violations = violations(config)
        check(violations.isEmpty()) {
            DuskErrorText.resolveKey(
                "dusk_error_room_safety_guard_rejected_configuration",
                violations.joinToString("；") { it.message },
            )
        }
    }
}

/**
 * Room 构建工厂。
 *
 * 进程边界：这里只应用日志模式、安全守卫与 SQLiteDriver，不改变 Room 的单进程访问模型，
 * 也不会自动启用跨进程失效通知。宿主若让多个进程访问同一数据库，必须自行指定唯一写入方、
 * 配置适用的多实例失效策略，或通过 IPC 把访问路由到同一进程。
 * 线程边界：工厂对象无状态，可在任意线程调用；但 `RoomDatabase.Builder` 不是线程安全对象，
 * [configure] 与 [build] 必须由持有该 Builder 的单一线程串行调用，[configure] 返回的同一 Builder
 * 也不得跨线程并发修改。
 */
@AnyThread
object DuskRoomFactory {
    /**
     * 应用默认日志模式与安全守卫。
     *
     * 调用方必须独占 [builder]，不可与其他线程并发修改。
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

    /** 应用默认配置并构建数据库；调用方必须独占 [builder]，不可与其他线程并发修改。 */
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
