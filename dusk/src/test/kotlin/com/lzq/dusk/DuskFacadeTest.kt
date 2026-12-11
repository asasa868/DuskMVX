/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:15
 * @version 2.0.0
 * @description: 全局门面测试
 *
 * 覆盖依赖注册读取、提示条与对话框事件投递、加载态切换以及主题与语言状态。
 */
package com.lzq.dusk

import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.DuskNetworkType
import com.lzq.dusk.core.ui.DuskSnackbarDuration
import com.lzq.dusk.core.ui.DuskThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
class DuskFacadeTest {
    private var defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        DuskContainer.reset()
    }

    @Test
    fun dependencyFacadeDelegatesToContainer() {
        val repository = SampleRepository("宿主")

        Dusk.put(repository)
        Dusk.lazyPut { SampleService("懒加载") }
        Dusk.factory(tag = "factory") { SampleService("工厂") }

        assertSame(repository, Dusk.find<SampleRepository>())
        assertEquals("懒加载", Dusk.find<SampleService>().name)
        assertEquals("工厂", Dusk.find<SampleService>(tag = "factory").name)
        assertTrue(Dusk.findOrNull<SampleRepository>() != null)
        assertTrue(Dusk.remove(SampleRepository::class))
        assertFalse(Dusk.remove(SampleRepository::class))
    }

    @Test
    fun snackbarAndDialogAreDeliveredAsDataEvents() {
        val snackbar = AtomicReference<com.lzq.dusk.core.ui.DuskSnackbarRequest>()
        val dialog = AtomicReference<com.lzq.dusk.core.ui.DuskDialogRequest>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val snackbarJob: Job = scope.launch { snackbar.set(Dusk.container().overlayController.snackbarEvents.first()) }
        val dialogJob: Job = scope.launch { dialog.set(Dusk.container().overlayController.dialogEvents.first()) }

        Dusk.snackbar("保存成功", actionLabel = "撤销", duration = DuskSnackbarDuration.LONG)
        Dusk.dialog("确认删除？", title = "提示", confirmLabel = "删除", dismissLabel = "取消")

        assertEquals("保存成功", snackbar.get().message)
        assertEquals("撤销", snackbar.get().actionLabel)
        assertEquals(DuskSnackbarDuration.LONG, snackbar.get().duration)
        assertEquals("确认删除？", dialog.get().message)
        assertEquals("提示", dialog.get().title)
        assertTrue(dialog.get().cancellable)
        snackbarJob.cancel()
        dialogJob.cancel()
    }

    @Test
    fun loadingStateTogglesThroughFacade() {
        assertFalse(Dusk.container().overlayController.loadingState.value.isLoading)

        Dusk.showLoading("正在提交")
        assertTrue(Dusk.container().overlayController.loadingState.value.isLoading)
        assertEquals("正在提交", Dusk.container().overlayController.loadingState.value.message)

        Dusk.dismissLoading()
        assertFalse(Dusk.container().overlayController.loadingState.value.isLoading)
        assertNull(Dusk.container().overlayController.loadingState.value.message)
    }

    @Test
    fun themeAndLocaleStatesFollowHostIntent() {
        assertEquals(DuskThemeMode.SYSTEM, Dusk.themeMode.value)

        Dusk.setThemeMode(DuskThemeMode.DARK)
        assertEquals(DuskThemeMode.DARK, Dusk.themeMode.value)

        Dusk.setLocale("zh-CN")
        assertEquals("zh-CN", Dusk.localeTag.value)
        assertEquals("zh-CN", Locale.getDefault().toLanguageTag())

        Dusk.setLocale(null)
        assertNull(Dusk.localeTag.value)
    }

    @Test
    fun networkAndForegroundStatesComeFromContainer() {
        assertFalse(Dusk.isConnected.value)
        assertFalse(Dusk.isAppForeground.value)
        assertEquals(DuskNetworkType.UNKNOWN, Dusk.container().networkMonitor.networkType.value)
    }

    /** 测试用仓库类型。 */
    private class SampleRepository(val owner: String)

    /** 测试用服务类型。 */
    private class SampleService(val name: String)
}
