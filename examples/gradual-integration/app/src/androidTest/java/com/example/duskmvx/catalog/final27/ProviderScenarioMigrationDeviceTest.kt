package com.example.duskmvx.catalog.final27

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.app.AppUtils
import com.lzq.dawn.util.components.intent.IntentUtils
import com.lzq.dawn.util.components.uri.UriUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.LinkedList

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T21:50:00+08:00
 * @version 1.0.0
 * @description 原 Windows 不可执行的 12 个 FileProvider 场景在真实 Android instrumentation 中的等价入口：方法名、输入与全部断言保持原义。
 *
 * 前置条件：emulator-5554 / API34；已安装同候选主包与测试包；依赖库 DawnFileProvider 提供唯一 authority。
 * 限制：安装动作由 ActivityMonitor 阻止真实安装界面；file:// 分支与清洁集合输入均按原用例保留。
 */
class ProviderScenarioMigrationDeviceTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val instrumentation: Instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Before fun initializeBridge() {
        DawnBridge.init(app, true)
    }

    private fun image(name: String): File =
        File(app.cacheDir, "shared/$name").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
        }

    private fun inner(chooser: Intent): Intent = chooser.getParcelableExtra(Intent.EXTRA_INTENT)!!

    @Test fun fileUriRoundTripKeepsPath() {
        val file = File(app.cacheDir, "shared/final27.txt").apply {
            parentFile!!.mkdirs()
            writeText("payload")
        }
        val uri = DawnBridge.file2Uri(file)
        assertEquals("content", uri!!.scheme)
        assertEquals(app.packageName + ".init.fileprovider", uri.authority)
        assertTrue(uri.path!!.endsWith("/final27.txt"))
        val original = android.net.Uri.fromFile(file)
        assertEquals("file", original.scheme)
        val restored = DawnBridge.uri2File(original)
        assertEquals(file.absolutePath, restored!!.absolutePath)
        assertEquals("payload", restored.readText())
    }

    @Test fun file2UriUsesConsumerFileProvider() {
        val file = File(app.cacheDir, "shared/final27-uri.txt").apply {
            parentFile!!.mkdirs()
            writeText("uri")
        }
        val uri = UriUtils.file2Uri(file)
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertEquals(app.packageName + ".init.fileprovider", uri.authority)
    }

    @Test fun installIntentTargetsPackageArchive() {
        val apk = File(app.cacheDir, "shared/final27.apk").apply { parentFile!!.mkdirs() }
        apk.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        val intent = DawnBridge.getInstallAppIntent(apk)
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("content", intent.data!!.scheme)
    }

    @Test fun shareImageByPathBuildsSingleImageChooser() {
        val path = image("final27-share.png").absolutePath
        val chooser = IntentUtils.getShareImageIntent(path)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = inner(chooser)
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/*", send.type)
        assertEquals("content", send.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)!!.scheme)
    }

    @Test fun shareImageByFileBuildsSingleImageChooser() {
        val chooser = IntentUtils.getShareImageIntent(image("final27-share-file.png"))
        assertEquals(Intent.ACTION_SEND, inner(chooser).action)
    }

    @Test fun shareImageByListBuildsMultipleImageChooser() {
        val chooser = IntentUtils.getShareImageIntent(listOf(image("a.png"), image("b.png")))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, inner(chooser).action)
    }

    @Test fun shareImageByLinkedListBuildsMultipleImageChooser() {
        val paths = LinkedList<String?>()
        paths.add(image("c.png").absolutePath)
        val chooser = IntentUtils.getShareImageIntent(paths)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, inner(chooser).action)
    }

    @Test fun shareTextAndImageByPathCarriesContent() {
        val path = image("d.png").absolutePath
        val chooser = IntentUtils.getShareTextImageIntent("final27-content", path)
        val send = inner(chooser)
        assertEquals("final27-content", send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("image/*", send.type)
    }

    @Test fun shareTextAndImageByFileCarriesContent() {
        val chooser = IntentUtils.getShareTextImageIntent("final27-content", image("e.png"))
        assertEquals("final27-content", inner(chooser).getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test fun shareTextAndImageByListCarriesContent() {
        val chooser = IntentUtils.getShareTextImageIntent("final27-content", listOf(image("f.png")))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, inner(chooser).action)
    }

    @Test fun shareTextAndImageByLinkedListCarriesContent() {
        val paths = LinkedList<String?>()
        paths.add(image("g.png").absolutePath)
        val chooser = IntentUtils.getShareTextImageIntent("final27-content", paths)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, inner(chooser).action)
    }

    @Test fun installIntentByPathTargetsArchive() {
        val path = File(app.cacheDir, "shared/final27-install-by-path.apk").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }.absolutePath
        val intent = IntentUtils.getInstallAppIntent(path)
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
    }

    /** 捕获并阻止真实安装界面，保留原 installApp 断言。 */
    private class CapturingMonitor : Instrumentation.ActivityMonitor() {
        var captured: Intent? = null
        override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult {
            captured = intent
            return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        }
    }

    @Test fun installAppLaunchesPackageArchiveIntent() {
        val apk = File(app.cacheDir, "shared/final27-install.apk").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }
        val monitor = CapturingMonitor()
        instrumentation.addMonitor(monitor)
        try {
            instrumentation.runOnMainSync { AppUtils.installApp(apk) }
            instrumentation.waitForIdleSync()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        val started = monitor.captured
        assertNotNull(started)
        assertEquals(Intent.ACTION_VIEW, started!!.action)
        assertEquals("application/vnd.android.package-archive", started.type)
    }
}
