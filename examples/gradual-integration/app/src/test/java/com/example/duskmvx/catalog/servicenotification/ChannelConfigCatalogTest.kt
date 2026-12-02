package com.example.duskmvx.catalog.servicenotification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.notification.NotificationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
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
 * @description 直接验证公开通道构造、属性、配置链与通知构建结果
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ServiceNotificationApplication::class)
class ChannelConfigCatalogTest {
    @Test
    fun constructorAndNotificationChannelPropertyExposeTheAssignedChannel() {
        val fixture = ServiceNotificationFixture()
        try {
            val config = ChannelConfig("catalog.channel.property", "初始名称", NotificationManager.IMPORTANCE_LOW)
            val original = config.notificationChannel
            assertNotNull(original)
            assertEquals("catalog.channel.property", original!!.id)
            assertEquals("初始名称", original.name)
            assertEquals(NotificationManager.IMPORTANCE_LOW, original.importance)

            val replacement = NotificationChannel(
                "catalog.channel.replacement",
                "替换名称",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            config.notificationChannel = replacement

            assertSame(replacement, config.notificationChannel)
            assertEquals("catalog.channel.replacement", config.notificationChannel!!.id)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun fluentSettersConfigureOwnedChannelAndGetNotificationCreatesIt() {
        val fixture = ServiceNotificationFixture()
        try {
            val channelId = fixture.app.packageName + ".catalog.service-notification.channel"
            val groupId = fixture.app.packageName + ".catalog.service-notification.group"
            fixture.ownChannel(channelId)
            fixture.ownChannelGroup(groupId)
            fixture.notificationManager.createNotificationChannelGroup(
                NotificationChannelGroup(groupId, "受控服务通知组")
            )
            val config = ChannelConfig(channelId, "原始名称", NotificationManager.IMPORTANCE_LOW)
            var chain = config

            chain = chain.setBypassDnd(true)
            assertSame(config, chain)
            chain = chain.setDescription("受控通道描述")
            assertSame(config, chain)
            chain = chain.setGroup(groupId)
            assertSame(config, chain)
            chain = chain.setImportance(NotificationManager.IMPORTANCE_HIGH)
            assertSame(config, chain)
            chain = chain.setLightColor(0xff336699.toInt())
            assertSame(config, chain)
            chain = chain.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE)
            assertSame(config, chain)
            chain = chain.setName("固定通道名称")
            assertSame(config, chain)
            chain = chain.setShowBadge(false)
            assertSame(config, chain)
            val sound = Uri.parse("content://settings/system/notification_sound")
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            chain = chain.setSound(sound, audioAttributes)
            assertSame(config, chain)
            val vibration = longArrayOf(0L, 120L, 80L, 240L)
            chain = chain.setVibrationPattern(vibration)
            assertSame(config, chain)
            assertSame(config, chain)

            val configured = config.notificationChannel!!
            assertTrue(configured.canBypassDnd())
            assertEquals("受控通道描述", configured.description)
            assertEquals(groupId, configured.group)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, configured.importance)
            assertEquals(0xff336699.toInt(), configured.lightColor)
            assertEquals(Notification.VISIBILITY_PRIVATE, configured.lockscreenVisibility)
            assertEquals("固定通道名称", configured.name)
            assertFalse(configured.canShowBadge())
            assertEquals(sound, configured.sound)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION, configured.audioAttributes.usage)
            assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, configured.audioAttributes.contentType)
            assertTrue(configured.shouldVibrate())
            assertArrayEquals(vibration, configured.vibrationPattern)

            val title = "服务通知标题"
            val body = "服务通知内容"
            val consumer = object : DawnBridge.Consumer<NotificationCompat.Builder?> {
                override fun accept(builder: NotificationCompat.Builder?) {
                    assertNotNull(builder)
                    builder!!.setContentTitle(title).setContentText(body)
                }
            }
            val notification = NotificationUtils.getNotification(config, consumer)

            val created = fixture.notificationManager.getNotificationChannel(channelId)
            assertNotNull(created)
            assertEquals("固定通道名称", created!!.name)
            assertEquals("受控通道描述", created.description)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, created.importance)
            assertEquals(groupId, created.group)
            assertEquals(channelId, notification.channelId)
            assertEquals(title, notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals(body, notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun defaultCompanionConfigurationIsReadOnlyAndUsesInitializedApplication() {
        val fixture = ServiceNotificationFixture()
        try {
            val companion: ChannelConfig.Companion = ChannelConfig.Companion
            val defaultConfig = companion.DEFAULT_CHANNEL_CONFIG
            val defaultChannel = defaultConfig.notificationChannel

            assertSame(companion, ChannelConfig.Companion)
            assertSame(defaultConfig, ChannelConfig.Companion.DEFAULT_CHANNEL_CONFIG)
            assertNotNull(defaultChannel)
            assertEquals(fixture.app.packageName, defaultChannel!!.id)
            assertEquals(fixture.app.packageName, defaultChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, defaultChannel.importance)
        } finally {
            fixture.close()
        }
    }

    private fun assertArrayEquals(expected: LongArray, actual: LongArray) {
        org.junit.Assert.assertArrayEquals(expected, actual)
    }
}
