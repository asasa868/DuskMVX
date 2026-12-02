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
class AsyncCompletionRegressionTest : AsyncCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun shellCallbackOverload1() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<CommandResult>()
        val consumer = object : DawnBridge.Consumer<CommandResult> {
            override fun accept(t: CommandResult) { delivered.set(t); event.countDown() }
        }
        val task = ShellUtils.execCmdAsync("printf catalog", false, consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals(0, delivered.get()?.result)
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun shellCallbackOverload2() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<CommandResult>()
        val consumer = object : DawnBridge.Consumer<CommandResult> {
            override fun accept(t: CommandResult) { delivered.set(t); event.countDown() }
        }
        val task = ShellUtils.execCmdAsync(arrayOf("printf catalog"), false, consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals(0, delivered.get()?.result)
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun shellCallbackOverload3() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<CommandResult>()
        val consumer = object : DawnBridge.Consumer<CommandResult> {
            override fun accept(t: CommandResult) { delivered.set(t); event.countDown() }
        }
        val task = ShellUtils.execCmdAsync("printf catalog", false, true, consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals(0, delivered.get()?.result)
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun shellCallbackOverload4() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<CommandResult>()
        val consumer = object : DawnBridge.Consumer<CommandResult> {
            override fun accept(t: CommandResult) { delivered.set(t); event.countDown() }
        }
        val task = ShellUtils.execCmdAsync(arrayOf("printf catalog"), false, true, consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals(0, delivered.get()?.result)
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun isAvailableByDnsAsyncDeliversResult() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<Boolean>()
        val consumer = object : DawnBridge.Consumer<Boolean> {
            override fun accept(t: Boolean) { delivered.set(t); event.countDown() }
        }
        val task = NetworkUtils.isAvailableByDnsAsync("127.0.0.1", consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals(true, delivered.get())
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getIPAddressAsyncDeliversResult() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<String>()
        val consumer = object : DawnBridge.Consumer<String> {
            override fun accept(t: String) { delivered.set(t); event.countDown() }
        }
        val task = NetworkUtils.getIPAddressAsync(true, consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertTrue(delivered.get()?.matches(Regex("[0-9]+(\\.[0-9]+){3}")) == true)
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun getDomainAddressAsyncDeliversResult() {
        val event = CountDownLatch(1)
        val delivered = AtomicReference<String>()
        val consumer = object : DawnBridge.Consumer<String> {
            override fun accept(t: String) { delivered.set(t); event.countDown() }
        }
        val task = NetworkUtils.getDomainAddressAsync("127.0.0.1", consumer)
        try {
            assertTrue("公开异步接口必须在截止时间内交付结果", event.await(1, TimeUnit.SECONDS))
            assertEquals("127.0.0.1", delivered.get())
        } finally {
            val ownedPool = ThreadUtils.TASK_POOL_MAP[task]
            task.cancel(false)
            ownedPool?.shutdownNow()
            assertTrue(ownedPool?.awaitTermination(2, TimeUnit.SECONDS) != false)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
