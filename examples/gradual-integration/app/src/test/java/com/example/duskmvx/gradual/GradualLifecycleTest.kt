package com.example.duskmvx.gradual

import androidx.test.core.app.ApplicationProvider
import com.lzq.dawn.DawnBridge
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
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T02:58:53+08:00
 * @version 0.0.32
 * @description 验证保留宿主应用和页面基类后的工具初始化与页面生命周期。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ExistingApplication::class, sdk = [29])
class GradualLifecycleTest {
    @Test
    fun existingApplicationAndPageRemainUsableWithOptionalFacadeInitialization() {
        val application = ApplicationProvider.getApplicationContext<ExistingApplication>()
        val controller = Robolectric.buildActivity(ExistingDashboardActivity::class.java).setup()
        val first = controller.get()
        try {
            assertSame(application, DawnBridge.app)
            assertEquals("com.example.duskmvx.gradual", application.packageName)
            assertTrue(DawnBridge.activityList.contains(first))
            controller.recreate()
            assertFalse(DawnBridge.activityList.contains(first))
            assertSame(controller.get(), DawnBridge.topActivity)
        } finally {
            controller.pause().stop().destroy()
        }
        assertTrue(DawnBridge.activityList.isEmpty())
    }
}
