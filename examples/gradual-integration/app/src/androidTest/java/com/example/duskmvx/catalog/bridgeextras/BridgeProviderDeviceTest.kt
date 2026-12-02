package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.init.DawnFileProvider
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * @projectName DuskMVX 渐进接入
 * @version 公开候选设备消费者示例，尚待实际设备执行
 * @description 使用当前真实应用与正常合并的提供方，验证文件地址和安装意图的完整正例。
 */
@RunWith(AndroidJUnit4::class)
class BridgeProviderDeviceTest {
    private lateinit var app: Application
    private val ownedRoots = mutableListOf<File>()

    /** 使用目标应用初始化门面，不构造替代应用或注册授权名别名。 */
    @Before
    fun initializeTheRealConsumerApplication() {
        app = ApplicationProvider.getApplicationContext<Application>()
        DawnBridge.init(app, false)
    }

    /** 保留自有目录及实际结果，输出规范路径，由主实施在任务最终卸载时统一清理。 */
    @After
    fun retainOwnedEvidenceUntilTheFinalApplicationUninstall() {
        ownedRoots.forEach { directory ->
            val message = "保留本组自有设备证据目录，任务最终卸载时清理：${directory.canonicalPath}"
            println(message)
            Log.i("DuskBridgeProvider", message)
            assertTrue(directory.isDirectory)
        }
    }

    /** 普通真实文件经提供方生成地址，反向读取仍是同一文件和固定字节；读取流必须关闭。 */
    @Test
    fun fileUriBridgeRoundTripsTheSameAppOwnedFile() {
        val directory = ownedDirectory("uri")
        val payload = "owned uri content".toByteArray(Charsets.UTF_8)
        val target = File(directory, "shared.txt").apply { writeBytes(payload) }
        verifyTheNormallyMergedProvider()

        val uri: Uri = DawnBridge.file2Uri(target)!!

        assertEquals(expectedCacheUri(directory, target.name), uri)
        assertEquals("content", uri.scheme)
        assertEquals(app.packageName + ".init.fileprovider", uri.authority)
        assertTrue(uri.authority!!.endsWith(".init.fileprovider"))
        val restored = DawnBridge.uri2File(uri)!!
        assertEquals(target.canonicalFile, restored.canonicalFile)
        assertEquals("owned uri content", restored.readText(Charsets.UTF_8))
        assertArrayEquals(payload, restored.readBytes())
        val stream = requireNotNull(app.contentResolver.openInputStream(uri))
        assertArrayEquals(payload, stream.use { it.readBytes() })
        assertNull(DawnBridge.file2Uri(File(directory, "missing.txt")))
        assertNull(DawnBridge.uri2File(null))
    }

    /** 安装文件重载只构造意图；正常地址、安装包类型、读取授权和实际文件字节均保持。 */
    @Test
    fun installIntentFileOverloadConvertsOwnedArchiveThroughProvider() {
        val directory = ownedDirectory("install")
        val payload = byteArrayOf(0x50, 0x4b, 0x03, 0x04)
        val archive = File(directory, "package.apk").apply { writeBytes(payload) }
        verifyTheNormallyMergedProvider()

        val actual = DawnBridge.getInstallAppIntent(archive)!!

        assertEquals(Intent.ACTION_VIEW, actual.action)
        assertEquals("content", actual.data!!.scheme)
        assertEquals(expectedCacheUri(directory, archive.name), actual.data)
        assertEquals(app.packageName + ".init.fileprovider", actual.data!!.authority)
        assertEquals("application/vnd.android.package-archive", actual.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK,
            actual.flags
        )
        assertTrue(archive.isFile)
        assertArrayEquals(payload, archive.readBytes())
        val stream = requireNotNull(app.contentResolver.openInputStream(actual.data!!))
        assertArrayEquals(payload, stream.use { it.readBytes() })
    }

    /** 正常合并的提供方必须不导出且允许临时地址授权，不对清单或路径策略作替换。 */
    private fun verifyTheNormallyMergedProvider() {
        val authority = app.packageName + ".init.fileprovider"
        val info = requireNotNull(
            app.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)
        ) { "目标应用没有正常合并的文件提供方：$authority" }
        assertEquals(DawnFileProvider::class.java.name, info.name)
        assertFalse(info.exported)
        assertTrue(info.grantUriPermissions)
    }

    /** 每个方法单独拥有缓存子目录，既不共享用户路径，也不在测试结束时删除数据。 */
    private fun ownedDirectory(label: String): File = File(
        app.cacheDir, "bridge-extras-device/$label-${UUID.randomUUID()}"
    ).apply {
        check(mkdirs()) { "创建本组自有设备目录失败：$this" }
        ownedRoots += this
    }

    /** 由用例已知目录独立构造正常缓存地址，不调用被测门面生成预期。 */
    private fun expectedCacheUri(directory: File, filename: String): Uri = Uri.Builder()
        .scheme("content")
        .authority(app.packageName + ".init.fileprovider")
        .appendPath("cache_path")
        .appendPath("bridge-extras-device")
        .appendPath(directory.name)
        .appendPath(filename)
        .build()
}
