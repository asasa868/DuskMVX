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
class ThreadCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun uiInlineDelivery() {
        val values = mutableListOf<Int>()
        ThreadUtils.runOnUiThread(Runnable { values.add(7) })
        assertEquals(listOf(7), values)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun uiDelayedDelivery() {
        val values = mutableListOf<Int>()
        ThreadUtils.runOnUiThreadDelayed(Runnable { values.add(7) }, 25L)
        assertTrue(values.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(25))
        assertEquals(listOf(7), values)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFixedPoolOverload3() {
        val pool = ThreadUtils.getFixedPool(1)
        assertEquals(1, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getFixedPoolOverload4() {
        val pool = ThreadUtils.getFixedPool(1, Thread.NORM_PRIORITY)
        assertEquals(1, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getSinglePoolOverload5() {
        val pool = ThreadUtils.getSinglePool(Thread.NORM_PRIORITY)
        assertEquals(1, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getCachedPoolOverload6() {
        val pool = ThreadUtils.getCachedPool(Thread.NORM_PRIORITY)
        assertEquals(0, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getIoPoolOverload7() {
        val pool = ThreadUtils.getIoPool(Thread.NORM_PRIORITY)
        assertEquals(2 * Runtime.getRuntime().availableProcessors() + 1, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getCpuPoolOverload8() {
        val pool = ThreadUtils.getCpuPool(Thread.NORM_PRIORITY)
        assertEquals(Runtime.getRuntime().availableProcessors() + 1, (pool as ThreadPoolExecutor).corePoolSize)
        assertEquals(Thread.NORM_PRIORITY, pool.threadFactory.newThread(Runnable { check(true) }).priority)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedOverload9() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixed(1, task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedOverload10() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixed(1, task, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedWithDelayOverload11() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedWithDelay(1, task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedWithDelayOverload12() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedWithDelay(1, task, 10L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedAtFixRateOverload13() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedAtFixRate(1, task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedAtFixRateOverload14() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedAtFixRate(1, task, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedAtFixRateOverload15() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedAtFixRate(1, task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByFixedAtFixRateOverload16() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByFixedAtFixRate(1, task, 10L, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleOverload17() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingle(task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleOverload18() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingle(task, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleWithDelayOverload19() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleWithDelay(task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleWithDelayOverload20() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleWithDelay(task, 10L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleAtFixRateOverload21() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleAtFixRate(task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleAtFixRateOverload22() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleAtFixRate(task, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleAtFixRateOverload23() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeBySingleAtFixRateOverload24() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeBySingleAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedOverload25() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCached(task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedOverload26() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCached(task, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedWithDelayOverload27() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedWithDelay(task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedWithDelayOverload28() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedWithDelay(task, 10L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedAtFixRateOverload29() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedAtFixRate(task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedAtFixRateOverload30() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedAtFixRate(task, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedAtFixRateOverload31() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCachedAtFixRateOverload32() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCachedAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoOverload33() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIo(task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoOverload34() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIo(task, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoWithDelayOverload35() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoWithDelay(task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoWithDelayOverload36() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoWithDelay(task, 10L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoAtFixRateOverload37() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoAtFixRate(task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoAtFixRateOverload38() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoAtFixRate(task, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoAtFixRateOverload39() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByIoAtFixRateOverload40() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByIoAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuOverload41() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpu(task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuOverload42() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpu(task, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuWithDelayOverload43() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuWithDelay(task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuWithDelayOverload44() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuWithDelay(task, 10L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuAtFixRateOverload45() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuAtFixRate(task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuAtFixRateOverload46() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuAtFixRate(task, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuAtFixRateOverload47() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCpuAtFixRateOverload48() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCpuAtFixRate(task, 10L, 20L, TimeUnit.MILLISECONDS, Thread.NORM_PRIORITY)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCustomOverload49() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCustom(pool, task)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(pool.dispatched.await(2, TimeUnit.SECONDS))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCustomWithDelayOverload50() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCustomWithDelay(pool, task, 10L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(pool.dispatched.await(2, TimeUnit.SECONDS))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCustomAtFixRateOverload51() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCustomAtFixRate(pool, task, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(pool.dispatched.await(2, TimeUnit.SECONDS))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun executeByCustomAtFixRateOverload52() {
        val pool = DispatchObservingExecutor()
        val task = CancellationProbe()
        try {
            ThreadUtils.executeByCustomAtFixRate(pool, task, 10L, 20L, TimeUnit.MILLISECONDS)
            assertTrue(ThreadUtils.TASK_POOL_MAP.containsKey(task))
            assertTrue(pool.dispatched.await(2, TimeUnit.SECONDS))
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
            assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cancelOverload53() {
        val task = CancellationProbe()
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        try {
            ThreadUtils.TASK_POOL_MAP[task] = pool
            ThreadUtils.cancel(task)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cancelOverload54() {
        val task = CancellationProbe()
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        try {
            ThreadUtils.TASK_POOL_MAP[task] = pool
            ThreadUtils.cancel(*arrayOf<Task<*>?>(task))
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cancelOverload55() {
        val task = CancellationProbe()
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        try {
            ThreadUtils.TASK_POOL_MAP[task] = pool
            ThreadUtils.cancel(listOf<Task<*>?>(task))
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cancelOverload56() {
        val task = CancellationProbe()
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY)
        try {
            ThreadUtils.TASK_POOL_MAP[task] = pool
            ThreadUtils.cancel(pool)
            assertTrue(task.isCanceled)
            assertEquals(1, task.cancellations.get())
            assertFalse(ThreadUtils.TASK_POOL_MAP.containsKey(task))
        } finally {
            task.cancel(false)
            pool.shutdownNow()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun globalDeliverRestored() {
        val previous = ThreadUtils.globalDeliver
        val direct = Executor { it.run() }
        try {
            ThreadUtils.setDeliver(direct)
            val result = AtomicInteger()
            ThreadUtils.globalDeliver.execute { result.set(9) }
            assertEquals(9, result.get())
        } finally {
            ThreadUtils.setDeliver(previous)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cancelIsIdempotent() {
        val task = CancellationProbe()
        assertFalse(task.isDone)
        assertFalse(task.isCanceled)
        assertSame(task, task.setDeliver(Executor { it.run() }))
        task.cancel(false)
        task.cancel()
        assertTrue(task.isDone)
        assertTrue(task.isCanceled)
        assertEquals(1, task.cancellations.get())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun timeoutCancelsAndCleansTask() {
        val event = CountDownLatch(1)
        val task = CancellationProbe()
        task.setTimeout(25L, object : Task.OnTimeoutListener {
            override fun onTimeout() { event.countDown() }
        })
        val thread = Thread(task)
        try {
            thread.start()
            assertTrue(event.await(2, TimeUnit.SECONDS))
            assertTrue(task.isDone)
            assertTrue(task.isCanceled)
        } finally {
            task.cancel(false)
            thread.join(2000L)
            assertFalse(thread.isAlive)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun TYPE_SINGLEValue() {
        assertEquals((-1).toByte(), ThreadUtils.TYPE_SINGLE)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun TYPE_CACHEDValue() {
        assertEquals((-2).toByte(), ThreadUtils.TYPE_CACHED)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun TYPE_IOValue() {
        assertEquals((-4).toByte(), ThreadUtils.TYPE_IO)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun TYPE_CPUValue() {
        assertEquals((-8).toByte(), ThreadUtils.TYPE_CPU)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun singlePoolConfiguration() {
        assertEquals(1, (ThreadUtils.singlePool as ThreadPoolExecutor).corePoolSize)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cachedPoolConfiguration() {
        assertEquals(0, (ThreadUtils.cachedPool as ThreadPoolExecutor).corePoolSize)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun ioPoolConfiguration() {
        assertEquals(2 * Runtime.getRuntime().availableProcessors() + 1, (ThreadUtils.ioPool as ThreadPoolExecutor).corePoolSize)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun cpuPoolConfiguration() {
        assertEquals(Runtime.getRuntime().availableProcessors() + 1, (ThreadUtils.cpuPool as ThreadPoolExecutor).corePoolSize)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun factoryAndQueueAreConsumedWithoutInternalConstructors() {
        val pool = ThreadPoolExecutor4Util.createPool(1, Thread.NORM_PRIORITY) as ThreadPoolExecutor
        try {
            val queue = pool.queue as LinkedBlockingQueue4Util
            assertSame(pool, queue.getmPool())
            queue.setPool(null)
            assertNull(queue.getmPool())
            queue.setPool(pool as ThreadPoolExecutor4Util)
            val marker = Runnable { throw AssertionError("队列标记不应被工作池执行") }
            assertTrue(queue.offer(marker))
            assertSame(marker, queue.poll())
            val factory = pool.threadFactory as UtilsThreadFactory
            factory.set(257L)
            assertEquals(1.toByte(), factory.toByte())
            assertEquals(257.toShort(), factory.toShort())
            val ran = CountDownLatch(1)
            val thread = factory.newThread(Runnable { ran.countDown() })
            assertEquals(Thread.NORM_PRIORITY, thread.priority)
            assertTrue(thread.name.contains("fixed(1)-pool-"))
            thread.start()
            thread.join(2000L)
            assertEquals(0L, ran.count)
            assertFalse(thread.isAlive)
        } finally {
            pool.shutdownNow()
        }
    }
}
