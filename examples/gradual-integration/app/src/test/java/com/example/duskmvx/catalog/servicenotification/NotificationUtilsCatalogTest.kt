package com.example.duskmvx.catalog.servicenotification

import android.app.Notification
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.notification.NotificationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author Codex
 * @date 2026-11-29
 * @version 1.0
 * @description 在 API 33 权限沙箱中直接验证通知发布、查询与撤销
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ServiceNotificationApplication::class)
class NotificationUtilsCatalogTest {
    @Test
    fun notificationPermissionGrantPublishesAllFourOverloadsWithFixedContent() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.grantPostNotifications()
            fixture.setNotificationsEnabled(true)
            fixture.ownDefaultChannelIfMissing(fixture.app.packageName)
            val customChannel = ownedChannel(fixture, "notify-granted")

            fixture.ownNotification(null, 2731)
            NotificationUtils.notify(2731, notificationContent("默认通知", "无标签默认通道"))
            val directNotification2731 = requireNotNull(fixture.notificationShadow.getNotification(2731))
            assertEquals(fixture.app.packageName, directNotification2731.channelId)
            assertEquals("默认通知", directNotification2731.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("无标签默认通道", directNotification2731.extras.getCharSequence(Notification.EXTRA_TEXT).toString())

            fixture.ownNotification("tag-default", 2732)
            NotificationUtils.notify("tag-default", 2732, notificationContent("标签通知", "标签默认通道"))
            val directNotification2732 = requireNotNull(fixture.notificationShadow.getNotification("tag-default", 2732))
            assertEquals(fixture.app.packageName, directNotification2732.channelId)
            assertEquals("标签通知", directNotification2732.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("标签默认通道", directNotification2732.extras.getCharSequence(Notification.EXTRA_TEXT).toString())

            fixture.ownNotification(null, 2733)
            NotificationUtils.notify(2733, customChannel, notificationContent("自有通道", "无标签自有配置"))
            val directNotification2733 = requireNotNull(fixture.notificationShadow.getNotification(2733))
            assertEquals(customChannel.notificationChannel!!.id, directNotification2733.channelId)
            assertEquals("自有通道", directNotification2733.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("无标签自有配置", directNotification2733.extras.getCharSequence(Notification.EXTRA_TEXT).toString())

            fixture.ownNotification("tag-custom", 2734)
            NotificationUtils.notify(
                "tag-custom",
                2734,
                customChannel,
                notificationContent("标签自有通道", "标签与自有配置")
            )
            val directNotification2734 = requireNotNull(fixture.notificationShadow.getNotification("tag-custom", 2734))
            assertEquals(customChannel.notificationChannel!!.id, directNotification2734.channelId)
            assertEquals("标签自有通道", directNotification2734.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals("标签与自有配置", directNotification2734.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun notificationPermissionDenialLeavesEachNotifyOverloadUnposted() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.denyPostNotifications()
            fixture.setNotificationsEnabled(true)
            fixture.ownDefaultChannelIfMissing(fixture.app.packageName)
            val customChannel = ownedChannel(fixture, "notify-denied")

            fixture.ownNotification(null, 2741)
            NotificationUtils.notify(2741, notificationContent("拒绝默认", "不应出现"))
            assertNull(fixture.notificationShadow.getNotification(2741))

            fixture.ownNotification("denied-default", 2742)
            NotificationUtils.notify("denied-default", 2742, notificationContent("拒绝标签", "不应出现"))
            assertNull(fixture.notificationShadow.getNotification("denied-default", 2742))

            fixture.ownNotification(null, 2743)
            NotificationUtils.notify(2743, customChannel, notificationContent("拒绝自有", "不应出现"))
            assertNull(fixture.notificationShadow.getNotification(2743))

            fixture.ownNotification("denied-custom", 2744)
            NotificationUtils.notify(
                "denied-custom",
                2744,
                customChannel,
                notificationContent("拒绝标签自有", "不应出现")
            )
            assertNull(fixture.notificationShadow.getNotification("denied-custom", 2744))
            assertNull(fixture.notificationManager.getNotificationChannel(customChannel.notificationChannel!!.id))
            assertNull(fixture.notificationManager.getNotificationChannel(fixture.app.packageName))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun cancelByTagAndIdRemovesOnlyTheMatchingTaggedNotification() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.grantPostNotifications()
            fixture.setNotificationsEnabled(true)
            fixture.ownDefaultChannelIfMissing(fixture.app.packageName)
            val customChannel = ownedChannel(fixture, "cancel-tag")
            fixture.ownNotification(null, 2751)
            fixture.ownNotification("remove-tag", 2751)
            fixture.ownNotification("keep-tag", 2751)
            NotificationUtils.notify(2751, notificationContent("无标签保留", "固定通知"))
            NotificationUtils.notify("remove-tag", 2751, customChannel, notificationContent("待撤销", "固定通知"))
            NotificationUtils.notify("keep-tag", 2751, customChannel, notificationContent("带标签保留", "固定通知"))
            assertNotNull(fixture.notificationShadow.getNotification(2751))
            assertNotNull(fixture.notificationShadow.getNotification("remove-tag", 2751))
            assertNotNull(fixture.notificationShadow.getNotification("keep-tag", 2751))

            NotificationUtils.cancel("remove-tag", 2751)

            assertNotNull(fixture.notificationShadow.getNotification(2751))
            assertNull(fixture.notificationShadow.getNotification("remove-tag", 2751))
            assertNotNull(fixture.notificationShadow.getNotification("keep-tag", 2751))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun cancelByIdRemovesOnlyTheUntaggedNotificationWithThatId() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.grantPostNotifications()
            fixture.setNotificationsEnabled(true)
            fixture.ownDefaultChannelIfMissing(fixture.app.packageName)
            val customChannel = ownedChannel(fixture, "cancel-id")
            fixture.ownNotification(null, 2752)
            fixture.ownNotification("tagged-same-id", 2752)
            NotificationUtils.notify(2752, notificationContent("无标签待撤销", "固定通知"))
            NotificationUtils.notify(
                "tagged-same-id",
                2752,
                customChannel,
                notificationContent("带标签保留", "固定通知")
            )
            assertNotNull(fixture.notificationShadow.getNotification(2752))
            assertNotNull(fixture.notificationShadow.getNotification("tagged-same-id", 2752))

            NotificationUtils.cancel(2752)

            assertNull(fixture.notificationShadow.getNotification(2752))
            assertNotNull(fixture.notificationShadow.getNotification("tagged-same-id", 2752))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun cancelAllRemovesEveryNotificationCreatedInThisSandbox() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.grantPostNotifications()
            fixture.setNotificationsEnabled(true)
            assertTrue(fixture.notificationShadow.allNotifications.isEmpty())
            fixture.ownDefaultChannelIfMissing(fixture.app.packageName)
            val customChannel = ownedChannel(fixture, "cancel-all")
            fixture.ownNotification("owned-a", 2761)
            fixture.ownNotification("owned-b", 2762)
            fixture.ownNotification(null, 2763)
            NotificationUtils.notify("owned-a", 2761, customChannel, notificationContent("自有一", "固定通知"))
            NotificationUtils.notify("owned-b", 2762, customChannel, notificationContent("自有二", "固定通知"))
            NotificationUtils.notify(2763, notificationContent("无标签自有", "固定通知"))
            assertNotNull(fixture.notificationShadow.getNotification("owned-a", 2761))
            assertNotNull(fixture.notificationShadow.getNotification("owned-b", 2762))
            assertNotNull(fixture.notificationShadow.getNotification(2763))

            NotificationUtils.cancelAll()

            assertNull(fixture.notificationShadow.getNotification("owned-a", 2761))
            assertNull(fixture.notificationShadow.getNotification("owned-b", 2762))
            assertNull(fixture.notificationShadow.getNotification(2763))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun areNotificationsEnabledReportsTheControlledApplicationSetting() {
        val fixture = ServiceNotificationFixture()
        try {
            fixture.setNotificationsEnabled(true)
            assertTrue(NotificationUtils.areNotificationsEnabled())

            fixture.setNotificationsEnabled(false)
            assertFalse(NotificationUtils.areNotificationsEnabled())
        } finally {
            fixture.close()
        }
    }

    private fun ownedChannel(fixture: ServiceNotificationFixture, suffix: String): ChannelConfig {
        val id = fixture.app.packageName + ".catalog.service-notification." + suffix
        fixture.ownChannel(id)
        return ChannelConfig(id, "受控通知通道", NotificationManager.IMPORTANCE_DEFAULT)
    }

    private fun notificationContent(title: String, body: String): DawnBridge.Consumer<NotificationCompat.Builder?> =
        object : DawnBridge.Consumer<NotificationCompat.Builder?> {
            override fun accept(builder: NotificationCompat.Builder?) {
                assertNotNull(builder)
                builder!!.setContentTitle(title).setContentText(body)
            }
        }

}
