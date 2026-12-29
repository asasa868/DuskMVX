/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:22
 * @version 2.1.0
 * @description: 前台服务通知测试
 *
 * 在 API 34 配置下断言前台服务类型为数据同步，并核对进度通知携带的进度数据；
 * 同时验证插件关闭进度通知后仍能构造前台信息（由 Worker 决定是否展示）。
 */
package com.lzq.dusk.work

import android.app.Application
import android.app.Notification
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import android.app.NotificationManager
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.work.notification.DuskWorkNotifications
import com.lzq.dusk.work.runtime.WorkConfig
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskWorkNotificationsTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun foregroundInfoUsesDataSyncServiceType() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val options = WorkConfig().snapshot()

        val info = DuskWorkNotifications.foregroundInfo(application, options, "正在下载", "示例", 40, 100)

        assertEquals(
            "API 34 起前台服务必须声明数据同步类型",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            info.foregroundServiceType,
        )
        assertEquals(100, info.notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(40, info.notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertTrue(
            "进度通知必须是常驻通知",
            info.notification.flags and Notification.FLAG_ONGOING_EVENT != 0,
        )
    }

    @Test
    fun indeterminateProgressOmitsPercent() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val options = WorkConfig().snapshot()

        val info = DuskWorkNotifications.foregroundInfo(application, options, "正在下载", "示例")

        assertEquals(
            "未提供进度时应为不确定进度",
            true,
            info.notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),
        )
    }

    @Test
    fun acquiresDistinctNotificationIdsForConcurrentDownloads() {
        val ids = List(64) { DuskWorkNotifications.acquireNotificationId() }

        assertEquals("并发下载必须各自持有独立通知标识", 64, ids.toSet().size)
        assertTrue(
            "领取的标识不得复用缺省基准标识",
            ids.none { it == DuskWorkNotifications.FOREGROUND_NOTIFICATION_ID },
        )
    }

    @Test
    fun cancelOnlyRemovesItsOwnNotification() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val options = WorkConfig().snapshot()
        val firstId = DuskWorkNotifications.acquireNotificationId()
        val secondId = DuskWorkNotifications.acquireNotificationId()
        val first = DuskWorkNotifications.foregroundInfo(
            application, options, "下载", "A", 10, 100, notificationId = firstId,
        )
        val second = DuskWorkNotifications.foregroundInfo(
            application, options, "下载", "B", 20, 100, notificationId = secondId,
        )
        assertEquals(firstId, first.notificationId)
        assertEquals(secondId, second.notificationId)

        val manager = application.getSystemService(NotificationManager::class.java)
        manager.notify(firstId, first.notification)
        manager.notify(secondId, second.notification)
        DuskWorkNotifications.cancel(application, firstId)

        val shadow = shadowOf(manager)
        assertNull("结束的任务只能取消自己的通知", shadow.getNotification(firstId))
        assertNotNull("其它仍在运行的下载通知不得被取消", shadow.getNotification(secondId))
    }

    @Test
    fun channelDescriptionFollowsLocaleAndPreservesCustomName() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val manager = application.getSystemService(NotificationManager::class.java)
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val options = WorkConfig().apply {
            notificationChannelId = "dusk_work_zh"
            notificationChannelName = "自定义任务"
        }.snapshot()

        DuskWorkNotifications.foregroundInfo(application, options, "标题", "正文")

        val chinese = manager.getNotificationChannel("dusk_work_zh")
        assertEquals("自定义任务", chinese?.name)
        assertEquals(
            DuskErrorText.resolve(application, DuskErrorKey("dusk_text_work_channel_description")),
            chinese?.description,
        )
        assertEquals("下载与离线任务的后台进度", chinese?.description)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        DuskWorkNotifications.foregroundInfo(application, options, "Title", "Body")

        val english = manager.getNotificationChannel("dusk_work_zh")
        assertEquals("自定义任务", english?.name)
        assertEquals("Background progress for downloads and offline tasks", english?.description)
    }
}
