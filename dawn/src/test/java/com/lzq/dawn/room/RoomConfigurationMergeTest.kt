package com.lzq.dawn.room

import androidx.room.RoomDatabase
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executor

/** 重复注册必须保留最新配置及未被替换的查询观察器。 */
class RoomConfigurationMergeTest {
    @Test fun latestSafetyFlagCanDisableAndRestoreTheGuard() {
        val first = DatabaseConfig("示例")
        val unsafe = DawnRoom.merge(first, first.copy(enforceReleaseSafety = false))

        assertFalse(unsafe.enforceReleaseSafety)
        assertTrue(DawnRoom.merge(unsafe, first).enforceReleaseSafety)
        assertSame(first, DawnRoom.merge(null, first))
    }

    @Test fun latestNonNullObserverAndExecutorReplaceThePreviousPair() {
        val old = callback()
        val latest = callback()
        val oldExecutor = Executor { it.run() }
        val latestExecutor = Executor { it.run() }
        val first = DatabaseConfig("示例", queryCallback = old, queryCallbackExecutor = oldExecutor)

        val result = DawnRoom.merge(first, first.copy(queryCallback = latest, queryCallbackExecutor = latestExecutor))

        assertSame(latest, result.queryCallback)
        assertSame(latestExecutor, result.queryCallbackExecutor)
    }

    @Test fun omittedObserverConfigurationKeepsTheRegisteredPair() {
        val callback = callback()
        val executor = Executor { it.run() }
        val first = DatabaseConfig("示例", queryCallback = callback, queryCallbackExecutor = executor)

        val result = DawnRoom.merge(first, DatabaseConfig("示例"))

        assertSame(callback, result.queryCallback)
        assertSame(executor, result.queryCallbackExecutor)
    }

    private fun callback() = object : RoomDatabase.QueryCallback {
        override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) = Unit
    }
}
