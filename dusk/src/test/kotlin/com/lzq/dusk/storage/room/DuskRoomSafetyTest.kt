/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:08
 * @version 2.0.0
 * @description: Room 安全守卫测试
 *
 * 验证 Release 主线程查询与破坏性迁移一律被拒、调试构建放行，
 * 并确认默认日志模式映射到 WAL。
 */
package com.lzq.dusk.storage.room

import androidx.room.RoomDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskRoomSafetyTest {
    @Test
    fun releaseRejectsMainThreadQueries() {
        val config = DuskRoomSafetyConfig(isDebug = false, allowMainThreadQueries = true)

        val violations = DuskRoomSafety.violations(config)

        assertEquals(listOf(DuskRoomViolation.MAIN_THREAD_QUERIES_IN_RELEASE), violations)
        val error = assertThrows(IllegalStateException::class.java) { DuskRoomSafety.requireSafe(config) }
        assertEquals(
            "dusk_error_room_release_builds_cannot_enable_main_thread_queries",
            DuskRoomViolation.MAIN_THREAD_QUERIES_IN_RELEASE.message,
        )
        assertEquals("dusk_error_room_safety_guard_rejected_configuration", error.message)
    }

    @Test
    fun releaseRejectsDestructiveMigration() {
        val config = DuskRoomSafetyConfig(isDebug = false, fallbackToDestructiveMigration = true)

        assertEquals(
            listOf(DuskRoomViolation.DESTRUCTIVE_MIGRATION_IN_RELEASE),
            DuskRoomSafety.violations(config),
        )
    }

    @Test
    fun debugBuildAllowsBothConveniences() {
        val config = DuskRoomSafetyConfig(
            isDebug = true,
            allowMainThreadQueries = true,
            fallbackToDestructiveMigration = true,
        )

        assertTrue(DuskRoomSafety.violations(config).isEmpty())
        DuskRoomSafety.requireSafe(config)
    }

    @Test
    fun disablingGuardAllowsReleaseConveniences() {
        val config = DuskRoomSafetyConfig(
            isDebug = false,
            enforceReleaseSafety = false,
            allowMainThreadQueries = true,
            fallbackToDestructiveMigration = true,
        )

        assertTrue(DuskRoomSafety.violations(config).isEmpty())
    }

    @Test
    fun defaultJournalModeIsWriteAheadLogging() {
        assertEquals(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING, DuskJournalMode.WAL.toRoomJournalMode())
        assertEquals(RoomDatabase.JournalMode.AUTOMATIC, DuskJournalMode.AUTOMATIC.toRoomJournalMode())
        assertEquals(RoomDatabase.JournalMode.TRUNCATE, DuskJournalMode.TRUNCATE.toRoomJournalMode())
    }
}
