package com.example.duskmvx.catalog.completion567activity

import android.app.Activity
import android.app.Application
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-12-01T23:55:23+08:00
 * @version 1.2.0
 * @description v3 夹具自检：登记次数精确恢复（0/1/2 次）、读取失败 fail-closed、create 抛错清理尝试、旧监听表隔离与恢复。
 *
 * 前置条件：Robolectric API28；Completion567NavigationApplication 为当前应用；探针为独立 Application 实例。
 * 说明：反射仅用于隔离 DawnBridge.mApp 与读取平台真实登记表/监听表做保存恢复校验，不进入任何库业务效果断言。
 * 清理：After 中清空探针登记、复位销毁尝试计数并恢复 mApp；用例自身不导入共享树。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Completion567NavigationApplication::class)
class Completion567FixtureRestoreTest {
    private val lifecycle = ActivityLifecycleImpl.INSTANCE
    private val savedApplication =
        ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp") as Application?
    private val probe = Application()

    /** 无论断言是否失败都清空探针登记、复位计数并恢复门面静态引用。 */
    @After
    fun restoreProbeAndBridge() {
        while (count(probe) > 0) {
            probe.unregisterActivityLifecycleCallbacks(lifecycle)
        }
        Completion567NavigationFixture.teardownDestroyAttempts = 0
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", savedApplication)
    }

    private fun count(app: Application): Int =
        Completion567NavigationFixture.registrationCountOf(app, lifecycle)

    /**
     * 用途：证明夹具不会因 mApp 非空就假定旧应用已注册，0/1/2 次原状态下收尾都精确恢复。
     * 初始化：当前应用由 Robolectric 提供；探针 Application 不附着、只用于真实登记。
     * 调用：状态A（未注册）、状态B（登记1次）、状态C（登记2次）分别开关夹具。
     * 参数：夹具固定 attachFragment=false；无活动启动。
     * 预期：三种状态收尾后探针分别为 0/1/2 次；当前应用每次都回到开夹具前次数。
     * 边界：覆盖 0、1、2 次重复登记；不覆盖读取失败（另一用例）。
     * 清理：After 中清空探针登记并恢复 mApp 原值。
     */
    @Test
    fun fixtureRestoresUnregisteredAndRegisteredPreviousApplicationCounts() {
        val currentApplication = RuntimeEnvironment.getApplication()
        val currentBefore = count(currentApplication)

        // 状态A：旧应用 mApp 非空，但实际未注册。
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", probe)
        assertEquals(0, count(probe))

        Completion567NavigationFixture(false).close()

        assertEquals(0, count(probe))
        assertEquals(currentBefore, count(currentApplication))

        // 状态B：旧应用真实注册一次，仍需精确恢复为一次。
        probe.registerActivityLifecycleCallbacks(lifecycle)
        assertEquals(1, count(probe))
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", probe)

        Completion567NavigationFixture(false).close()

        assertEquals(1, count(probe))
        assertEquals(currentBefore, count(currentApplication))

        // 状态C：旧应用重复登记两次，收尾精确恢复两次。
        probe.registerActivityLifecycleCallbacks(lifecycle)
        assertEquals(2, count(probe))
        ReflectionHelpers.setStaticField(DawnBridge::class.java, "mApp", probe)

        Completion567NavigationFixture(false).close()

        assertEquals(2, count(probe))
        assertEquals(currentBefore, count(currentApplication))
    }

    /**
     * 用途：证明读取平台登记表失败时 fail-closed，不把未知当作确证 0。
     * 初始化：构造声明同名非 List 字段的 Application 子类。
     * 调用：Completion567NavigationFixture.registrationCountOf(malformed, lifecycle)。
     * 参数：malformed 的 mActivityLifecycleCallbacks 为 String。
     * 预期：抛出 IllegalStateException，消息指出登记表字段不是 List。
     * 边界：覆盖字段存在但非 List；继承链完全缺字段同样 error 失败关闭。
     * 清理：无登记产生；After 仍恢复 mApp。
     */
    @Test
    fun registrationCountFailsClosedWhenPlatformFieldIsNotAList() {
        val malformed = MalformedRegistrationApplication()

        val failure = assertThrows(IllegalStateException::class.java) {
            Completion567NavigationFixture.registrationCountOf(malformed, lifecycle)
        }

        assertTrue(failure.message!!.contains("不是 List"))
    }

