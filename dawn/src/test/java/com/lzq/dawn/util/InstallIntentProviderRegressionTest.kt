package com.lzq.dawn.util

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.intent.IntentUtils
import com.lzq.dawn.util.init.DawnFileProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 验证安装入口直接复用正常合并的文件提供者，不要求宿主额外注册别名。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class InstallIntentProviderRegressionTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeNormalProvider() {
        DawnBridge.init(application)
        val authority = application.packageName + ".init.fileprovider"
        val info = requireNotNull(application.packageManager.resolveContentProvider(
            authority, PackageManager.GET_META_DATA
        ))
        // 正常提供者附加生命周期同时隔离每个沙箱的路径缓存。
        DawnFileProvider().attachInfo(application, info)
        assertNull(application.packageManager.resolveContentProvider(
            application.packageName + ".fileprovider", PackageManager.GET_META_DATA
        ))
    }

    @Test fun nullAndAbsentFilesDoNotProduceInstallRequests() {
        assertNull(IntentUtils.getInstallAppIntent(null as File?))
        assertNull(IntentUtils.getInstallAppIntent(null as String?))
        assertNull(IntentUtils.getInstallAppIntent(File(application.cacheDir, "missing.apk")))
    }

    @Test fun suppliedUriRetainsItsOwnAuthorityAndPermissions() {
        val uri = Uri.parse("content://existing.owner/update.apk")

        val intent = requireNotNull(IntentUtils.getInstallAppIntent(uri))

        assertEquals(uri, intent.data)
        assertInstallIntent(intent)
    }

    private fun assertInstallIntent(intent: Intent) {
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
