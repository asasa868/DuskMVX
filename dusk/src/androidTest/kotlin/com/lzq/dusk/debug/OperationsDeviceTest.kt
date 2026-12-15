/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:08
 * @version 2.7.0
 * @description: 调试运维设备验收
 *
 * 验证真实回环请求、开关值、日志与诊断图片在不同系统版本均可读。
 */
package com.lzq.dusk.debug

import android.app.Application
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.state.FeatureFlagStore
import com.lzq.dusk.debug.export.DiagnosticBundle
import com.lzq.dusk.debug.flags.FlagOrigin
import com.lzq.dusk.debug.flags.RemoteFlags
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OperationsDeviceTest {
    @Test fun debugRoundTrip() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        DuskMVX.initialize(app) { install(CorePlugin) { debug = true } }
        assertTrue(DuskDebug.enabled)
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"home":{"value":"true"}}"""))
            val store = object : FeatureFlagStore {
                var data = emptyMap<String, String>()
                override suspend fun read() = data
                override suspend fun write(values: Map<String, String>) { data = values }
            }
            // region snippet:ops.remote
            val remote = RemoteFlags(server.url("/rules"), "device", mapOf("home" to "false"), store)
            remote.flags.load()
            assertEquals(FlagOrigin.REMOTE, remote.origin.value)
            assertTrue(remote.flags.boolean("home"))
            // endregion
            // region snippet:ops.bundle
            val bundle = DiagnosticBundle()
            bundle.sink.log(LogLevel.INFO, "tag", "private", null)
            ZipFile(bundle.export(app)).use { zip ->
                assertEquals(3, zip.size())
                zip.getInputStream(zip.getEntry("screenshot.png")).use { image ->
                    assertEquals(800, BitmapFactory.decodeStream(image).width)
                }
            }
            // endregion
        }
    }
}