    /**
     * 用途：证明 create 内部抛错时夹具仍尝试销毁已接管宿主，保留原始异常并恢复其余状态。
     * 初始化：当前应用快照登记次数；抛错宿主在 onCreate 抛出固定消息。
     * 调用：构造 Completion567NavigationFixture(failOnCreate=true)。
     * 参数：attachFragment=false，failOnCreate=true。
     * 预期：构造抛出 IllegalStateException 且消息为固定值；销毁尝试计数为 1；当前应用登记次数回到快照；mApp 恢复。
     * 边界：销毁本身失败时作为 suppressed 挂到原始异常，原始消息不变。
     * 清理：finally 复位销毁尝试计数；After 恢复 mApp。
     */
    @Test
    fun fixtureDestroysPartiallyCreatedHostAndPreservesOriginalFailure() {
        val currentApplication = RuntimeEnvironment.getApplication()
        val currentBefore = count(currentApplication)
        Completion567NavigationFixture.teardownDestroyAttempts = 0

        try {
            val failure = assertThrows(IllegalStateException::class.java) {
                Completion567NavigationFixture(false, failOnCreate = true)
            }

            assertEquals(Completion567ThrowingHost.CREATE_FAILURE, failure.message)
            assertEquals(1, Completion567NavigationFixture.teardownDestroyAttempts)
            assertEquals(currentBefore, count(currentApplication))
            assertSame(
                savedApplication,
                ReflectionHelpers.getStaticField(DawnBridge::class.java, "mApp"),
            )
        } finally {
            Completion567NavigationFixture.teardownDestroyAttempts = 0
        }
    }

    /**
     * 用途：证明夹具清空旧监听表，旧监听器收不到新宿主事件，且关闭后原监听关系被恢复。
     * 初始化：向单例注册固定探针监听器，再完整开关一次夹具。
     * 调用：先 addOnAppStatusChangedListener(probe)，再构造并关闭夹具。
     * 参数：probe 为固定记录实现。
     * 预期：夹具期间 probe 事件为空；关闭后 mStatusListeners 中仍包含 probe。
     * 边界：只覆盖状态监听表；全局/按活动回调表由同一 clear/restore 路径处理。
     * 清理：finally 中移除 probe；After 恢复 mApp。
     */
    @Test
    fun fixtureIsolatesStaleStatusListenersAndRestoresThemAfterClose() {
        val probeListener = ProbeStatusListener()
        lifecycle.addOnAppStatusChangedListener(probeListener)
        try {
            Completion567NavigationFixture(false).close()

            assertTrue(probeListener.events.isEmpty())
            val restored = (ReflectionHelpers.getField(lifecycle, "mStatusListeners") as List<*>)
                .contains(probeListener)
            assertTrue(restored)
        } finally {
            lifecycle.removeOnAppStatusChangedListener(probeListener)
        }
    }

    /** 字段同名但类型错误的 Application，用于 fail-closed 自检。 */
    private class MalformedRegistrationApplication : Application() {
        @Suppress("unused")
        private val mActivityLifecycleCallbacks = "not-a-list"
    }

    /** 只记录前后台回调名称的探针监听器。 */
    private class ProbeStatusListener : OnAppStatusChangedListener {
        val events = mutableListOf<String>()

        override fun onForeground(activity: Activity?) {
            events += "foreground"
        }

        override fun onBackground(activity: Activity?) {
            events += "background"
        }
    }
}
