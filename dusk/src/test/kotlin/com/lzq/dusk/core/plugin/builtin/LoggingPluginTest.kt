/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:35
 * @version 2.0.0
 * @description: 日志插件测试
 *
 * 覆盖级别过滤、自定义出口、默认不落盘、显式开启落盘与回滚静默。
 */
package com.lzq.dusk.core.plugin.builtin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.support.TestPluginContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LoggingPluginTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var application: Application
    private lateinit var container: DuskContainer

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        container = DuskContainer()
        DuskContainer.replaceForTesting(container)
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    @Test
    fun levelFilteringAndCustomSinkWork() {
        val received = mutableListOf<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            minLevel = LogLevel.INFO
            sink { level, _, message, _ -> received += "${level.name}:$message" }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.d("调试")
        DuskLog.i("信息")
        DuskLog.e("错误")

        assertEquals(listOf("INFO:信息", "ERROR:错误"), received)
    }

    @Test
    fun enabledFollowsCoreDebugByDefault() {
        container.isDebug = true
        LoggingPlugin.install(TestPluginContext(application, container), LoggingConfig().apply { consoleEnabled = false })

        assertTrue(DuskLog.isEnabled)

        val disabledContainer = DuskContainer()
        DuskContainer.replaceForTesting(disabledContainer)
        disabledContainer.isDebug = false
        LoggingPlugin.install(TestPluginContext(application, disabledContainer), LoggingConfig())
        assertFalse(DuskLog.isEnabled)
    }

    @Test
    fun defaultConfigurationNeverWritesToDisk() {
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            file { directory = tempFolder.root }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.e("默认不落盘")

        assertTrue(tempFolder.root.listFiles().orEmpty().none { it.isFile })
    }

    @Test
    fun fileSinkWritesOnlyWhenExplicitlyEnabled() {
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            file {
                enabled = true
                directory = tempFolder.root
                minLevel = LogLevel.ERROR
                prefix = "dusk"
            }
        }

        LoggingPlugin.install(TestPluginContext(application, container), config)
        DuskLog.w("低于文件级别")
        DuskLog.e("需要落盘")

        val files = tempFolder.root.listFiles().orEmpty().filter { it.isFile }
        assertEquals(1, files.size)
        val text = files.first().readText()
        assertTrue(text.contains("需要落盘"))
        assertFalse(text.contains("低于文件级别"))
    }

    @Test
    fun rollbackRestoresSilentLogging() {
        val context = TestPluginContext(application, container)
        val received = mutableListOf<String>()
        val config = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, message, _ -> received += message }
        }

        LoggingPlugin.install(context, config)
        DuskLog.e("安装后可见")
        context.rollbacks.forEach { it() }
        DuskLog.e("回滚后不可见")

        assertFalse(DuskLog.isEnabled)
        assertEquals(listOf("安装后可见"), received)
    }
}
