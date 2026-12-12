/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: Room 构建参数落地测试
 *
 * 安全守卫之外，宿主声明的「允许主线程查询」「破坏性迁移」「自动关闭超时」必须真正写进
 * `RoomDatabase.Builder`，而不是只做参数校验。Room 没有读取配置的公开接口，
 * 这里用反射读取 Builder 的私有字段，字段名与 Room 2.8.5 绑定。
 */
package com.lzq.dusk.storage.room

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskRoomBuilderConfigTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskStorageRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun mainThreadQueriesAndDestructiveMigrationReachBuilder() {
        val builder = newBuilder()

        DuskRoomFactory.configure(
            builder,
            DuskRoomSafetyConfig(
                isDebug = true,
                allowMainThreadQueries = true,
                fallbackToDestructiveMigration = true,
            ),
        )

        assertEquals(true, privateField(builder, "allowMainThreadQueries"))
        assertEquals("破坏性迁移必须关闭迁移要求", false, privateField(builder, "requireMigration"))
    }

    @Test
    fun defaultConfigKeepsBuilderDefaults() {
        val builder = newBuilder()

        DuskRoomFactory.configure(builder, DuskRoomSafetyConfig(isDebug = true))

        assertEquals(false, privateField(builder, "allowMainThreadQueries"))
        assertEquals(true, privateField(builder, "requireMigration"))
    }

    @Test
    fun autoCloseTimeoutReachesBuilderThroughStorageRuntime() {
        StoragePlugin.install(context(), StoragePlugin.createConfig().apply { autoCloseTimeoutMillis = 30_000L })
        val builder = newBuilder()

        DuskStorageRuntime.configureRoom(builder, isDebug = true)

        assertEquals(30_000L, privateField(builder, "autoCloseTimeout"))
        assertEquals(TimeUnit.MILLISECONDS, privateField(builder, "autoCloseTimeUnit"))
    }

    @Test
    fun zeroAutoCloseTimeoutLeavesRoomDefault() {
        StoragePlugin.install(context(), StoragePlugin.createConfig())
        val builder = newBuilder()

        DuskStorageRuntime.configureRoom(builder, isDebug = true)

        // Room 用 -1 表示「不自动关闭」，零超时不得改写默认值。
        assertEquals(-1L, privateField(builder, "autoCloseTimeout"))
    }

    private fun newBuilder(): RoomDatabase.Builder<TestDatabase> =
        Room.inMemoryDatabaseBuilder(application, TestDatabase::class.java)

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@DuskRoomBuilderConfigTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }

    private fun privateField(target: Any, name: String): Any? =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(target)

    /** 只为拿到 Builder 的类型参数，不会真正构建数据库。 */
    private abstract class TestDatabase : RoomDatabase()
}
