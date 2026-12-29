/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:08
 * @version 2.1.0
 * @description: 后台能力插件与门面测试
 *
 * 覆盖「安装只冻结配置、首次使用才创建 WorkManager」「关闭插件后门面明确报错」
 * 「回滚清理运行时登记」以及通知渠道懒建。
 */
package com.lzq.dusk.work

import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.work.download.DuskDownloadRequest
import com.lzq.dusk.work.notification.DuskWorkNotifications
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.plugin.WorkPlugin
import com.lzq.dusk.work.runtime.DuskWorkException
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.WorkConfig
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskWorkPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.current().application = application
        // 用测试初始化器接管 WorkManager，断言只关心框架自身的创建行为。
        WorkManagerTestInitHelper.initializeTestWorkManager(application)
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
    }

    @Test
    fun installFreezesOptionsAndCreatesWorkManagerOnlyOnFirstUse() {
        val snapshot = DuskMVX.initialize(application)

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.WORK).state)
        assertTrue(DuskWorkRuntime.isInstalled)
        assertEquals("安装插件不得创建 WorkManager", 0, DuskWorkRuntime.workManagerCreations)

        DuskWork.enqueueOperation(DuskOperationRequest(idempotencyKey = "favorite-1", handlerId = "favorite"))

        assertEquals("首次入队才创建 WorkManager", 1, DuskWorkRuntime.workManagerCreations)
    }

    @Test
    fun disabledConfigSkipsRuntimeAndFacadeThrowsExplicitly() {
        val snapshot = DuskMVX.initialize(application) {
            install(WorkPlugin) { enabled = false }
        }

        assertEquals(PluginInstallState.INSTALLED, snapshot.plugins.getValue(BuiltInPluginIds.WORK).state)
        assertFalse(DuskWorkRuntime.isInstalled)
        assertEquals(0, DuskWorkRuntime.workManagerCreations)

        val error = runCatching {
            DuskWork.enqueueDownload(
                DuskDownloadRequest(
                    url = "https://example.com/a.apk",
                    target = android.net.Uri.parse("content://dusk/target"),
                ),
            )
        }.exceptionOrNull()

        assertTrue("未安装时必须抛出明确异常", error is DuskWorkException)
        val workError = error as DuskWorkException
        assertEquals("dusk_error_work_not_installed", workError.errorKey.value)
        assertTrue("异常信息应提示安装插件", workError.localizedMessage(application).contains("Work 插件未安装"))
    }

    @Test
    fun disabledPluginErrorFollowsAppLanguage() {
        DuskMVX.initialize(application) {
            install(WorkPlugin) { enabled = false }
        }
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))

        val error = runCatching {
            DuskWork.enqueueDownload(
                DuskDownloadRequest(
                    url = "https://example.com/a.apk",
                    target = android.net.Uri.parse("content://dusk/target"),
                ),
            )
        }.exceptionOrNull() as DuskWorkException

        assertEquals("dusk_error_work_not_installed", error.errorKey.value)
        assertEquals(
            "Work plugin is not installed; install WorkPlugin in DuskMVX.initialize or check whether WorkConfig.enabled is false.",
            error.message,
        )
    }

    @Test
    fun registeringHandlerBeforeInstallFails() {
        val error = runCatching {
            DuskWork.registerHandler("favorite") { _ -> Result.success(Unit) }
        }.exceptionOrNull()

        assertTrue(error is DuskWorkException)
        assertTrue(DuskWorkRuntime.handler("favorite") == null)
    }

    @Test
    fun resetClearsFrozenOptionsAndHandlers() {
        DuskMVX.initialize(application)
        DuskWork.registerHandler("favorite") { _ -> Result.success(Unit) }
        assertNotNull(DuskWorkRuntime.handler("favorite"))

        DuskWorkRuntime.reset()

        assertFalse(DuskWorkRuntime.isInstalled)
        assertNull("回滚后不得残留处理器登记", DuskWorkRuntime.handler("favorite"))
        assertEquals(0, DuskWorkRuntime.workManagerCreations)
        assertTrue(
            runCatching { DuskWork.cancel(java.util.UUID.randomUUID()) }.exceptionOrNull() is DuskWorkException,
        )
    }

    @Test
    fun hostCanDelegateConfigurationProviderToFacade() {
        DuskMVX.initialize(application)

        val derived = Configuration.Builder(DuskWork.configuration).build()

        assertNotNull("宿主必须能基于门面配置构建自己的 Configuration", derived)
        assertEquals("读取配置不得创建 WorkManager", 0, DuskWorkRuntime.workManagerCreations)
    }

    @Test
    fun clientProviderIsFrozenIntoSettings() {
        val provider = { OkHttpClient() }

        val options = WorkConfig().apply { clientProvider = provider }.snapshot()

        assertSame("配置冻结后必须保留宿主提供的客户端工厂", provider, options.clientProvider)
    }

    @Test
    fun notificationChannelIsCreatedLazilyOnFirstForegroundInfo() {
        val options = WorkConfig().snapshot()
        val manager = application.getSystemService(NotificationManager::class.java)

        assertNull("安装期不得创建通知渠道", manager.getNotificationChannel(options.notificationChannelId))

        val info = DuskWorkNotifications.foregroundInfo(application, options, "正在下载", "示例", 30, 100)

        assertNotNull(info.notification)
        val channel = manager.getNotificationChannel(options.notificationChannelId)
        assertNotNull("首次展示前台通知时才建渠道", channel)
        assertEquals(options.notificationChannelName, channel?.name)
    }

    @Test
    fun notificationChannelNameDefaultsFollowLocaleAndOverridesStayFixed() {
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val config = WorkConfig()
        assertEquals("后台任务", config.notificationChannelName)
        val options = config.snapshot()
        assertEquals("后台任务", options.notificationChannelName)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals("Background tasks", config.notificationChannelName)
        assertEquals("Background tasks", options.notificationChannelName)

        config.notificationChannelName = "自定义后台任务"
        val custom = config.snapshot()
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals("自定义后台任务", custom.notificationChannelName)
    }
}
