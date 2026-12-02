package com.example.duskmvx.catalog.provider

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dawn.util.components.intent.IntentUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 保留原安装入口红例的正常预期，在实际安卓文件路径下验证。 */
@RunWith(AndroidJUnit4::class)
class ProviderInstallRegressionDeviceTest : ProviderDeviceFixture() {
    @Test fun existingFileUsesNormallyMergedProviderAndRetainsInstallFlags() {
        val file = ownedFile("install-owned.apk", byteArrayOf(1, 2, 3))

        val intent = requireNotNull(IntentUtils.getInstallAppIntent(file))

        assertEquals(application.packageName + ".init.fileprovider", intent.data!!.authority)
        assertInstallIntent(intent)
        assertArrayEquals(byteArrayOf(1, 2, 3), file.readBytes())
    }

    @Test fun pathOverloadUsesTheSameProviderAsTheFileOverload() {
        val file = ownedFile("install-path.apk", "archive".toByteArray())

        val fromPath = requireNotNull(IntentUtils.getInstallAppIntent(file.absolutePath))
        val fromFile = requireNotNull(IntentUtils.getInstallAppIntent(file))

        assertEquals(fromFile.data, fromPath.data)
        assertEquals(application.packageName + ".init.fileprovider", fromPath.data!!.authority)
        assertInstallIntent(fromPath)
    }

    private fun assertInstallIntent(intent: Intent) {
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
