package com.example.duskmvx.catalog.bridgeextras

import android.app.Application
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import java.lang.reflect.Field
import java.util.LinkedList
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 用未自动初始化的全新 Application 验证 DawnBridge.init 直接改变 facade 目标并注册生命周期。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DawnBridgeFreshApplicationInitTest {
    private fun field(target: Class<*>, name: String): Field =
        target.getDeclaredField(name).apply { isAccessible = true }

    @Test
    fun initWithFreshApplicationTargetsItAndRegistersLifecycle() {
        val appField = field(DawnBridge::class.java, "mApp")
        val previous = appField.get(null) as Application?
        val lifecycle = ActivityLifecycleImpl.INSTANCE
        val listField = field(ActivityLifecycleImpl::class.java, "mActivityList")
        val foregroundField = field(ActivityLifecycleImpl::class.java, "mForegroundCount")
        val configField = field(ActivityLifecycleImpl::class.java, "mConfigCount")
        val backgroundField = field(ActivityLifecycleImpl::class.java, "mIsBackground")
        val previousList = LinkedList<Any?>(listField.get(lifecycle) as List<*>)
        val previousForeground = foregroundField.getInt(lifecycle)
        val previousConfig = configField.getInt(lifecycle)
        val previousBackground = backgroundField.getBoolean(lifecycle)
        val fresh = Application()
        try {
            appField.set(null, null)
            assertNotSame(fresh, previous)
            DawnBridge.init(fresh, false)
            assertSame(fresh, DawnBridge.app)
            val callbacks = field(Application::class.java, "mActivityLifecycleCallbacks").get(fresh) as List<*>
            assertTrue(callbacks.contains(lifecycle))
        } finally {
            lifecycle.unInit(fresh)
            listField.set(lifecycle, previousList)
            foregroundField.setInt(lifecycle, previousForeground)
            configField.setInt(lifecycle, previousConfig)
            backgroundField.setBoolean(lifecycle, previousBackground)
            appField.set(null, previous)
        }
    }
}
