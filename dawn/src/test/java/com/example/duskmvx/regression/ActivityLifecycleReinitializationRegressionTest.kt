package com.example.duskmvx.regression

import android.app.Activity
import android.app.Application
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @version 1.0.0回归
 * @description 旧状态由公开回调建立；首项新会话走真实控制器，其余验证初值与登记，不读写私有计数。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = ActivityLifecycleReinitializationRegressionTest.RecordingApplication::class)
class ActivityLifecycleReinitializationRegressionTest {
    @Test fun previousApplicationForegroundCountDoesNotKeepTheNextApplicationForeground() {
        val lifecycle = ActivityLifecycleImpl()
        val previous = RecordingApplication()
        val current = RuntimeEnvironment.getApplication() as RecordingApplication
        val oldController = Robolectric.buildActivity(Activity::class.java).create()
        val controller = Robolectric.buildActivity(Activity::class.java)
        var created = false
        var started = false
        var resumed = false
        try {
            lifecycle.init(previous)
            // 此处只建立旧应用已经交付的公开回调契约；不伪称控制器属于旧应用。
            lifecycle.onActivityCreated(oldController.get(), null)
            lifecycle.onActivityStarted(oldController.get())
            assertTrue(lifecycle.isAppForeground)
            lifecycle.unInit(previous)
            assertFalse(previous.registered.contains(lifecycle))

            lifecycle.init(current)
            assertTrue(current.registered.contains(lifecycle))
            controller.create()
            created = true
            controller.start()
            started = true
            controller.resume()
            resumed = true
            assertTrue(lifecycle.isAppForeground)
            controller.pause()
            resumed = false
            controller.stop()
            started = false
            assertFalse(lifecycle.isAppForeground)
        } finally {
            try {
                if (resumed) controller.pause()
            } finally {
                try {
                    if (started) controller.stop()
                } finally {
                    try {
                        if (created) controller.destroy()
                    } finally {
                        lifecycle.unInit(current)
                        lifecycle.unInit(previous)
                        oldController.destroy()
                    }
                }
            }
        }
    }

    @Test fun previousApplicationBackgroundFlagDoesNotReplaceTheFreshSessionDefault() {
        val lifecycle = ActivityLifecycleImpl()
        val previous = RecordingApplication()
        val current = RuntimeEnvironment.getApplication() as RecordingApplication
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        try {
            lifecycle.init(previous)
            lifecycle.onActivityCreated(controller.get(), null)
            lifecycle.onActivityStarted(controller.get())
            lifecycle.onActivityStopped(controller.get())
            assertFalse(lifecycle.isAppForeground)
            lifecycle.unInit(previous)
            lifecycle.init(current)
            // 新会话保持公开构造后既有的前台初值，不继承旧应用的后台标志。
            assertTrue(lifecycle.isAppForeground)
        } finally {
            lifecycle.unInit(current)
            lifecycle.unInit(previous)
            controller.destroy()
        }
    }

    @Test fun uninitializationUnregistersTheOldApplicationBeforeRegisteringTheNext() {
        val lifecycle = ActivityLifecycleImpl()
        val previous = RecordingApplication()
        val current = RuntimeEnvironment.getApplication() as RecordingApplication
        try {
            lifecycle.init(previous)
            assertTrue(previous.registered.contains(lifecycle))
            lifecycle.unInit(previous)
            assertFalse(previous.registered.contains(lifecycle))
            lifecycle.init(current)
            assertTrue(current.registered.contains(lifecycle))
            assertFalse(previous.registered.contains(lifecycle))
            lifecycle.unInit(current)
            assertFalse(current.registered.contains(lifecycle))
        } finally {
            lifecycle.unInit(current)
            lifecycle.unInit(previous)
        }
    }

    /** 只记录公开的登记和解除请求，并始终调用平台原实现。 */
    class RecordingApplication : Application() {
        val registered = mutableSetOf<ActivityLifecycleCallbacks>()

        override fun registerActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks) {
            super.registerActivityLifecycleCallbacks(callback)
            registered.add(callback)
        }

        override fun unregisterActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks) {
            super.unregisterActivityLifecycleCallbacks(callback)
            registered.remove(callback)
        }
    }
}
