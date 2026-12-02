package com.example.duskmvx.catalog.servicenotification

import android.app.NotificationManager
import android.media.AudioAttributes
import android.net.Uri
import com.lzq.dawn.util.notification.ChannelConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 用非默认声音 URI 与 USAGE_ALARM 属性验证 setSound 的真实可观察效果。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ServiceNotificationApplication::class)
class ChannelConfigNonDefaultSoundTest {
    @Test
    fun nonDefaultSoundAndAlarmUsageAreApplied() {
        val fixture = ServiceNotificationFixture()
        try {
            val channelId = fixture.app.packageName + ".catalog.service-notification.channel.nondefault"
            fixture.ownChannel(channelId)
            val config = ChannelConfig(channelId, "非默认声音", NotificationManager.IMPORTANCE_LOW)
            val sound = Uri.parse("content://settings/system/alarm_alert")
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            config.setSound(sound, attributes)
            val channel = config.notificationChannel!!
            assertEquals(sound, channel.sound)
            assertEquals(AudioAttributes.USAGE_ALARM, channel.audioAttributes.usage)
            assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, channel.audioAttributes.contentType)
        } finally {
            fixture.close()
        }
    }
}
