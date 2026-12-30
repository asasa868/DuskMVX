/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 通用文件分享的设备回归
 *
 * 验证 cache/share 文件可通过 content:// 读取，且向其它 UID 授予的读取权限在 revoke 后失效。
 * 同 UID 读取不受 URI 授权限制，因此撤销语义必须用 shell（不同 UID）验证。
 */
package com.example.duskmvx.wanandroid

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.Dusk
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** 分享文件在真实设备上的读取授权与撤销行为。 */
class ShareFileDeviceTest {
    @get:Rule
    val guard = DeviceGuardRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test
    fun cacheShareFileIsReadableAndRevokeRemovesCrossPackageGrant() {
        val directory = Dusk.share().cacheDirectory(context).apply { mkdirs() }
        val file = File(directory, "share-device.txt").apply { writeText(CONTENT) }

        val uri = Dusk.share().uri(context, file)

        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.dusk.share", uri.authority)
        assertEquals(
            "同应用必须能读回分享文件",
            CONTENT,
            context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() },
        )

        val chooser = Dusk.share().intent(context, listOf(file), "text/plain", "分享文章")
        val target = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertTrue("分享目标必须携带读取授权", target.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(uri, target.clipData?.getItemAt(0)?.uri)

        // 同 UID 读取本就不受 URI 授权限制，撤销语义必须换一个 UID 验证。
        val shellUid = context.packageManager.getPackageUid(SHELL_PACKAGE, 0)
        assertEquals(
            "授权前 shell 不得持有读取权限",
            PackageManager.PERMISSION_DENIED,
            context.checkUriPermission(uri, Process.myPid(), shellUid, Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        context.grantUriPermission(SHELL_PACKAGE, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals(
            "授权后 shell 必须持有读取权限",
            PackageManager.PERMISSION_GRANTED,
            context.checkUriPermission(uri, Process.myPid(), shellUid, Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        assertTrue("授予 shell 后应能读取分享文件", shellRead(uri).contains(CONTENT))

        Dusk.share().revoke(context, listOf(uri))

        assertEquals(
            "撤销后 shell 必须失去读取权限",
            PackageManager.PERMISSION_DENIED,
            context.checkUriPermission(uri, Process.myPid(), shellUid, Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        // 平台在未授权时直接拒绝解析未导出 Provider，stderr 才带原因；stdout 为空同样代表读不到内容。
        assertFalse("撤销后 shell 不得再读到分享内容", shellRead(uri).contains(CONTENT))
    }

    private fun shellRead(uri: Uri): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand("content read --uri $uri")
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { return it.readText() }
    }

    private companion object {
        const val CONTENT = "Dusk 分享正文"
        const val SHELL_PACKAGE = "com.android.shell"
    }
}
