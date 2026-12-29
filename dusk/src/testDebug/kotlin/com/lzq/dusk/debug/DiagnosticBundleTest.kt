/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 诊断归档回归
 *
 * 解压实际输出，校验截图、日志和网络记录的隐私边界。
 */
package com.lzq.dusk.debug

import android.content.Context
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.debug.export.DiagnosticBundle
import com.lzq.dusk.debug.network.DuskNetworkRecord
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiagnosticBundleTest {
    @After fun reset() {
        DebugRuntime.reset()
        DuskContainer.reset()
    }

    @Test fun exportedFilesAreRedactedAndReadable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bundle = DiagnosticBundle()
        assertTrue(runCatching { bundle.export(context) }.isFailure)
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())
        val secret = "private-user"
        bundle.sink.log(LogLevel.WARN, secret, secret, IllegalStateException(secret))
        val record = DuskNetworkRecord(1, "GET", "https://host/$secret?q=$secret", 503, 42,
            mapOf("Cookie" to secret), mapOf("Custom" to secret), secret, 1)
        val har = bundle.archive(listOf(record))
        assertFalse(har.contains(secret))
        val entry = JSONObject(har).getJSONObject("log").getJSONArray("entries").getJSONObject(0)
        assertEquals(503, entry.getJSONObject("response").getInt("status"))
        assertEquals(42, entry.getInt("time"))
        val file = bundle.export(context, context.filesDir)
        assertEquals(context.filesDir, file.parentFile)
        ZipFile(file).use { zip ->
            assertEquals(3, zip.size())
            fun bytes(name: String) = zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }
            val log = bytes("logs.txt").decodeToString()
            assertFalse(log.contains(secret))
            assertTrue(log.contains("WARN"))
            assertTrue(log.contains("完整绘制"))
            assertTrue(log.contains("卡顿帧"))
            val png = bytes("screenshot.png")
            assertEquals(800, BitmapFactory.decodeByteArray(png, 0, png.size).width)
            assertTrue(bytes("network.har").isNotEmpty())
        }
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun exportedSummaryUsesEnglishResources() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DebugRuntime.install(DuskContainer.current().apply { isDebug = true }, DebugConfig())

        val file = DiagnosticBundle().export(context, context.filesDir)

        ZipFile(file).use { zip ->
            val log = zip.getInputStream(zip.getEntry("logs.txt")).use { it.readBytes() }.decodeToString()
            assertTrue(log.contains("Fully drawn"))
            assertTrue(log.contains("Jank frames"))
            assertFalse(log.contains("完整绘制"))
        }
    }
}
