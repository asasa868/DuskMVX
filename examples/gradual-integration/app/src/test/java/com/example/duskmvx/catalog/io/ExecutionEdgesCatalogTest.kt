package com.example.duskmvx.catalog.io

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DhcpInfo
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.execution.thread.*
import com.lzq.dawn.util.execution.shell.*
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.log.*
import com.lzq.dawn.util.network.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileFilter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立消费者中验证公开工具行为，不访问用户数据。
 */
class ExecutionEdgesCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun commandResultUsesAllConstructorFields() {
        val result = CommandResult(7, "输出", "错误")
        assertEquals(7, result.result)
        assertEquals("result: 7\nsuccessMsg: 输出\nerrorMsg: 错误", result.toString())
        result.result = 0
        assertEquals(0, result.result)
        assertTrue(result.toString().startsWith("result: 0"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun simpleTaskDefaultHooksWriteExpectedDiagnostics() {
        val delivered = AtomicReference<String>()
        val task = object : SimpleTask<String>() {
            override fun doInBackground(): String = "结果"
            override fun onSuccess(result: String) { delivered.set(result) }
        }
        ShadowLog.clear()
        task.onFail(IllegalStateException("目录失败"))
        assertTrue(ShadowLog.getLogsForTag("ThreadUtils").any { it.type == Log.ERROR && it.throwable?.message == "目录失败" })
        task.setDeliver(Executor { it.run() })
        task.cancel(false)
        assertTrue(task.isCanceled)
        assertTrue(ShadowLog.getLogsForTag("ThreadUtils").any { it.msg.startsWith("onCancel:") })
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun protectedEndHookRemovesOnlyCurrentTask() {
        val task = CancellationProbe()
        val other = CancellationProbe()
        val pool = Executors.newSingleThreadExecutor()
        try {
            ThreadUtils.TASK_POOL_MAP[task] = pool
            ThreadUtils.TASK_POOL_MAP[other] = pool
            task.setSchedule(true)
            task.setSchedule(false)
            task.finishForContract()
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(other))
        } finally {
            task.cancel(false)
            other.cancel(false)
            pool.shutdownNow()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun rawPoolExecutesAndReleasesOwnedWorker() {
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY) as ThreadPoolExecutor4Util
        val done = CountDownLatch(1)
        val actual = AtomicInteger()
        try {
            pool.execute { actual.set(42); done.countDown() }
            assertTrue(done.await(2, TimeUnit.SECONDS))
            assertEquals(42, actual.get())
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun threadConstantsAndDefaultDeliverHaveConcreteBehavior() {
        assertEquals(Runtime.getRuntime().availableProcessors(), ThreadUtils.CPU_COUNT)
        assertTrue(ThreadUtils.isMainThread)
        val value = AtomicInteger()
        ThreadUtils.globalDeliver.execute { value.set(3) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(3, value.get())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun emptyLogContainerHasIndependentInstances() {
        val first = LogClass()
        val second = LogClass()
        assertNotSame(first, second)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun successfulRunnableMustNotReportAfterExecuteNullFailure() {
        ShadowLog.clear()
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        val threads = CopyOnWriteArrayList<Thread>()
        val originalFactory = (pool as ThreadPoolExecutor).threadFactory
        pool.threadFactory = ThreadFactory { command ->
            originalFactory.newThread(command).also { threads.add(it) }
        }
        try {
            assertEquals(42, pool.submit(Callable { 42 }).get(2, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
            threads.forEach { it.join(2000L); assertFalse(it.isAlive) }
        }
        assertEquals(emptyList<Throwable>(), ShadowLog.getLogsForTag("ThreadUtils").mapNotNull { it.throwable })
    }
}
