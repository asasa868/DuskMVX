/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:55
 * @version 2.12.0
 * @description: 加密会话密钥集命名、主进程兼容与进程隔离读写测试
 */
package com.lzq.dusk.session

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.DuskProcessIdentity
import com.lzq.dusk.core.system.DuskProcessNameSource
import com.lzq.dusk.session.crypto.DuskSessionKeyset
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskSessionProcessIsolationTest {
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
    fun mainKeysetSpecKeepsLegacyNamesAndNonMainSpecsAreIsolated() {
        val main = processIdentity(application.packageName, isMainProcess = true)
        val remote = processIdentity("${application.packageName}:remote")
        val push = processIdentity("${application.packageName}:push")

        val mainSpec = DuskSessionKeyset.resolve("dusk.cookies", main)
        val remoteSpec = DuskSessionKeyset.resolve("dusk.cookies", remote)
        val pushSpec = DuskSessionKeyset.resolve("dusk.cookies", push)

        assertEquals("dusk.cookies_keyset", mainSpec.keysetName)
        assertEquals(DuskTink.PREF_FILE_NAME, mainSpec.prefFileName)
        assertEquals(DuskTink.ANDROID_MASTER_KEY_URI, mainSpec.masterKeyUri)
        assertNotEquals(mainSpec.keysetName, remoteSpec.keysetName)
        assertNotEquals(remoteSpec.keysetName, pushSpec.keysetName)
        assertNotEquals(remoteSpec.prefFileName, pushSpec.prefFileName)
        assertNotEquals(remoteSpec.masterKeyUri, pushSpec.masterKeyUri)
        assertTrue(remoteSpec.keysetName.endsWith("_dusk.cookies_keyset"))
        assertTrue(remoteSpec.masterKeyUri.startsWith(DuskTink.ANDROID_MASTER_KEY_URI))
        assertFalse(remoteSpec.keysetName.contains("/"))
        assertFalse(remoteSpec.prefFileName.contains("/"))
    }

    @Test
    fun mainEncryptedSessionKeepsLegacyPathAndRoundTrips() = runBlocking {
        val identity = processIdentity(application.packageName, isMainProcess = true)
        install(identity)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val url = "https://a.com/".toHttpUrl()
        val cookie = cookie("session-token", "secret-value")
        val keyset = DuskTink.generateTestKeysetHandle()
        try {
            val jar = DuskSession.encryptedWithKeyset(
                context = application,
                scope = scope,
                name = "dusk.cookies",
                processIdentity = identity,
                keyset = keyset,
            )
            jar.saveFromResponse(url, listOf(cookie))
            jar.flush()

            val file = DuskStorageRuntime.defaultDataStoreFile(application, "dusk.cookies", identity)
            assertEquals(File(File(application.filesDir, "dusk"), "dusk.cookies.preferences_pb"), file)
            assertTrue("主进程会话必须写入旧路径", file.isFile)
            val raw = file.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse("落盘文件不得包含 Cookie 名明文", raw.contains("session-token"))
            assertFalse("落盘文件不得包含 Cookie 值明文", raw.contains("secret-value"))

            val reloaded = DuskSession.encryptedWithKeyset(
                context = application,
                scope = scope,
                name = "dusk.cookies",
                processIdentity = identity,
                keyset = keyset,
            )
            reloaded.hydrate()
            assertEquals("secret-value", reloaded.loadForRequest(url).single().value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun nonMainEncryptedSessionsUseSeparateFilesWithoutCrossProcessLeakage() = runBlocking {
        val remote = processIdentity("${application.packageName}:remote")
        val push = processIdentity("${application.packageName}:push")
        install(remote)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val url = "https://a.com/".toHttpUrl()
        val keyset = DuskTink.generateTestKeysetHandle()
        try {
            val remoteJar = DuskSession.encryptedWithKeyset(
                context = application,
                scope = scope,
                name = "dusk.cookies",
                processIdentity = remote,
                keyset = keyset,
            )
            remoteJar.saveFromResponse(url, listOf(cookie("session-token", "remote-value")))
            remoteJar.flush()

            val pushJar = DuskSession.encryptedWithKeyset(
                context = application,
                scope = scope,
                name = "dusk.cookies",
                processIdentity = push,
                keyset = keyset,
            )
            pushJar.hydrate()
            assertTrue("不同非主进程不得读取对方会话", pushJar.loadForRequest(url).isEmpty())

            val remoteFile = DuskStorageRuntime.defaultDataStoreFile(application, "dusk.cookies", remote)
            val pushFile = DuskStorageRuntime.defaultDataStoreFile(application, "dusk.cookies", push)
            assertNotEquals(remoteFile.parentFile, pushFile.parentFile)
            assertTrue(remoteFile.isFile)
            assertFalse(pushFile.exists() && pushFile.readBytes().toString(Charsets.ISO_8859_1).contains("remote-value"))

            val reloadedRemote = DuskSession.encryptedWithKeyset(
                context = application,
                scope = scope,
                name = "dusk.cookies",
                processIdentity = remote,
                keyset = keyset,
            )
            reloadedRemote.hydrate()
            assertEquals("remote-value", reloadedRemote.loadForRequest(url).single().value)
        } finally {
            scope.cancel()
        }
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
    ): DuskProcessIdentity = DuskProcessIdentity(
        processName = processName,
        packageName = application.packageName,
        isMainProcess = isMainProcess,
        source = DuskProcessNameSource.HOST_PROVIDER,
    )

    private fun cookie(name: String, value: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain("a.com")
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()
}
