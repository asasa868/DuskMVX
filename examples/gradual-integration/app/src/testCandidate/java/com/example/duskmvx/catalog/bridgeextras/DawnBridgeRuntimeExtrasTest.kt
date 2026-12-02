package com.example.duskmvx.catalog.bridgeextras

import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.duskmvx.catalog.activitystate.ActivityStateTestApplication
import com.example.duskmvx.catalog.io.IoCatalogTestBase
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationApplication
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationFixture
import com.example.duskmvx.catalog.servicenotification.ServiceNotificationTargetService
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowMediaScannerConnection
import org.robolectric.util.ReflectionHelpers

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 验证 DawnBridge 尚未覆盖的线程、进程、环境、包、命令与扫描代理。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = ActivityStateTestApplication::class)
class DawnBridgeRuntimeExtrasTest : IoCatalogTestBase() {
    /** 真正提交到隔离缓存池，验证返回任务、成功值、唯一交付与终态清理。 */
    @Test
    fun doAsyncReturnsSameTaskAndDeliversOneSuccessfulResult() {
        val delivered = CountDownLatch(1)
        val cleaned = CountDownLatch(1)
        val callbackCount = AtomicInteger()
        val result = AtomicReference<Int>()
        val consumer = object : DawnBridge.Consumer<Int> {
            override fun accept(value: Int) {
                result.set(value)
                callbackCount.incrementAndGet()
                delivered.countDown()
            }
        }
        val task = object : DawnBridge.Task<Int>(consumer) {
            override fun doInBackground(): Int = 42
        }
        task.setDeliver(Executor { delivery ->
            try { delivery.run() } finally { cleaned.countDown() }
        })

        withOwnedCachedPool {
            try {
                val returned = DawnBridge.doAsync(task)

                assertSame(task, returned)
                assertTrue("异步任务必须在截止时间内完成", delivered.await(2, TimeUnit.SECONDS))
                assertEquals(42, result.get())
                assertEquals(1, callbackCount.get())
                assertTrue(task.isDone)
                assertTrue("成功任务必须完成终态清理", cleaned.await(2, TimeUnit.SECONDS))
            } finally {
                task.cancel(true)
            }
        }
    }

    /** 后台固定故障只能交付同一失败对象一次，不能误报成功或取消。 */
    @Test
    fun doAsyncDeliversTheOriginalFailureOnceAndCleansTheTask() {
        val expected = IllegalStateException("固定后台失败")
        val delivered = CountDownLatch(1)
        val cleaned = CountDownLatch(1)
        val successes = AtomicInteger()
        val failures = AtomicInteger()
        val cancellations = AtomicInteger()
        val failure = AtomicReference<Throwable>()
        val task = object : DawnBridge.Task<Int>(object : DawnBridge.Consumer<Int> {
            override fun accept(value: Int) { successes.incrementAndGet() }
        }) {
            override fun doInBackground(): Int = throw expected

            override fun onFail(error: Throwable) {
                failure.set(error)
                failures.incrementAndGet()
                delivered.countDown()
            }

            override fun onCancel() { cancellations.incrementAndGet() }
        }
        task.setDeliver(Executor { delivery ->
            try { delivery.run() } finally { cleaned.countDown() }
        })

        withOwnedCachedPool {
            try {
                val returned = DawnBridge.doAsync(task)

                assertSame(task, returned)
                assertTrue("失败任务必须在截止时间内交付", delivered.await(2, TimeUnit.SECONDS))
                assertSame(expected, failure.get())
                assertEquals(1, failures.get())
                assertEquals(0, successes.get())
                assertEquals(0, cancellations.get())
                assertTrue(task.isDone)
                assertFalse(task.isCanceled)
                assertTrue("失败任务必须完成终态清理", cleaned.await(2, TimeUnit.SECONDS))
            } finally {
                task.cancel(true)
            }
        }
    }

