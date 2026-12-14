/**
 * @projectName com.example.dusk.consumer25
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.5.0
 * @description: 2.4 公开契约的外部消费单元测试
 *
 * 覆盖容灾策略、图片压缩参数、通知渠道声明与推送消息模型的默认值与边界，
 * 全部为纯 JVM 用例，不依赖 Android 框架。
 */
package com.example.dusk.consumer25

import com.lzq.dusk.core.notification.DuskNotificationChannelSpec
import com.lzq.dusk.core.notification.DuskNotificationImportance
import com.lzq.dusk.media.image.DuskExif
import com.lzq.dusk.media.image.DuskImageCompressOptions
import com.lzq.dusk.media.image.DuskImageFormat
import com.lzq.dusk.network.failover.DuskFailoverFailure
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.push.event.DuskPushMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class Runtime24SampleTest {
    @Test
    fun failoverPolicyKeepsDeclaredOrderAndRejectsSingleAttempt() {
        val policy = FailoverSample.policy()

        assertEquals(listOf("https://backup.example.com/"), policy.backupBaseUrls)
        assertEquals(
            setOf(DuskFailoverFailure.CONNECT, DuskFailoverFailure.TIMEOUT, DuskFailoverFailure.DNS),
            policy.failureTypes,
        )
        assertEquals(60_000L, policy.cooldownMillis)
        assertEquals(30_000L, policy.probeIntervalMillis)
        assertEquals("Idempotency-Key", policy.idempotencyHeader)

        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(backupBaseUrls = listOf("https://backup.example.com/"), maxAttempts = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(backupBaseUrls = emptyList())
        }
    }

    @Test
    fun imageCompressOptionsUseSafeDefaultsAndRejectInvalidRange() {
        val options = DuskImageCompressOptions()

        assertEquals(2048, options.maxDimension)
        assertEquals(85, options.quality)
        assertEquals(DuskImageFormat.JPEG, options.format)

        assertThrows(IllegalArgumentException::class.java) { DuskImageCompressOptions(quality = 0) }
        assertThrows(IllegalArgumentException::class.java) { DuskImageCompressOptions(maxDimension = 0) }
    }

    @Test
    fun notificationSpecRejectsBlankIdentity() {
        val spec = DuskNotificationChannelSpec(
            id = "consumer25_message",
            name = "消息",
            importance = DuskNotificationImportance.HIGH,
        )
        assertEquals("consumer25_message", spec.id)
        assertEquals(true, spec.vibration)
        assertEquals(false, spec.lights)

        assertThrows(IllegalArgumentException::class.java) {
            DuskNotificationChannelSpec(id = " ", name = "消息", importance = DuskNotificationImportance.LOW)
        }
    }

    @Test
    fun pushMessageAndExifKeepOptionalFieldsNullable() {
        val message = DuskPushMessage(channelId = "consumer25-demo")
        assertNull(message.title)
        assertNull(message.clickUri)
        assertEquals(emptyMap<String, String>(), message.data)

        val exif = DuskExif(orientation = 1, width = 10, height = 20, dateTime = null, latitude = null, longitude = null)
        assertNull(exif.dateTime)
        assertNull(exif.latitude)
    }
}
