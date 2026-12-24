/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.11.0
 * @description: Room 演示库与调试面板可见性测试
 *
 * 用 Robolectric 在 JVM 内走真实的 `WanDemoLocalData.open` 路径，验证登记后
 * 「本地数据」能枚举表、读取前 100 行及其最近行排序列，并覆盖示例数据幂等与追加行为。
 */
package com.example.duskmvx.wanandroid

import android.app.Application
import com.example.duskmvx.wanandroid.data.WanDemoDatabase
import com.example.duskmvx.wanandroid.data.WanDemoLocalData
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WanDemoLocalDataTest {
    private lateinit var application: Application
    private var database: WanDemoDatabase? = null

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        DuskMVX.initialize(application) { install(CorePlugin) { debug = true } }
        application.deleteDatabase(WanDemoLocalData.DATABASE_FILE)
    }

    @After
    fun tearDown() {
        database?.close()
        application.deleteDatabase(WanDemoLocalData.DATABASE_FILE)
        DuskContainer.reset()
        DuskStorageRuntime.reset()
    }

    @Test
    fun registeredDatabaseShowsTablesAndRowsInDebugPanel() = runBlocking {
        val opened = openAndRegister()
        WanDemoLocalData.seed(opened)
        WanDemoLocalData.seed(opened)

        assertTrue("Debug 构建必须启用调试能力", DuskDebug.enabled)
        assertTrue(DuskDebug.roomDatabaseNames().contains(WanDemoLocalData.DATABASE_NAME))
        val tables = DuskDebug.roomTables(WanDemoLocalData.DATABASE_NAME)
        assertTrue("业务表必须被枚举", tables.contains("reading_notes"))
        assertTrue("系统表不得出现", tables.none { it.startsWith("sqlite_") || it.startsWith("room_") })

        val rows = DuskDebug.roomRows(WanDemoLocalData.DATABASE_NAME, "reading_notes")
        assertEquals("示例数据必须幂等，重复启动不重复写入", 3, rows.size)
        assertEquals("Compose 重组与稳定性", rows.first()["title"])
        assertTrue(
            "运行观测最近行排序必须指向真实列名",
            rows.first().containsKey(WanDemoLocalData.READING_NOTES_ORDER_COLUMN),
        )
    }

    @Test
    fun appendAddsRowVisibleInPanel() = runBlocking {
        val opened = openAndRegister()
        WanDemoLocalData.seed(opened)

        val count = WanDemoLocalData.append(opened)

        assertEquals(4, count)
        assertEquals(4, DuskDebug.roomRows(WanDemoLocalData.DATABASE_NAME, "reading_notes").size)
        assertEquals(1, DuskDebug.roomRows(WanDemoLocalData.DATABASE_NAME, "reading_notes", limit = 1).size)
    }

    @Test
    fun releaseModeHidesRegisteredLocalData() = runBlocking {
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        DuskMVX.initialize(application) { install(CorePlugin) { debug = false } }
        val opened = openAndRegister()
        WanDemoLocalData.seed(opened)

        assertFalse(DuskDebug.enabled)
        assertTrue(DuskDebug.roomDatabaseNames().isEmpty())
        assertTrue(DuskDebug.roomTables(WanDemoLocalData.DATABASE_NAME).isEmpty())
        assertTrue(DuskDebug.roomRows(WanDemoLocalData.DATABASE_NAME, "reading_notes").isEmpty())
    }

    private fun openAndRegister(): WanDemoDatabase =
        WanDemoLocalData.open(application).also {
            database = it
            WanDemoLocalData.register(it)
        }
}
