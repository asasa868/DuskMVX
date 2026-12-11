/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:45
 * @version 2.0.0
 * @description: 崩溃插件测试
 *
 * 覆盖监听器优先执行、前任处理器链式转发、关闭转发以及回滚精准恢复。
 */
package com.lzq.dusk.core.plugin.builtin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.plugin.builtin.CrashConfig
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.support.TestPluginContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrashPluginTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var application: Application
    private lateinit var container: DuskContainer
    private var originalHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        container = DuskContainer()
        DuskContainer.replaceForTesting(container)
        originalHandler = Thread.getDefaultUncaughtExceptionHandler()
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        DuskContainer.reset()
    }

    @Test
    fun listenerRunsBeforeChainingToPreviousHandler() {
        val order = mutableListOf<String>()
        val previous = Thread.UncaughtExceptionHandler { _, _ -> order += "previous" }
        Thread.setDefaultUncaughtExceptionHandler(previous)
        val context = TestPluginContext(application, container)

        CrashPlugin.install(context, CrashConfig().apply {
            enabled = true
            directory = tempFolder.root
            listener = { _, _ -> order += "listener" }
        })

        val handler = Thread.getDefaultUncaughtExceptionHandler()
        val error = IllegalStateException("测试崩溃")
        handler.uncaughtException(Thread.currentThread(), error)

        assertEquals(listOf("listener", "previous"), order)
        val crashFiles = tempFolder.root.listFiles().orEmpty().filter { it.isFile }
        assertEquals(1, crashFiles.size)
        assertTrue(crashFiles.first().readText().contains("测试崩溃"))
    }

    @Test
    fun chainingCanBeDisabled() {
        val order = mutableListOf<String>()
        val previous = Thread.UncaughtExceptionHandler { _, _ -> order += "previous" }
        Thread.setDefaultUncaughtExceptionHandler(previous)
        val context = TestPluginContext(application, container)

        CrashPlugin.install(context, CrashConfig().apply {
            enabled = true
            chainPreviousHandler = false
            listener = { _, _ -> order += "listener" }
        })

        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), IllegalStateException("崩溃"))

        assertEquals(listOf("listener"), order)
    }

    @Test
    fun rollbackRestoresPreviousHandlerExactly() {
        val previous = Thread.UncaughtExceptionHandler { _, _ -> }
        Thread.setDefaultUncaughtExceptionHandler(previous)
        val context = TestPluginContext(application, container)

        CrashPlugin.install(context, CrashConfig().apply { enabled = true })
        assertTrue(Thread.getDefaultUncaughtExceptionHandler() !== previous)

        context.rollbacks.forEach { it() }

        assertSame(previous, Thread.getDefaultUncaughtExceptionHandler())
    }

    @Test
    fun disabledPluginKeepsSystemHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val context = TestPluginContext(application, container)

        CrashPlugin.install(context, CrashConfig().apply { enabled = false })

        assertSame(previous, Thread.getDefaultUncaughtExceptionHandler())
        assertTrue(context.rollbacks.isEmpty())
    }
}
