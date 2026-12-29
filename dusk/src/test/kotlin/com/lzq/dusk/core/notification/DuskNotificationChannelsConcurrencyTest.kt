/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 18:40
 * @version 2.11.5
 * @description: 通知渠道注册表并发创建、查询与重复幂等测试
 */
package com.lzq.dusk.core.notification

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.support.runConcurrently
import org.junit.After
import org.junit.Assert.assertEquals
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
class DuskNotificationChannelsConcurrencyTest {
    private lateinit var application: Application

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

    @Test
    fun concurrentEnsureAndFindCreateAllChannelsIdempotently() {
        val specs = (0 until 8).map { index ->
            DuskNotificationChannelSpec(
                id = "dusk_concurrency_$index",
                name = "并发渠道 $index",
                importance = DuskNotificationImportance.DEFAULT,
            )
        }
        val created = runConcurrently(specs.size, timeoutSeconds = 15) { index ->
            DuskNotificationChannels.ensure(specs[index])
        }
        assertEquals(List(specs.size) { DuskChannelOutcome.CREATED }, created)

        runConcurrently(8, timeoutSeconds = 15) { thread ->
            repeat(20) {
                assertEquals(DuskChannelOutcome.EXISTS, DuskNotificationChannels.ensure(specs[thread]))
                val snapshot = DuskNotificationChannels.find(specs[thread].id)
                assertNotNull("已创建渠道必须可查询", snapshot)
                assertEquals(NotificationManager.IMPORTANCE_DEFAULT, snapshot!!.importance)
                assertEquals(specs[thread].id, snapshot.id)
            }
        }
    }

    @Test
    fun concurrentFirstEnsureForSameChannelReturnsConsistentOutcome() {
        val spec = DuskNotificationChannelSpec(
            id = "dusk_concurrency_shared",
            name = "共享渠道",
            importance = DuskNotificationImportance.HIGH,
        )

        val outcomes = runConcurrently(8, timeoutSeconds = 15) { DuskNotificationChannels.ensure(spec) }

        assertTrue(
            "同一渠道并发首次创建只允许 CREATED/EXISTS，不得误报降级",
            outcomes.all { it == DuskChannelOutcome.CREATED || it == DuskChannelOutcome.EXISTS },
        )
        val snapshot = DuskNotificationChannels.find(spec.id)
        assertNotNull(snapshot)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, snapshot!!.importance)
    }

    @Test
    fun concurrentEnsureDefaultsAndQueriesKeepAllDefaultsAvailable() {
        runConcurrently(8, timeoutSeconds = 15) {
            repeat(5) {
                DuskNotificationChannels.ensureDefaults()
                DuskDefaultChannel.entries.forEach { channel ->
                    val expected = DuskNotificationChannels.defaults.getValue(channel)
                    assertNotNull("默认渠道 ${expected.id} 应存在", DuskNotificationChannels.find(expected.id))
                }
            }
        }

        DuskDefaultChannel.entries.forEach { channel ->
            val expected = DuskNotificationChannels.defaults.getValue(channel)
            assertNotNull(DuskNotificationChannels.find(expected.id))
        }
    }

    @Test
    fun concurrentSystemManagerCreateUpdateDeleteKeepsChannelsConsistent() {
        val manager = application.getSystemService(NotificationManager::class.java)
        val prefix = "dusk_manager_${System.nanoTime()}"

        runConcurrently(8, timeoutSeconds = 20) { thread ->
            val id = "${prefix}_$thread"
            repeat(20) { round ->
                manager.createNotificationChannel(
                    NotificationChannel(
                        id,
                        "创建-$thread-$round",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
                val created = manager.getNotificationChannel(id)
                assertNotNull("渠道创建后必须可读取", created)
                assertEquals("创建-$thread-$round", created?.name)

                manager.createNotificationChannel(
                    NotificationChannel(
                        id,
                        "更新-$thread-$round",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = "并发更新-$thread-$round"
                    },
                )
                val updated = manager.getNotificationChannel(id)
                assertNotNull("渠道更新后必须可读取", updated)
                assertEquals("更新-$thread-$round", updated?.name)
                assertEquals("并发更新-$thread-$round", updated?.description)

                manager.deleteNotificationChannel(id)
                assertNull("系统删除后渠道不应残留", manager.getNotificationChannel(id))
            }
        }
    }
}