    /** 取消已经进入后台的任务，验证唯一取消交付、停止计算与终态清理。 */
    @Test
    fun doAsyncCancellationStopsWorkWithoutSuccessOrFailureAndCleansTheTask() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val cleaned = CountDownLatch(1)
        val successes = AtomicInteger()
        val failures = AtomicInteger()
        val cancellations = AtomicInteger()
        val task = object : DawnBridge.Task<Int>(object : DawnBridge.Consumer<Int> {
            override fun accept(value: Int) { successes.incrementAndGet() }
        }) {
            override fun doInBackground(): Int {
                entered.countDown()
                try {
                    check(release.await(2, TimeUnit.SECONDS)) { "测试必须在截止时间内释放后台计算" }
                    return 42
                } finally {
                    finished.countDown()
                }
            }

            override fun onFail(error: Throwable) { failures.incrementAndGet() }

            override fun onCancel() {
                cancellations.incrementAndGet()
                cancelled.countDown()
            }
        }
        task.setDeliver(Executor { delivery ->
            try { delivery.run() } finally { cleaned.countDown() }
        })

        withOwnedCachedPool {
            try {
                val returned = DawnBridge.doAsync(task)
                assertSame(task, returned)
                assertTrue("后台任务必须真正开始", entered.await(2, TimeUnit.SECONDS))

                task.cancel(true)

                assertTrue("取消回调必须在截止时间内交付", cancelled.await(2, TimeUnit.SECONDS))
                assertTrue("取消必须使后台计算退出", finished.await(2, TimeUnit.SECONDS))
                assertTrue("取消任务必须完成终态清理", cleaned.await(2, TimeUnit.SECONDS))
                assertEquals(1, cancellations.get())
                assertEquals(0, successes.get())
                assertEquals(0, failures.get())
                assertTrue(task.isCanceled)
                assertTrue(task.isDone)
            } finally {
                release.countDown()
                task.cancel(true)
            }
        }
    }

    /** 只替换当前用例拥有的缓存池入口，最终关闭自有线程并恢复原池引用。 */
    private fun withOwnedCachedPool(block: () -> Unit) {
        val pools = ReflectionHelpers.getStaticField<MutableMap<Int, MutableMap<Int, ExecutorService>>>(
            ThreadUtils::class.java, "TYPE_PRIORITY_POOLS"
        )
        val owned = Executors.newCachedThreadPool()
        val type = ThreadUtils.TYPE_CACHED.toInt()
        val previousGroup: MutableMap<Int, ExecutorService>?
        val previousPool: ExecutorService?
        synchronized(pools) {
            previousGroup = pools[type]
            val group = previousGroup ?: mutableMapOf<Int, ExecutorService>().also { pools[type] = it }
            previousPool = group.put(Thread.NORM_PRIORITY, owned)
        }
        try {
            assertSame(owned, ThreadUtils.cachedPool)
            block()
        } finally {
            owned.shutdownNow()
            try {
                assertTrue("本用例缓存池必须在截止时间内结束", owned.awaitTermination(2, TimeUnit.SECONDS))
                assertTrue(owned.isTerminated)
            } finally {
                synchronized(pools) {
                    if (previousGroup == null) {
                        pools.remove(type)
                    } else if (previousPool == null) {
                        previousGroup.remove(Thread.NORM_PRIORITY)
                    } else {
                        previousGroup[Thread.NORM_PRIORITY] = previousPool
                    }
                    assertSame(previousGroup, pools[type])
                    assertSame(previousPool, pools[type]?.get(Thread.NORM_PRIORITY))
                }
            }
        }
    }

    @Test
    fun execCmdReturnsSuccessCodeAndCapturedOutputForFixedCommand() {
        val result = DawnBridge.execCmd("printf bridge_ok", false)

        assertEquals(0, result.result)
        assertTrue(result.toString().contains("successMsg: bridge_ok"))
    }

    @Test
    fun notifySystemToScanRecordsOnlyTheOwnedExistingFile() {
        val target = fixture("scan.txt", "只扫描自有文件")

        DawnBridge.notifySystemToScan(target)

        assertTrue(ShadowMediaScannerConnection.getSavedPaths().contains(target.absolutePath))
        assertEquals("只扫描自有文件", target.readText())
    }

    @Test
    fun processPropertiesFollowTheControlledForegroundProcess() {
        val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val current = ActivityManager.RunningAppProcessInfo(
            app.packageName,
            Process.myPid(),
            arrayOf(app.packageName)
        ).apply {
            importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
        shadowOf(manager).setProcesses(listOf(current))

        assertEquals(app.packageName, DawnBridge.currentProcessName)
        assertEquals(app.packageName, DawnBridge.foregroundProcessName)
        assertTrue(DawnBridge.isMainProcess)
    }

    @Test
    fun applicationByReflectReturnsTheInitializedConsumerApplication() {
        assertSame(app, DawnBridge.applicationByReflect)
    }

    @Test
    fun packageDebugAndInstallationPropertiesFollowApplicationManagerState() {
        val expectedDebug = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

        assertTrue(DawnBridge.isAppInstalled(app.packageName))
        assertFalse(DawnBridge.isAppInstalled("com.example.duskmvx.bridge.missing"))
        assertFalse(DawnBridge.isAppInstalled(null))
        assertEquals(expectedDebug, DawnBridge.isAppDebug)
    }

    @Test
    fun drawOverlayPropertyMatchesThePlatformSettingsGrant() {
        assertEquals(Settings.canDrawOverlays(app), DawnBridge.isGrantedDrawOverlays)
    }

    @Test
    fun sdCardPropertyTracksMountedAndUnmountedEnvironmentStates() {
        try {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_UNMOUNTED)
            assertFalse(DawnBridge.isSDCardEnableByEnvironment)

            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
            assertTrue(DawnBridge.isSDCardEnableByEnvironment)
        } finally {
            ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        }
    }

    @Test
    fun runOnUiThreadExecutesImmediatelyOnThePausedMainLooper() {
        val values = mutableListOf<Int>()

        DawnBridge.runOnUiThread(Runnable { values += 7 })

        assertEquals(listOf(7), values)
    }

    @Test
    fun runOnUiThreadDelayedWaitsForTheRequestedMainLooperDelay() {
        val values = mutableListOf<Int>()

        DawnBridge.runOnUiThreadDelayed(Runnable { values += 7 }, 25L)
        assertTrue(values.isEmpty())

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(25))

        assertEquals(listOf(7), values)
    }
}

