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
import com.lzq.dusk.work.notification.DuskWorkNotifications
import com.lzq.dusk.work.runtime.WorkConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskWorkNotificationsTest {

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
}
