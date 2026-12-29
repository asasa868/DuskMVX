/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 通用文件分享的路径白名单与 Intent 契约测试
 *
 * 真实 Uri 生成在 POSIX 路径下验证（AndroidX FileProvider 的根路径比较硬编码使用 `/`，
 * Windows 上 `File.getCanonicalPath()` 返回 `\`）；路径拒绝分支不依赖 FileProvider，可在任意平台运行。
 */
package com.lzq.dusk.core.share

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.provider.DuskShareFileProvider
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DuskShareTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    /**
     * Robolectric 每个测试方法使用独立的临时数据目录，而 FileProvider 按 authority 静态缓存路径策略；
     * 不清掉上一条用例的缓存会把新目录误判为「不在配置根内」。
     */
    @Before
    fun clearFileProviderPathCache() {
        DuskContainer.reset()
        val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        (field.get(null) as MutableMap<*, *>).clear()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    private fun cacheFile(name: String): File {
        val directory = DuskShare.cacheDirectory(application).apply { mkdirs() }
        return File(directory, name).apply { writeText("缓存内容") }
    }

    private fun filesFile(name: String): File {
        val directory = DuskShare.filesDirectory(application).apply { mkdirs() }
        return File(directory, name).apply { writeText("私有内容") }
    }

    @Test
    fun shareAuthorityResolvesToDedicatedProviderWithOwnPaths() {
        val provider = application.packageManager.resolveContentProvider(
            "${application.packageName}.dusk.share",
            PackageManager.GET_META_DATA,
        )

        assertNotNull("分享 authority 必须能在合并后的清单里解析到", provider)
        assertEquals(DuskShareFileProvider::class.java.name, provider!!.name)
        assertEquals(
            "分享 authority 必须绑定分享路径表",
            R.xml.dusk_share_paths,
            provider.metaData.getInt(FILE_PROVIDER_PATHS_KEY),
        )
    }

    @Test
    fun cacheShareFileYieldsContentUri() {
        assumePosix()
        val file = cacheFile("article.txt")

        val uri = DuskShare.uri(application, file)

        assertEquals("content", uri.scheme)
        assertEquals("${application.packageName}.dusk.share", uri.authority)
        assertTrue("Uri 必须命中缓存分享路径：$uri", uri.toString().contains("/dusk_share_cache/article.txt"))
    }

    @Test
    fun filesShareFileYieldsContentUri() {
        assumePosix()
        val file = filesFile("article.txt")

        val uri = DuskShare.uri(application, file)

        assertEquals("${application.packageName}.dusk.share", uri.authority)
        assertTrue("Uri 必须命中私有文件分享路径：$uri", uri.toString().contains("/dusk_share_files/article.txt"))
    }

    @Test
    fun traversalOutsideShareDirectoryIsRejected() {
        val secret = File(application.cacheDir, "secret.txt").apply { writeText("敏感内容") }

        assertRejected(File(DuskShare.cacheDirectory(application), "../secret.txt"))
        assertRejected(secret)
    }

    @Test
    fun siblingDirectoryWithSharePrefixIsRejected() {
        val sibling = File(application.cacheDir, "share-evil/secret.txt").apply {
            parentFile?.mkdirs()
            writeText("敏感内容")
        }

        assertRejected(sibling)
    }

    @Test
    fun missingFileAndDirectoryAreRejected() {
        assertRejected(File(DuskShare.cacheDirectory(application), "missing.txt"))
        assertRejected(DuskShare.cacheDirectory(application))
    }

    @Test
    fun singleFileUsesSendWithClipDataAndGrantFlag() {
        assumePosix()
        val file = cacheFile("article.txt")

        val chooser = DuskShare.intent(application, listOf(file), "text/plain", "分享文章")
        val target = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))

        assertEquals(Intent.ACTION_SEND, target.action)
        assertEquals("text/plain", target.type)
        assertTrue(
            "分享目标必须携带读取授权",
            target.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
        assertEquals(DuskShare.uri(application, file), IntentCompat.getParcelableExtra(target, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(1, target.clipData?.itemCount)
        assertEquals(DuskShare.uri(application, file), target.clipData?.getItemAt(0)?.uri)
        assertEquals("分享文章", chooser.getStringExtra(Intent.EXTRA_TITLE))
        assertSame("选择器必须迁移目标 ClipData", target.clipData, chooser.clipData)
        assertTrue(
            "选择器必须迁移读取授权",
            chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
    }

    @Test
    fun multipleFilesUseSendMultipleWithClipDataAndGrantFlag() {
        assumePosix()
        val first = cacheFile("first.txt")
        val second = filesFile("second.txt")

        val chooser = DuskShare.intent(application, listOf(first, second), "text/plain")
        val target = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))

        assertEquals(Intent.ACTION_SEND_MULTIPLE, target.action)
        assertTrue(
            "分享目标必须携带读取授权",
            target.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
        val streams = requireNotNull(
            @Suppress("DEPRECATION")
            target.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM),
        )
        assertEquals(listOf(DuskShare.uri(application, first), DuskShare.uri(application, second)), streams)
        val clip = requireNotNull(target.clipData)
        assertEquals(2, clip.itemCount)
        assertEquals(streams[0], clip.getItemAt(0).uri)
        assertEquals(streams[1], clip.getItemAt(1).uri)
        assertEquals(
            DuskErrorText.resolve(application, DuskErrorKey("dusk_text_share_file")),
            chooser.getStringExtra(Intent.EXTRA_TITLE),
        )
    }

    @Test
    fun blankMimeTypeFallsBackToWildcard() {
        assumePosix()
        val chooser = DuskShare.intent(application, listOf(cacheFile("image.bin")), "   ")
        val target = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))

        assertEquals("*/*", target.type)
        assertEquals("*/*", target.clipData?.description?.getMimeType(0))
    }

    @Test
    fun emptyFileListIsRejected() {
        try {
            DuskShare.intent(application, emptyList(), "text/plain")
            fail("空文件列表必须被拒绝")
        } catch (expected: IllegalArgumentException) {
            assertEquals(
                DuskErrorText.resolve(application, DuskErrorKey("dusk_error_share_files_required")),
                expected.message,
            )
        }
    }

    private fun assertRejected(file: File) {
        try {
            DuskShare.uri(application, file)
            fail("路径必须被拒绝：$file")
        } catch (expected: IllegalArgumentException) {
            val outside = DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_share_file_outside_directory"),
                "share",
                file,
            )
            val notFound = DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_share_file_not_found"),
                file,
            )
            assertTrue(
                "拒绝原因必须指向分享目录或不存在文件：${expected.message}",
                expected.message == outside || expected.message == notFound,
            )
        }
    }

    private fun assumePosix() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        assumeTrue("FileProvider 根路径比较硬编码 '/'，仅在 POSIX 路径下可验证", os.contains("linux") || os.contains("mac"))
    }

    private companion object {
        /** 清单里 FileProvider 路径表 meta-data 的固定键名。 */
        const val FILE_PROVIDER_PATHS_KEY: String = "android.support.FILE_PROVIDER_PATHS"
    }
}
