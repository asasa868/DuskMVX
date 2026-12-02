package com.example.duskmvx.quickstart

import android.app.Activity
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import com.lzq.dawn.util.network.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 快速接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T02:58:53+08:00
 * @version 0.0.32
 * @description 验证公开产物启动、重复初始化和页面释放的真实可见结果。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = QuickStartApplication::class, sdk = [29])
class QuickStartLifecycleTest {
    @Test
    fun publishedApplicationStartsAndRecreatedPageReleasesItsOldInstance() {
        val application = ApplicationProvider.getApplicationContext<QuickStartApplication>()
        val controller = Robolectric.buildActivity(QuickStartActivity::class.java).setup()
        val first = controller.get()

        try {
            assertSame(application, DawnBridge.app)
            assertEquals("DuskMVX 已初始化：com.example.duskmvx.quickstart",
                first.findViewById<android.view.ViewGroup>(android.R.id.content)
                    .getChildAt(0).let { it as TextView }.text.toString())
            assertTrue(DawnBridge.activityList.contains(first))
            controller.recreate()
            val recreated = controller.get()
            assertFalse(first === recreated)
            assertFalse(DawnBridge.activityList.contains(first))
            assertSame(recreated, DawnBridge.topActivity)
        } finally {
            controller.pause().stop().destroy()
            NetworkUtils.unregisterNetworkStatusChangedListener(application)
        }
        assertTrue(DawnBridge.activityList.isEmpty())
    }

    @Test
    fun removedAppStatusListenerStopsReceivingWhileOtherListenerContinues() {
        val application = ApplicationProvider.getApplicationContext<QuickStartApplication>()
        var removedBackgroundCount = 0
        var retainedBackgroundCount = 0
        val removed = object : OnAppStatusChangedListener {
            override fun onForeground(activity: Activity?) = Unit
            override fun onBackground(activity: Activity?) { removedBackgroundCount++ }
        }
        val retained = object : OnAppStatusChangedListener {
            override fun onForeground(activity: Activity?) = Unit
            override fun onBackground(activity: Activity?) { retainedBackgroundCount++ }
        }
        DawnBridge.addOnAppStatusChangedListener(removed)
        DawnBridge.addOnAppStatusChangedListener(retained)
        try {
            val first = Robolectric.buildActivity(QuickStartActivity::class.java).setup()
            try {
                assertTrue(DawnBridge.isAppForeground)
            } finally {
                first.pause().stop().destroy()
            }
            assertEquals(1, removedBackgroundCount)
            assertEquals(1, retainedBackgroundCount)
            DawnBridge.removeOnAppStatusChangedListener(removed)
            val second = Robolectric.buildActivity(QuickStartActivity::class.java).setup()
            try {
                assertTrue(DawnBridge.isAppForeground)
            } finally {
                second.pause().stop().destroy()
            }
            assertEquals(1, removedBackgroundCount)
            assertEquals(2, retainedBackgroundCount)
            assertFalse(DawnBridge.isAppForeground)
            assertTrue(DawnBridge.activityList.isEmpty())
        } finally {
            DawnBridge.removeOnAppStatusChangedListener(removed)
            DawnBridge.removeOnAppStatusChangedListener(retained)
            NetworkUtils.unregisterNetworkStatusChangedListener(application)
        }
    }

    @Test
    fun repeatingSameApplicationInitializationDoesNotDuplicateBackgroundNotifications() {
        val application = ApplicationProvider.getApplicationContext<QuickStartApplication>()
        var backgroundCount = 0
        val listener = object : OnAppStatusChangedListener {
            override fun onForeground(activity: Activity?) = Unit
            override fun onBackground(activity: Activity?) {
                backgroundCount++
            }
        }
        DawnBridge.init(application, false)
        DawnBridge.init(application, false)
        DawnBridge.addOnAppStatusChangedListener(listener)
        val controller = Robolectric.buildActivity(QuickStartActivity::class.java).setup()
        try {
            assertSame(application, DawnBridge.app)
            controller.pause().stop().destroy()
            assertEquals(1, backgroundCount)
            assertFalse(DawnBridge.isAppForeground)
            assertTrue(DawnBridge.activityList.isEmpty())
        } finally {
            DawnBridge.removeOnAppStatusChangedListener(listener)
            NetworkUtils.unregisterNetworkStatusChangedListener(application)
        }
    }
}
