/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 06:25
 * @version 2.4.0
 * @description: 通知渠道管理测试
 *
 * 用 Robolectric 的通知服务替身验证创建、查询、幂等、重要性不可降级、删除重建与分组管理；
 * 应用上下文通过当前容器注入，与生产环境 Core 插件装配路径一致。
 */
package com.lzq.dusk.core.notification

import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskNotificationChannelsTest {
    private lateinit var application: Application

    private val spec = DuskNotificationChannelSpec(
        id = "dusk_test",
        name = "测试渠道",
        importance = DuskNotificationImportance.LOW,
        description = "仅用于测试",
    )

    @Before
    fun setUp() {
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.current().application = application
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
    }

    private fun manager(): NotificationManager = application.getSystemService(NotificationManager::class.java)

    @Test
    fun createsAndFindsChannel() {
        assertEquals(DuskChannelOutcome.CREATED, DuskNotificationChannels.ensure(spec))

        val snapshot = DuskNotificationChannels.find(spec.id)

        assertNotNull(snapshot)
        assertEquals(NotificationManager.IMPORTANCE_LOW, snapshot!!.importance)
        assertEquals(spec.id, snapshot.id)
    }

    @Test
    fun repeatedEnsureIsIdempotent() {
        assertEquals(DuskChannelOutcome.CREATED, DuskNotificationChannels.ensure(spec))
        assertEquals(DuskChannelOutcome.EXISTS, DuskNotificationChannels.ensure(spec))

        DuskNotificationChannels.ensureDefaults()
        DuskNotificationChannels.ensureDefaults()

        DuskDefaultChannel.entries.forEach { channel ->
            val id = DuskNotificationChannels.defaults.getValue(channel).id
            assertNotNull("默认渠道 $channel 必须存在", DuskNotificationChannels.find(id))
        }
    }

    @Test
    fun importanceMismatchIsReportedWithoutModifyingChannel() {
        val high = spec.copy(importance = DuskNotificationImportance.HIGH)
        assertEquals(DuskChannelOutcome.CREATED, DuskNotificationChannels.ensure(high))

        assertEquals(DuskChannelOutcome.IMPORTANCE_LOWERED, DuskNotificationChannels.ensure(spec))

        assertEquals(
            "既有渠道的重要性不得被 ensure 改写",
            NotificationManager.IMPORTANCE_HIGH,
            DuskNotificationChannels.find(spec.id)!!.importance,
        )
    }

    @Test
    fun deleteThenRecreateReportsActualImportance() {
        DuskNotificationChannels.ensure(spec)
        DuskNotificationChannels.delete(spec.id)
        assertNull(DuskNotificationChannels.find(spec.id))

        val upgraded = spec.copy(importance = DuskNotificationImportance.HIGH)
        assertEquals(
            "API 26+ 会恢复同 id 已删除渠道的旧设置，重建不能保证提升重要性",
            DuskChannelOutcome.IMPORTANCE_LOWERED,
            DuskNotificationChannels.ensure(upgraded),
        )
        assertEquals(
            NotificationManager.IMPORTANCE_LOW,
            DuskNotificationChannels.find(spec.id)!!.importance,
        )
    }

    @Test
    fun createsAndDeletesGroup() {
        DuskNotificationChannels.createGroup("dusk_group", "业务分组")
        assertTrue(
            "分组创建后必须能在系统中查询到",
            manager().notificationChannelGroups.any { it.id == "dusk_group" },
        )

        DuskNotificationChannels.deleteGroup("dusk_group")
        assertTrue(
            "分组删除后不得残留",
            manager().notificationChannelGroups.none { it.id == "dusk_group" },
        )
    }

    @Test
    fun channelJoinsCreatedGroup() {
        DuskNotificationChannels.createGroup("dusk_group", "业务分组")
        val grouped = spec.copy(groupId = "dusk_group")

        DuskNotificationChannels.ensure(grouped)

        assertEquals("dusk_group", DuskNotificationChannels.find(spec.id)!!.groupId)
    }

    @Test
    fun defaultChannelTextsResolveByCurrentLocale() {
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val zh = DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MESSAGE)
        assertEquals("消息", zh.name)
        assertEquals("即时消息提醒", zh.description)

        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        val en = DuskNotificationChannels.defaults.getValue(DuskDefaultChannel.MESSAGE)
        assertEquals("Messages", en.name)
        assertEquals("Instant message alerts", en.description)
    }

    @Test
    fun existingChannelTextUpdatesIdempotentlyWithoutChangingImportance() {
        val original = DuskNotificationChannelSpec(
            id = "dusk_update_test",
            name = "中文名称",
            importance = DuskNotificationImportance.LOW,
            description = "中文说明",
            vibration = false,
            lights = true,
        )
        assertEquals(DuskChannelOutcome.CREATED, DuskNotificationChannels.ensure(original))

        val updated = original.copy(name = "English name", description = "English description")
        assertEquals(DuskChannelOutcome.EXISTS, DuskNotificationChannels.ensure(updated))
        assertEquals(DuskChannelOutcome.EXISTS, DuskNotificationChannels.ensure(updated))

        val channel = manager().getNotificationChannel(updated.id)
        assertNotNull(channel)
        assertEquals("English name", channel!!.name.toString())
        assertEquals("English description", channel.description.toString())
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertFalse(channel.shouldVibrate())
        assertTrue(channel.shouldShowLights())

        val higher = updated.copy(importance = DuskNotificationImportance.HIGH, name = "不应写入")
        assertEquals(DuskChannelOutcome.IMPORTANCE_LOWERED, DuskNotificationChannels.ensure(higher))
        assertEquals("English name", manager().getNotificationChannel(updated.id)?.name?.toString())
    }
}
