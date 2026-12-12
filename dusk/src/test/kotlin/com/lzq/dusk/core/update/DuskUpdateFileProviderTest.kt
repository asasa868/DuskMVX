/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:20
 * @version 2.3.0
 * @description: FileProvider 组件与真实 Uri 生成测试
 *
 * 媒体与更新各自声明独立的 Provider 子类，两个 authority 必须解析到不同组件与不同路径表；
 * 真实 Uri 生成在 POSIX 路径下验证（AndroidX FileProvider 的根路径比较硬编码使用 `/`，
 * Windows 上 `File.getCanonicalPath()` 返回 `\`），Windows 构建机上只跑组件解析部分。
 */
package com.lzq.dusk.core.update

import android.app.Application
import android.content.pm.PackageManager
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.core.provider.DuskMediaFileProvider
import com.lzq.dusk.core.provider.DuskUpdateFileProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DuskUpdateFileProviderTest {
    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun bothAuthoritiesResolveToDistinctProvidersWithOwnPaths() {
        val packageManager = application.packageManager
        val media = packageManager.resolveContentProvider(
            "${application.packageName}.dusk.media",
            PackageManager.GET_META_DATA,
        )
        val update = packageManager.resolveContentProvider(
            "${application.packageName}.dusk.update",
            PackageManager.GET_META_DATA,
        )

        assertNotNull("媒体 authority 必须能在合并后的清单里解析到", media)
        assertNotNull("更新 authority 必须能在合并后的清单里解析到", update)
        assertEquals(DuskMediaFileProvider::class.java.name, media!!.name)
        assertEquals(DuskUpdateFileProvider::class.java.name, update!!.name)
        assertNotEquals("两个用途不能共用同一个组件类", media.name, update.name)
        assertEquals(
            "媒体 authority 必须绑定相机路径表",
            R.xml.dusk_camera_paths,
            media.metaData.getInt(FILE_PROVIDER_PATHS_KEY),
        )
        assertEquals(
            "更新 authority 必须绑定更新路径表",
            R.xml.dusk_update_paths,
            update.metaData.getInt(FILE_PROVIDER_PATHS_KEY),
        )
    }

    @Test
    fun updateProviderGeneratesContentUriForCachedApk() {
        assumePosix()
        val directory = File(application.cacheDir, "dusk-update").apply { mkdirs() }
        val file = File(directory, "app.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val authority = "${application.packageName}.dusk.update"

        val uri = FileProvider.getUriForFile(application, authority, file)

        assertEquals("必须使用 content 协议", "content", uri.scheme)
        assertEquals("authority 必须带 applicationId 前缀", authority, uri.authority)
        assertTrue("Uri 必须命中 dusk_update 路径", uri.toString().contains("/dusk_update/app.apk"))
    }

    @Test
    fun mediaProviderGeneratesContentUriForLegacyCaptureFile() {
        assumePosix()
        val directory = File(application.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Dusk").apply { mkdirs() }
        val file = File(directory, "Dusk_1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val authority = "${application.packageName}.dusk.media"

        val uri = FileProvider.getUriForFile(application, authority, file)

        assertEquals("content", uri.scheme)
        assertEquals("authority 必须带 applicationId 前缀", authority, uri.authority)
        assertTrue("Uri 必须命中相机照片路径", uri.toString().contains("/dusk_camera_pictures/Dusk_1.jpg"))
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
