/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:15
 * @version 2.0.0
 * @description: 存储内置插件冷启动与策略冻结测试
 *
 * 断言默认安装不创建任何键值存储、不打开磁盘；首次取用只创建一次并缓存，
 * 同时验证 Release 安全守卫的默认推导。
 */
package com.lzq.dusk.storage.plugin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.storage.keyvalue.read
import com.lzq.dusk.storage.keyvalue.write

@RunWith(RobolectricTestRunner::class)
class StoragePluginTest {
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

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@StoragePluginTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }

    @Test
    fun installFreezesPolicyWithoutCreatingStore() {
        val factoryCalls = AtomicInteger()
        val config = StoragePlugin.createConfig().apply {
            keyValueStoreFactory = {
                factoryCalls.incrementAndGet()
                MemoryKeyValueStore()
            }
        }

        StoragePlugin.install(context(), config)

        assertTrue(DuskStorageRuntime.isInstalled)
        assertEquals(0, factoryCalls.get())
        assertEquals(0, DuskStorageRuntime.storeCreations)
    }

    @Test
    fun firstAccessCreatesStoreOnceAndCachesIt() {
        val factoryCalls = AtomicInteger()
        val store = MemoryKeyValueStore()
        val config = StoragePlugin.createConfig().apply {
            keyValueStoreFactory = {
                factoryCalls.incrementAndGet()
                store
            }
        }
        StoragePlugin.install(context(), config)

        val first = DuskStorageRuntime.keyValueStore(application)
        val second = DuskStorageRuntime.keyValueStore(application)

        assertSame(store, first)
        assertSame(first, second)
        assertEquals(1, factoryCalls.get())
        assertEquals(1, DuskStorageRuntime.storeCreations)
    }

    @Test
    fun defaultStorePersistsThroughFrameworkDataStore() = runBlocking {
        StoragePlugin.install(context(), StoragePlugin.createConfig())

        val store = DuskStorageRuntime.keyValueStore(application)
        store.write("k", "v")

        assertEquals("v", store.read("k"))
        assertEquals(1, DuskStorageRuntime.storeCreations)
    }

    @Test
    fun namedDataStoreIsSharedAcrossCallsAndReadable() = runBlocking {
        StoragePlugin.install(context(), StoragePlugin.createConfig())

        val first = DuskStorageRuntime.dataStore(application, "defect-shared")
        val second = DuskStorageRuntime.dataStore(application, "defect-shared")
        val other = DuskStorageRuntime.dataStore(application, "defect-other")

        assertSame("同名必须返回同一实例", first, second)
        assertNotSame("不同名称必须互不影响", first, other)
        // 旧实现会为同一文件创建两个活跃实例，读取时抛 IllegalStateException。
        assertTrue("同名实例必须可正常读取", first.data.first().asMap().isEmpty())
    }

    @Test
    fun customDataStoreFactoryIsReusedByKeyValueStore() {
        val factoryCalls = AtomicInteger()
        val config = StoragePlugin.createConfig().apply {
            dataStoreFactory = { host, name ->
                factoryCalls.incrementAndGet()
                PreferenceDataStoreFactory.create { File(host.filesDir, "custom-$name.preferences_pb") }
            }
        }
        StoragePlugin.install(context(), config)

        val first = DuskStorageRuntime.dataStore(application)
        val second = DuskStorageRuntime.dataStore(application)
        DuskStorageRuntime.keyValueStore(application)
        DuskStorageRuntime.keyValueStore(application)

        assertSame(first, second)
        assertEquals("同名 DataStore 只允许创建一次，键值存储也必须复用同一实例", 1, factoryCalls.get())
    }

    @Test
    fun releaseSafetyDefaultsFollowCoreDebugFlag() {
        val releaseConfig = StoragePlugin.createConfig()
        StoragePlugin.install(
            object : DuskPluginContext {
                override val application: Application = this@StoragePluginTest.application
                override val container: DuskContainer = DuskContainer.current().apply { isDebug = false }
                override val source: PluginSource = PluginSource.DEFAULT
                override val isMainProcess: Boolean = true
                override fun onRollback(action: () -> Unit) = Unit
            },
            releaseConfig,
        )

        assertEquals(true, DuskStorageRuntime.options()!!.enforceReleaseSafety)
    }

    @Test
    fun rollbackClearsRegistrationAndCache() {
        var rollback: (() -> Unit)? = null
        val installing = object : DuskPluginContext {
            override val application: Application = this@StoragePluginTest.application
            override val container: DuskContainer = DuskContainer.current()
            override val source: PluginSource = PluginSource.DEFAULT
            override val isMainProcess: Boolean = true
            override fun onRollback(action: () -> Unit) {
                rollback = action
            }
        }

        StoragePlugin.install(installing, StoragePlugin.createConfig())
        DuskStorageRuntime.keyValueStore(application)
        rollback!!.invoke()

        assertFalse(DuskStorageRuntime.isInstalled)
        assertEquals(0, DuskStorageRuntime.storeCreations)
    }
}