/** 验证需要 API 33 通知与 ActivityManager 夹具的两个 Bridge 代理。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ServiceNotificationApplication::class)
class DawnBridgeServiceNotificationExtrasTest {
    @Test
    fun isServiceRunningReadsTheControlledRunningServiceList() {
        val fixture = ServiceNotificationFixture()
        try {
            val target = ServiceNotificationTargetService::class.java
            val running = ActivityManager.RunningServiceInfo().apply {
                service = ComponentName(fixture.app, target)
            }
            shadowOf(fixture.activityManager).setServices(listOf(running))

            assertTrue(DawnBridge.isServiceRunning(target.name))
            assertFalse(DawnBridge.isServiceRunning("com.example.duskmvx.catalog.MissingService"))

            shadowOf(fixture.activityManager).setServices(emptyList())
            assertFalse(DawnBridge.isServiceRunning(target.name))
        } finally {
            fixture.close()
        }
    }

    @Test
    fun getNotificationCreatesTheOwnedChannelAndAppliesConsumerContent() {
        val fixture = ServiceNotificationFixture()
        try {
            val channelId = fixture.app.packageName + ".catalog.bridge-runtime"
            fixture.ownChannel(channelId)
            val config = ChannelConfig(
                channelId,
                "Bridge运行时通道",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val title = "Bridge标题"
            val body = "Bridge正文"
            val consumer = object : DawnBridge.Consumer<NotificationCompat.Builder?> {
                override fun accept(builder: NotificationCompat.Builder?) {
                    assertNotNull(builder)
                    builder!!.setContentTitle(title).setContentText(body)
                }
            }

            val notification: Notification = DawnBridge.getNotification(config, consumer)

            assertNotNull(fixture.notificationManager.getNotificationChannel(channelId))
            assertEquals(channelId, notification.channelId)
            assertEquals(title, notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertEquals(body, notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        } finally {
            fixture.close()
        }
    }
}
