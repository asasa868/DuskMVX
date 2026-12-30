/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:25
 * @version 2.0.0
 * @description: 应用基类测试
 *
 * 覆盖零覆写开箱即用、内存压力转发与配置变化同步。
 */
package com.lzq.dusk

import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.core.plugin.PluginSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(application = DuskApplication::class)
class DuskApplicationTest {
    private lateinit var application: DuskApplication
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        DuskContainer.reset()
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        application = ApplicationProvider.getApplicationContext()
        // 运行环境会在用例前创建应用并执行一次 onCreate，这里复位后显式再执行一次以保证用例独立。
        application.onCreate()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
    }

    @Test
    fun zeroOverrideApplicationInitializesAllDefaults() {
        val snapshot = DuskMVX.snapshot()

        assertTrue(snapshot.isInitialized)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.CORE).source)
        assertEquals(PluginSource.DEFAULT, snapshot.plugins.getValue(BuiltInPluginIds.CRASH).source)
        assertEquals(DuskThemeMode.SYSTEM, DuskContainer.current().appearanceController.themeMode.value)
    }

    @Test
    fun trimMemoryIsForwardedToEventStream() {
        val received = AtomicReference<Int>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val job = scope.launch { received.set(Dusk.memoryTrimEvents.first()) }

        application.onTrimMemory(TEST_TRIM_MEMORY_RUNNING_LOW)

        assertEquals(TEST_TRIM_MEMORY_RUNNING_LOW, received.get())
        job.cancel()
    }

    @Test
    fun configurationChangeUpdatesSystemAppearance() {
        val controller = DuskContainer.current().appearanceController
        val dark = Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES }
        val light = Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_NO }

        application.onConfigurationChanged(dark)
        assertTrue(controller.systemDark.value)

        application.onConfigurationChanged(light)
        assertFalse(controller.systemDark.value)
    }

    private companion object {
        // API 35 起平台常量已弃用，回调等级契约仍为 10；测试用受控常量锁定旧平台行为。
        const val TEST_TRIM_MEMORY_RUNNING_LOW = 10
    }
}
