package com.lzq.dawn.util

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 验证前台标记尚未收到首个活动时，导航仍可使用应用上下文。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, manifest = Config.NONE)
class ActivityLaunchFallbackRegressionTest {
    @Test fun initialForegroundFlagWithNoActivityFallsBackToApplicationForHomeRequest() {
        val application: Application = RuntimeEnvironment.getApplication()
        DawnBridge.init(application)
        assertTrue(DawnBridge.isAppForeground)
        assertNull(DawnBridge.topActivity)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = application.packageName
                name = "owned.HomeActivity"
                applicationInfo = application.applicationInfo
                enabled = true
                exported = true
            }
            isDefault = true
            filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        }
        shadowOf(application.packageManager).addResolveInfoForIntent(home, info)

        ActivityUtils.startHomeActivity()

        val started = requireNotNull(shadowOf(application).nextStartedActivity)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertEquals(setOf(Intent.CATEGORY_HOME), started.categories)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertNull(shadowOf(application).nextStartedActivity)
    }
}
