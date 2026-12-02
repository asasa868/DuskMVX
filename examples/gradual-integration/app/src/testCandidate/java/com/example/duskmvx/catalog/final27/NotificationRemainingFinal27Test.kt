package com.example.duskmvx.catalog.final27

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.notification.NotificationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T19:45:00+08:00
 * @version 1.0.0
 * @description NotificationUtils 重要性常量、通道通知构建、按标签发布、取消全部通知与通知栏可见性入口的外部消费者示例。
 *
 * 前置条件：消费者声明 POST_NOTIFICATIONS 权限并在用例前授予；Robolectric API 28 宿主。
 * 限制：通知栏展开依赖系统私有接口，测试只断言调用不抛异常；不验证真实状态栏视觉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class NotificationRemainingFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() {
        DawnBridge.init(app, true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test fun importanceConstantsMatchPlatformValues() {
        assertEquals(NotificationManager.IMPORTANCE_UNSPECIFIED, NotificationUtils.IMPORTANCE_UNSPECIFIED)
        assertEquals(NotificationManager.IMPORTANCE_NONE, NotificationUtils.IMPORTANCE_NONE)
        assertEquals(NotificationManager.IMPORTANCE_MIN, NotificationUtils.IMPORTANCE_MIN)
        assertEquals(NotificationManager.IMPORTANCE_LOW, NotificationUtils.IMPORTANCE_LOW)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, NotificationUtils.IMPORTANCE_DEFAULT)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, NotificationUtils.IMPORTANCE_HIGH)
    }

    @Test fun getNotificationBuildsOnTheConfiguredChannel() {
        val consumer = object : DawnBridge.Consumer<androidx.core.app.NotificationCompat.Builder?> {
            override fun accept(t: androidx.core.app.NotificationCompat.Builder?) {
                t?.setContentTitle("final27")
            }
        }
        val notification: Notification = NotificationUtils.getNotification(ChannelConfig.DEFAULT_CHANNEL_CONFIG, consumer)
        assertEquals(DawnBridge.app.packageName, notification.channelId)
        assertEquals("final27", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    @Test fun notifyPublishesTaggedNotificationAndCancelAllClearsIt() {
        val config = ChannelConfig("final27-channel", "final27", NotificationUtils.IMPORTANCE_LOW)
        val consumer = object : DawnBridge.Consumer<androidx.core.app.NotificationCompat.Builder?> {
            override fun accept(t: androidx.core.app.NotificationCompat.Builder?) {
                t?.setContentTitle("final27")
            }
        }
        NotificationUtils.notify("final27", 7, config, consumer)
        val manager = app.getSystemService(NotificationManager::class.java)
        val published = shadowOf(manager).getNotification("final27", 7)
        assertNotNull(published)
        assertEquals("final27", published.extras.getCharSequence(Notification.EXTRA_TITLE))
        NotificationUtils.cancelAll()
        assertNull(shadowOf(manager).getNotification("final27", 7))
    }

    @Test fun notificationBarVisibilityInvocationDoesNotThrow() {
        var failure: Throwable? = null
        try {
            NotificationUtils.setNotificationBarVisibility(true)
            NotificationUtils.setNotificationBarVisibility(false)
        } catch (error: Throwable) {
            failure = error
        }
        assertNull(failure)
    }
}
