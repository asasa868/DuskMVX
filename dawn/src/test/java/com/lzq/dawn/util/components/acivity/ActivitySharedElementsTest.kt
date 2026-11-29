package com.lzq.dawn.util.components.acivity

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.lzq.dawn.DawnBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date 2026/11/30 01:36:00
 * @version 1.0.0
 * @description 通过真实命名视图验证共享元素导航参数和空元素边界。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, manifest = Config.NONE)
class ActivitySharedElementsTest {
    class RecordingActivity : FragmentActivity() {
        val launches = mutableListOf<Triple<Intent, Int, Bundle?>>()

        override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
            launches.add(Triple(intent, requestCode, options))
        }
    }

    @Test
    fun oneSharedElementRetainsItsNameAndPayload() = withHost { activity, intent ->
        val image = View(activity).apply { transitionName = "catalog-image" }
        activity.addContentView(image, FrameLayout.LayoutParams(20, 20))

        ActivityUtils.startActivity(activity, intent, image)

        val launch = activity.launches.single()
        assertEquals("fixed-payload", launch.first.getStringExtra("catalog.payload"))
        assertEquals(-1, launch.second)
        assertEquals(listOf("catalog-image"), launch.third?.getStringArrayList("android:activity.sharedElementNames"))
        assertEquals(5, launch.third?.getInt("android:activity.animType"))
    }

    @Test
    fun multipleSharedElementsPreserveOrderAndRequestCode() = withHost { activity, intent ->
        val image = View(activity).apply { transitionName = "catalog-image" }
        val title = View(activity).apply { transitionName = "catalog-title" }
        activity.addContentView(image, FrameLayout.LayoutParams(20, 20))
        activity.addContentView(title, FrameLayout.LayoutParams(20, 20))

        ActivityUtils.startActivityForResult(activity, intent, 713, image, title)

        val launch = activity.launches.single()
        assertEquals(713, launch.second)
        assertEquals(listOf("catalog-image", "catalog-title"), launch.third?.getStringArrayList("android:activity.sharedElementNames"))
        assertEquals("fixed-payload", launch.first.getStringExtra("catalog.payload"))
    }

    @Test
    fun emptySharedElementsUseNormalNavigationWithoutTransitionOptions() = withHost { activity, intent ->
        ActivityUtils.startActivity(activity, intent, *emptyArray<View>())

        val launch = activity.launches.single()
        assertNull(launch.third)
        assertEquals("fixed-payload", launch.first.getStringExtra("catalog.payload"))
    }

    @Test
    fun detachedFragmentDoesNotLaunchOrRequireAnAttachedWindow() = withHost { activity, intent ->
        val fragment = Fragment()
        val image = View(activity).apply { transitionName = "catalog-image" }

        ActivityUtils.startActivityForResult(fragment, intent, 713, image)

        assertTrue(activity.launches.isEmpty())
    }

    private fun withHost(block: (RecordingActivity, Intent) -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        DawnBridge.init(app)
        val controller = Robolectric.buildActivity(RecordingActivity::class.java)
        val activity = controller.get()
        activity.window.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS)
        controller.setup()
        val intent = Intent(app, RecordingActivity::class.java).putExtra("catalog.payload", "fixed-payload")
        val resolved = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = app.packageName
                name = RecordingActivity::class.java.name
                applicationInfo = app.applicationInfo
                enabled = true
                exported = true
            }
            isDefault = true
            filter = IntentFilter().apply { addCategory(Intent.CATEGORY_DEFAULT) }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(intent, resolved)
        try {
            block(activity, intent)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
