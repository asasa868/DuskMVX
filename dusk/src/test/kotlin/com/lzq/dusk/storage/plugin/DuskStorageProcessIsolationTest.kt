/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:45
 * @version 2.12.0
 * @description: 默认存储的主进程兼容、进程隔离与缓存键测试
 */
package com.lzq.dusk.storage.plugin

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.DuskProcessIdentity
import com.lzq.dusk.core.system.DuskProcessNameSource
import com.lzq.dusk.storage.keyvalue.write
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskStorageProcessIsolationTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskStorageRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        runBlocking {
            DuskStorageRuntime.reset()
            DuskStorageRuntime.awaitPendingClosures()
            DuskContainer.reset()
        }
    }

    @Test
    fun mainProcessKeepsLegacyPathAndReopensExistingData() = runBlocking {
        val identity = processIdentity(application.packageName, isMainProcess = true)
        val name = "legacy-main-${System.nanoTime()}"
        install(identity)

        val first = DuskStorageRuntime.dataStore(application, name)
        first.edit { preferences ->
            preferences[stringPreferencesKey("token")] = "persisted"
        }
        val legacyFile = File(File(application.filesDir, "dusk"), "$name.preferences_pb")
        assertEquals(legacyFile, DuskStorageRuntime.defaultDataStoreFile(application, name, identity))
        assertTrue("主进程必须保持旧文件路径", legacyFile.isFile)

        DuskStorageRuntime.reset()
        DuskStorageRuntime.awaitPendingClosures()
        install(identity)
        val reopened = DuskStorageRuntime.dataStore(application, name)

        assertEquals("打开既有主进程文件", "persisted", reopened.data.first()[stringPreferencesKey("token")])
    }

    @Test
    fun twoNonMainProcessesUseIndependentDirectoriesAndCacheEntries() = runBlocking {
        val name = "shared-${System.nanoTime()}"
        val remote = processIdentity("${application.packageName}:remote")
        val push = processIdentity("${application.packageName}:push")
        install(remote)

        val remoteStore = DuskStorageRuntime.dataStoreForProcess(application, name, remote)
        val pushStore = DuskStorageRuntime.dataStoreForProcess(application, name, push)
        val remoteAgain = DuskStorageRuntime.dataStoreForProcess(application, name, remote)

        assertNotSame("不同非主进程不得复用同一 DataStore 实例", remoteStore, pushStore)
        assertSame("同进程同名仍须复用缓存实例", remoteStore, remoteAgain)
        assertSame("当前安装进程使用上方实例", remoteStore, DuskStorageRuntime.dataStore(application, name))

        remoteStore.edit { preferences ->
            preferences[stringPreferencesKey("token")] = "remote"
        }
        pushStore.edit { preferences ->
            preferences[stringPreferencesKey("token")] = "push"
        }
        val remoteFile = DuskStorageRuntime.defaultDataStoreFile(application, name, remote)
        val pushFile = DuskStorageRuntime.defaultDataStoreFile(application, name, push)

        assertNotEquals(remoteFile.parentFile, pushFile.parentFile)
        assertNotEquals(
            DuskStorageRuntime.dataStoreForProcess(application, name, remote).data.first()[stringPreferencesKey("token")],
            DuskStorageRuntime.dataStoreForProcess(application, name, push).data.first()[stringPreferencesKey("token")],
        )
        assertEquals("remote", remoteStore.data.first()[stringPreferencesKey("token")])
        assertEquals("push", pushStore.data.first()[stringPreferencesKey("token")])
    }

    @Test
    fun unsafeAndLongProcessNamesStayInsideDuskDirectory() {
        val root = File(application.filesDir, "dusk").canonicalFile
        val traversal = processIdentity("${application.packageName}:/../../escape")
        val slashVariant = processIdentity("${application.packageName}/../../escape")
        val longName = processIdentity("${application.packageName}:${"segment".repeat(80)}")
        val name = "safe-${System.nanoTime()}"

        val traversalFile = DuskStorageRuntime.defaultDataStoreFile(application, name, traversal)
        val variantFile = DuskStorageRuntime.defaultDataStoreFile(application, name, slashVariant)
        val longFile = DuskStorageRuntime.defaultDataStoreFile(application, name, longName)

        listOf(traversalFile, variantFile, longFile).forEach { file ->
            assertTrue(file.canonicalPath.startsWith(root.path + File.separator))
            val directory = file.parentFile!!.name
            assertTrue("目录名必须安全：$directory", directory.matches(Regex("process-[a-z0-9_-]+")))
            assertTrue("目录名不得超过安全上限：${directory.length}", directory.length <= 73)
            assertEquals(root, file.canonicalFile.parentFile!!.parentFile)
        }
        assertNotEquals(traversalFile.parentFile, variantFile.parentFile)
    }

    @Test
    fun unknownProcessFallbackUsesLegacyMainPath() {
        val fallback = processIdentity(
            processName = application.packageName,
            isMainProcess = true,
            source = DuskProcessNameSource.FALLBACK_MAIN,
        )
        val name = "fallback-${System.nanoTime()}"

        val file = DuskStorageRuntime.defaultDataStoreFile(application, name, fallback)

        assertEquals(File(File(application.filesDir, "dusk"), "$name.preferences_pb"), file)
    }

    @Test
    fun defaultKeyValueStoreUsesIsolatedDefaultName() = runBlocking {
        val identity = processIdentity("${application.packageName}:worker")
        install(identity)

        val store = DuskStorageRuntime.keyValueStore(application)
        store.write("k", "v")

        val file = DuskStorageRuntime.defaultDataStoreFile(
            application,
            DuskStorageRuntime.DEFAULT_DATA_STORE_NAME,
            identity,
        )
        assertTrue("非主进程键值存储必须落入独立目录", file.isFile)
    }

    @Test
    fun customDataStoreFactoryReceivesOriginalNameWithoutPathRewrite() = runBlocking {
        val identity = processIdentity("${application.packageName}:remote")
        val customFile = File(application.filesDir, "host-custom-${System.nanoTime()}.preferences_pb")
        var receivedName: String? = null
        val config = StoragePlugin.createConfig().apply {
            dataStoreFactory = { _, name ->
                receivedName = name
                PreferenceDataStoreFactory.create { customFile }
            }
        }
        DuskStorageRuntime.install(config.snapshot(enforceSafety = false), application, identity)

        val store = DuskStorageRuntime.dataStoreForProcess(application, "shared", identity)
        store.edit { preferences ->
            preferences[stringPreferencesKey("token")] = "custom"
        }

        assertEquals("shared", receivedName)
        assertTrue("宿主自定义工厂写入其自选路径", customFile.isFile)
        assertFalse(customFile.path.contains("${File.separator}process-"))
    }

    private fun install(identity: DuskProcessIdentity) {
        DuskStorageRuntime.install(
            value = StoragePlugin.createConfig().snapshot(enforceSafety = false),
            application = application,
            processIdentity = identity,
        )
    }

    private fun processIdentity(
        processName: String,
        isMainProcess: Boolean = false,
        source: DuskProcessNameSource = DuskProcessNameSource.HOST_PROVIDER,
    ): DuskProcessIdentity = DuskProcessIdentity(
        processName = processName,
        packageName = application.packageName,
        isMainProcess = isMainProcess,
        source = source,
    )
}
