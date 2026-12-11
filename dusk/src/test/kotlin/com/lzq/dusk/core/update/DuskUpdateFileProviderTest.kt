/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:20
 * @version 2.1.0
 * @description: FileProvider 真实 Uri 生成测试
 *
 * AndroidX FileProvider 的根路径比较硬编码使用 `/`，而 Windows 上的
 * `File.getCanonicalPath()` 返回 `\`，因此该用例只在 POSIX 路径（CI 的 Ubuntu）下执行；
 * Windows 构建机上由 [DuskUpdaterTest.manifestDeclaresUpdateFileProviderWithCachePath]
 * 校验清单与 paths 配置。
 */
package com.lzq.dusk.core.update

import android.app.Application
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DuskUpdateFileProviderTest {
    @Test
    fun fileProviderGeneratesContentUriForCachedApk() {
        assumeTrue(
            "FileProvider 根路径比较硬编码 '/'，仅在 Linux 路径下可验证",
            System.getProperty("os.name").orEmpty().lowercase().contains("linux"),
        )
        val application: Application = ApplicationProvider.getApplicationContext()
        val directory = File(application.cacheDir, "dusk-update").apply { mkdirs() }
        val file = File(directory, "app.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val authority = "${application.packageName}.dusk.update"

        val uri = FileProvider.getUriForFile(application, authority, file)

        assertEquals("必须使用 content 协议", "content", uri.scheme)
        assertEquals("authority 必须带 applicationId 前缀", authority, uri.authority)
        assertTrue("Uri 必须命中 dusk_update 路径", uri.toString().contains("/dusk_update/app.apk"))
    }
}
