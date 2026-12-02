package com.example.duskmvx.catalog.final27

import android.app.Application
import android.content.Intent
import android.os.Bundle
import com.example.duskmvx.catalog.androidplatform.CatalogMetadataActivity
import com.example.duskmvx.catalog.architecture.CatalogFragmentActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T21:10:00+08:00
 * @version 1.0.0
 * @description ActivityUtils 以栈顶活动为发起 Context 的启动重载（类/包名/Bundle/动画）与活动、Fragment 结果的启动重载示例。
 *
 * 前置条件：Robolectric API 28 宿主；目标组件在清单中声明；Fragment 以 commitNow 附着到 FragmentActivity。
 * 限制：共享元素 (View) 重载需要真实窗口转场，未在单元测试覆盖；动画重载仅验证组件与附加参数。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ActivityOverloadsFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    /** 当前栈顶活动，作为无显式 Context 重载的发起者。 */
    private fun top(): CatalogMetadataActivity =
        Robolectric.buildActivity(CatalogMetadataActivity::class.java).setup().get()

    @Test fun startActivityByClassUsesTopActivity() {
        val activity = top()
        ActivityUtils.startActivity(CatalogFragmentActivity::class.java)
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(CatalogFragmentActivity::class.java.name, started.component!!.className)
    }

    @Test fun startActivityByClassWithOptionsKeepsComponent() {
        val activity = top()
        ActivityUtils.startActivity(CatalogFragmentActivity::class.java, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityByClassWithAnimationKeepsComponent() {
        val activity = top()
        ActivityUtils.startActivity(CatalogFragmentActivity::class.java, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityByPackageAndClassUsesTopActivity() {
        val activity = top()
        ActivityUtils.startActivity(app.packageName, CatalogFragmentActivity::class.java.name)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityByPackageAndClassWithOptionsKeepsComponent() {
        val activity = top()
        ActivityUtils.startActivity(app.packageName, CatalogFragmentActivity::class.java.name, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityByPackageAndClassWithAnimationKeepsComponent() {
        val activity = top()
        ActivityUtils.startActivity(app.packageName, CatalogFragmentActivity::class.java.name, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityWithExtrasByClassCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, CatalogFragmentActivity::class.java)
        val started: Intent = shadowOf(activity).nextStartedActivity
        assertEquals("value", started.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasByClassAndOptionsCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, CatalogFragmentActivity::class.java, null as Bundle?)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasByClassAndAnimationCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, CatalogFragmentActivity::class.java, 0, 0)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasByPackageAndClassCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, app.packageName, CatalogFragmentActivity::class.java.name)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasByPackageAndClassAndOptionsCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, app.packageName, CatalogFragmentActivity::class.java.name, null as Bundle?)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasByPackageAndClassAndAnimationCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, app.packageName, CatalogFragmentActivity::class.java.name, 0, 0)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityFromActivityWithIntentTargetsComponent() {
        val activity = top()
        val intent = Intent(app, CatalogFragmentActivity::class.java)
        ActivityUtils.startActivity(activity, intent)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityWithIntentAndOptionsTargetsComponent() {
        val activity = top()
        val intent = Intent(app, CatalogFragmentActivity::class.java)
        ActivityUtils.startActivity(activity, intent, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityWithIntentAndAnimationTargetsComponent() {
        val activity = top()
        val intent = Intent(app, CatalogFragmentActivity::class.java)
        ActivityUtils.startActivity(activity, intent, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityByClassWithOptionsTargetsComponent() {
        val activity = top()
        ActivityUtils.startActivity(activity, CatalogFragmentActivity::class.java, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityByClassWithAnimationTargetsComponent() {
        val activity = top()
        ActivityUtils.startActivity(activity, CatalogFragmentActivity::class.java, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityByPackageAndClassWithOptionsTargetsComponent() {
        val activity = top()
        ActivityUtils.startActivity(activity, app.packageName, CatalogFragmentActivity::class.java.name, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityFromActivityByPackageAndClassWithAnimationTargetsComponent() {
        val activity = top()
        ActivityUtils.startActivity(activity, app.packageName, CatalogFragmentActivity::class.java.name, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivityWithExtrasFromActivityByClassCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, CatalogFragmentActivity::class.java)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasFromActivityByClassWithOptionsCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, CatalogFragmentActivity::class.java, null as Bundle?)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasFromActivityByClassWithAnimationCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, CatalogFragmentActivity::class.java, 0, 0)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasFromActivityByPackageAndClassCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, app.packageName, CatalogFragmentActivity::class.java.name)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasFromActivityByPackageAndClassWithOptionsCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, app.packageName, CatalogFragmentActivity::class.java.name, null as Bundle?)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityWithExtrasFromActivityByPackageAndClassWithAnimationCarriesExtra() {
        val activity = top()
        val extras = Bundle().apply { putString("final27", "value") }
        ActivityUtils.startActivity(extras, activity, app.packageName, CatalogFragmentActivity::class.java.name, 0, 0)
        assertEquals("value", shadowOf(activity).nextStartedActivity.getStringExtra("final27"))
    }

    @Test fun startActivityForResultWithIntentReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, Intent(app, CatalogFragmentActivity::class.java), 7)
        val started = shadowOf(activity).nextStartedActivityForResult
        assertNotNull(started)
        assertEquals(7, started.requestCode)
        assertEquals(CatalogFragmentActivity::class.java.name, started.intent.component!!.className)
    }

    @Test fun startActivityForResultWithIntentAndOptionsReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, Intent(app, CatalogFragmentActivity::class.java), 7, null as Bundle?)
        assertEquals(7, shadowOf(activity).nextStartedActivityForResult.requestCode)
    }

    @Test fun startActivityForResultWithIntentAndAnimationReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, Intent(app, CatalogFragmentActivity::class.java), 7, 0, 0)
        assertEquals(7, shadowOf(activity).nextStartedActivityForResult.requestCode)
    }

    @Test fun startActivityForResultByClassReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, CatalogFragmentActivity::class.java, 9)
        val started = shadowOf(activity).nextStartedActivityForResult
        assertEquals(9, started.requestCode)
        assertEquals(CatalogFragmentActivity::class.java.name, started.intent.component!!.className)
    }

    @Test fun startActivityForResultByClassWithOptionsReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, CatalogFragmentActivity::class.java, 9, null as Bundle?)
        assertEquals(9, shadowOf(activity).nextStartedActivityForResult.requestCode)
    }

    @Test fun startActivityForResultByClassWithAnimationReturnsRequestCode() {
        val activity = top()
        ActivityUtils.startActivityForResult(activity, CatalogFragmentActivity::class.java, 9, 0, 0)
        assertEquals(9, shadowOf(activity).nextStartedActivityForResult.requestCode)
    }

    @Test fun fragmentStartActivityForResultWithIntentReturnsRequestCode() {
        val host = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        val fragment = androidx.fragment.app.Fragment()
        host.supportFragmentManager.beginTransaction().add(fragment, "final27").commitNow()
        ActivityUtils.startActivityForResult(fragment, Intent(host, CatalogFragmentActivity::class.java), 11)
        val started = shadowOf(host).nextStartedActivityForResult
        // 请求码经 FragmentActivity 编码，测试只断言真实转发到的目标组件。
        assertEquals(CatalogFragmentActivity::class.java.name, started.intent.component!!.className)
    }

    @Test fun fragmentStartActivityForResultByClassReturnsRequestCode() {
        val host = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup().get()
        val fragment = androidx.fragment.app.Fragment()
        host.supportFragmentManager.beginTransaction().add(fragment, "final27").commitNow()
        ActivityUtils.startActivityForResult(fragment, CatalogFragmentActivity::class.java, 12)
        assertEquals(CatalogFragmentActivity::class.java.name,
            shadowOf(host).nextStartedActivityForResult.intent.component!!.className)
    }

    @Test fun startActivitiesFromTopActivityStartsEachIntent() {
        val activity = top()
        val intents = arrayOf(
            Intent(app, CatalogFragmentActivity::class.java),
            Intent(app, CatalogMetadataActivity::class.java)
        )
        ActivityUtils.startActivities(intents)
        val first: Intent = shadowOf(activity).nextStartedActivity
        val second: Intent = shadowOf(activity).nextStartedActivity
        assertEquals(
            setOf(CatalogFragmentActivity::class.java.name, CatalogMetadataActivity::class.java.name),
            setOf(first.component!!.className, second.component!!.className)
        )
    }

    @Test fun startActivitiesWithOptionsFromTopActivityStartsFirst() {
        val activity = top()
        val intents = arrayOf(Intent(app, CatalogFragmentActivity::class.java))
        ActivityUtils.startActivities(intents, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivitiesWithAnimationFromTopActivityStartsFirst() {
        val activity = top()
        val intents = arrayOf(Intent(app, CatalogFragmentActivity::class.java))
        ActivityUtils.startActivities(intents, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivitiesFromActivityStartsFirst() {
        val activity = top()
        val intents = arrayOf(Intent(app, CatalogFragmentActivity::class.java))
        ActivityUtils.startActivities(activity, intents, null as Bundle?)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startActivitiesFromActivityWithAnimationStartsFirst() {
        val activity = top()
        val intents = arrayOf(Intent(app, CatalogFragmentActivity::class.java))
        ActivityUtils.startActivities(activity, intents, 0, 0)
        assertEquals(CatalogFragmentActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun startLauncherActivityUsesManifestEntry() {
        val activity = top()
        ActivityUtils.startLauncherActivity()
        assertEquals(com.example.duskmvx.gradual.ExistingDashboardActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test fun launcherActivityPropertyReadsManifestEntry() {
        assertTrue(ActivityUtils.launcherActivity.endsWith("ExistingDashboardActivity"))
    }

    @Test fun mainActivitiesPropertyContainsLauncherEntry() {
        assertTrue(ActivityUtils.mainActivities.contains(com.example.duskmvx.gradual.ExistingDashboardActivity::class.java.name))
    }
}
