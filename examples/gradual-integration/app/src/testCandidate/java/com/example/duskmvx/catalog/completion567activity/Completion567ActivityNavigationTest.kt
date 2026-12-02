package com.example.duskmvx.catalog.completion567activity

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import com.lzq.dawn.util.components.acivity.ActivityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private const val REQUEST = 713
private const val ANIM_TYPE = "android:activity.animType"
private const val ANIM_ENTER = "android:activity.animEnterRes"
private const val ANIM_EXIT = "android:activity.animExitRes"
private const val ANIM_PACKAGE = "android:activity.packageName"
private const val SHARED_NAMES = "android:activity.sharedElementNames"
private const val LABEL = "completion567.label"
private const val COUNT = "completion567.count"
private const val OPTION = "completion567.option"
private const val OPTION_COUNT = "completion567.optionCount"

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-12-01T23:55:23+08:00
 * @version 1.2.0
 * @description 以真实宿主与已附着片段验证 ActivityUtils 导航重载的目标、负载、请求码、选项与失败边界，均为静态草稿，未编译未执行。
 *
 * 前置条件：Robolectric API 28；Completion567NavigationFixture 完成宿主 attach/create/resume、片段 commitNow 与目标解析注册。
 * 清理约定：每个用例使用 use 关闭夹具，销毁宿主、撤销解析、清空启动记录并恢复单例状态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Completion567NavigationApplication::class)
class Completion567ActivityNavigationTest {

    /**
     * 用途：验证 startActivities(Array<Intent>) 保留两个目标的原始顺序与空数组边界。
     * 初始化：夹具创建并 resume 宿主，注册两个目标组件。
     * 调用：ActivityUtils.startActivities(arrayOf(first, second))。
     * 参数：两个组件型 Intent 固定为 Target、SecondTarget；空数组用于边界。
     * 预期：批量参数顺序为 first→second，options 为 null，宿主记录一次；平台栈按 second、first 弹出。
     * 边界：空数组不产生任何批量分派。
     * 清理：use 关闭夹具，恢复单例与应用状态。
     */
    @Test
    fun startActivitiesArrayOverloadPreservesOrderAndEmptyBoundary() {
        Completion567NavigationFixture(false).use { f ->
            val first = f.componentIntent(Completion567Target::class.java)
            val second = f.componentIntent(Completion567SecondTarget::class.java)

            ActivityUtils.startActivities(arrayOf(first, second))

            val batch = requireNotNull(f.host.batchIntents)
            assertEquals(2, batch.size)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                batch[0].component,
            )
            assertEquals(
                ComponentName(f.packageName, Completion567SecondTarget::class.java.name),
                batch[1].component,
            )
            assertNull(f.host.batchOptions)
            assertEquals(1, f.host.batchCount)
            val secondPlatform = requireNotNull(Shadows.shadowOf(f.host).nextStartedActivity)
            val firstPlatform = requireNotNull(Shadows.shadowOf(f.host).nextStartedActivity)
            assertEquals(Completion567SecondTarget::class.java.name, secondPlatform.component!!.className)
            assertEquals(Completion567Target::class.java.name, firstPlatform.component!!.className)

            f.clearRecords()
            ActivityUtils.startActivities(emptyArray())

            assertEquals(0, f.host.batchCount)
            assertNull(f.host.batchIntents)
        }
    }

    /**
     * 用途：验证 startActivities(Array<Intent>, int, int) 生成固定动画选项。
     * 初始化：夹具创建并 resume 宿主，注册两个目标组件。
     * 调用：ActivityUtils.startActivities(arrayOf(first, second), fade_in, fade_out)。
     * 参数：动画固定为 android.R.anim.fade_in / fade_out；空数组用于边界。
     * 预期：批量 options 的 animType=1、enter=fade_in、exit=fade_out、packageName=当前包。
     * 边界：空数组不产生批量分派与选项。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivitiesArrayAnimationOverloadKeepsFixedAnimationBundle() {
        Completion567NavigationFixture(false).use { f ->
            val first = f.componentIntent(Completion567Target::class.java)
            val second = f.componentIntent(Completion567SecondTarget::class.java)

            ActivityUtils.startActivities(
                arrayOf(first, second),
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            val batch = requireNotNull(f.host.batchIntents)
            assertEquals(2, batch.size)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), batch[0].component)
            assertEquals(ComponentName(f.packageName, Completion567SecondTarget::class.java.name), batch[1].component)
            val options = requireNotNull(f.host.batchOptions)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))
            assertEquals(f.packageName, options.getString(ANIM_PACKAGE))

            f.clearRecords()
            ActivityUtils.startActivities(emptyArray(), android.R.anim.fade_in, android.R.anim.fade_out)

            assertEquals(0, f.host.batchCount)
        }
    }

    /**
     * 用途：验证 startActivities(Array<Intent>, Bundle?) 原样透传调用方选项并保留 null 边界。
     * 初始化：夹具创建并 resume 宿主，注册两个目标组件。
     * 调用：先传固定 options，再传 null，最后对空数组传 options。
     * 参数：options 固定含 completion567.option=fixed-option、optionCount=19。
     * 预期：首次 options 两项值固定；null 时 options 为 null；空数组零分派。
     * 边界：null 选项与空数组都必须安全返回。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivitiesArrayOptionsOverloadPassesSuppliedBundleAndNullBoundary() {
        Completion567NavigationFixture(false).use { f ->
            val first = f.componentIntent(Completion567Target::class.java)
            val second = f.componentIntent(Completion567SecondTarget::class.java)
            val supplied = f.options()

            ActivityUtils.startActivities(arrayOf(first, second), supplied)

            val options = requireNotNull(f.host.batchOptions)
            assertEquals("fixed-option", options.getString(OPTION))
            assertEquals(19, options.getInt(OPTION_COUNT, -1))
            assertEquals(2, options.size())
            assertEquals(1, f.host.batchCount)

            f.clearRecords()
            ActivityUtils.startActivities(arrayOf(first), null)

            assertEquals(1, f.host.batchCount)
            assertNull(f.host.batchOptions)

            f.clearRecords()
            ActivityUtils.startActivities(emptyArray(), supplied)

            assertEquals(0, f.host.batchCount)
        }
    }

    /**
     * 用途：验证 startActivity(Activity, Intent, vararg View) 保留共享元素名称与完整负载。
     * 初始化：夹具宿主开启活动转场并 resume，两个 View 已加入内容视图且设置固定 transitionName。
     * 调用：ActivityUtils.startActivity(host, richIntent, image, title)。
     * 参数：richIntent 固定 action=VIEW、data/content://completion567/first、label=first、count=11。
     * 预期：requestCode=-1，组件固定，负载两项，options 的 animType=5 且共享名顺序为 image、title。
     * 边界：零个共享元素时 options 为 null，但仍完成一次启动。
     * 清理：use 关闭夹具并销毁宿主。
     */
    @Test
    fun startActivityActivityIntentSharedElementsKeepNamesAndArguments() {
        Completion567NavigationFixture(false).use { f ->
            val intent = f.richIntent

            ActivityUtils.startActivity(f.host, intent, f.image, f.title)

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(-1, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals(Intent.ACTION_VIEW, launch.intent.action)
            assertEquals("content://completion567/first", launch.intent.dataString)
            assertEquals("text/plain", launch.intent.type)
            assertEquals("first", launch.intent.getStringExtra(LABEL))
            assertEquals(11, launch.intent.getIntExtra(COUNT, -1))
            assertEquals(2, requireNotNull(launch.intent.extras).size())
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            ActivityUtils.startActivity(f.host, intent, *emptyArray<View>())

            assertEquals(1, f.host.launchCount)
            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivity(Activity, Class, vararg View) 以控件名构造目标并保留共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：ActivityUtils.startActivity(host, Completion567Target::class.java, image, title)。
     * 参数：目标类固定，无 extras。
     * 预期：requestCode=-1，组件固定，intent 无 extras，options 共享名顺序固定。
     * 边界：零共享元素时 options 为 null。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivityActivityClassSharedElementsKeepNamesAndArguments() {
        Completion567NavigationFixture(false).use { f ->
            ActivityUtils.startActivity(f.host, Completion567Target::class.java, f.image, f.title)

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(-1, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertNull(launch.intent.extras)
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            ActivityUtils.startActivity(f.host, Completion567Target::class.java, *emptyArray<View>())

            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivity(Activity, String, String, vararg View) 以包名/类名构造目标。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：ActivityUtils.startActivity(host, packageName, targetName, image, title)。
     * 参数：包名与类名取夹具固定值。
     * 预期：组件为 pkg/Target，无 extras，options 共享名顺序固定。
     * 边界：零共享元素时 options 为 null。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivityActivityPackageClassSharedElementsKeepNames() {
        Completion567NavigationFixture(false).use { f ->
            ActivityUtils.startActivity(
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                f.image,
                f.title,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertNull(launch.intent.extras)
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            ActivityUtils.startActivity(
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                *emptyArray<View>(),
            )

            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivity(Bundle, Activity, Class, vararg View) 同时带入 extras 与共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：ActivityUtils.startActivity(extras, host, Target::class.java, image, title)。
     * 参数：extras 固定 label=fixed-payload、count=37。
     * 预期：组件固定，extras 两项固定，options 共享名顺序固定。
     * 边界：零共享元素时 options 为 null，extras 仍保留。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivityExtrasActivityClassSharedElementsKeepArguments() {
        Completion567NavigationFixture(false).use { f ->
            ActivityUtils.startActivity(f.extras(), f.host, Completion567Target::class.java, f.image, f.title)

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            assertEquals(37, launch.intent.getIntExtra(COUNT, -1))
            assertEquals(2, requireNotNull(launch.intent.extras).size())
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            ActivityUtils.startActivity(
                f.extras(),
                f.host,
                Completion567Target::class.java,
                *emptyArray<View>(),
            )

            val zeroViewLaunch = requireNotNull(f.host.launch)
            assertNull(zeroViewLaunch.options)
            assertEquals(37, zeroViewLaunch.intent.getIntExtra(COUNT, -1))
        }
    }

    /**
     * 用途：验证 startActivity(Bundle, Activity, String, String, vararg View) 同时带入 extras 与共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：ActivityUtils.startActivity(extras, host, packageName, targetName, image, title)。
     * 参数：extras 固定 label=fixed-payload、count=37。
     * 预期：组件为 pkg/Target，extras 两项固定，options 共享名顺序固定。
     * 边界：零共享元素时 options 为 null。
     * 清理：use 关闭夹具。
     */
    @Test
    fun startActivityExtrasActivityPackageClassSharedElementsKeepArguments() {
        Completion567NavigationFixture(false).use { f ->
            ActivityUtils.startActivity(
                f.extras(),
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                f.image,
                f.title,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            assertEquals(37, launch.intent.getIntExtra(COUNT, -1))
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            ActivityUtils.startActivity(
                f.extras(),
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                *emptyArray<View>(),
            )

            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Activity, Intent, int, vararg View) 的请求码、负载与失败边界。
     * 初始化：夹具宿主开启转场并 resume，View 已附着，目标组件已注册。
     * 调用：先以 713 与两个共享元素调用；再撤销解析后重复调用。
     * 参数：richIntent 固定 action/data/type/label/count，requestCode=713。
     * 预期：首次记录 requestCode=713、组件与负载固定、options 共享名固定；不可解析时零分派。
     * 边界：目标不可解析必须返回且不产生平台记录。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultActivityIntentSharedElementsKeepRequestCodeAndPayload() {
        Completion567NavigationFixture(false).use { f ->
            val intent = f.richIntent

            ActivityUtils.startActivityForResult(f.host, intent, REQUEST, f.image, f.title)

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals(Intent.ACTION_VIEW, launch.intent.action)
            assertEquals("content://completion567/first", launch.intent.dataString)
            assertEquals("text/plain", launch.intent.type)
            assertEquals("first", launch.intent.getStringExtra(LABEL))
            assertEquals(11, launch.intent.getIntExtra(COUNT, -1))
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(f.host, intent, REQUEST, f.image, f.title)

            assertEquals(0, f.host.launchCount)
            assertNull(f.host.launch)
            assertNull(Shadows.shadowOf(f.host).nextStartedActivityForResult)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Activity, Class, int, vararg View) 的请求码与共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：先传类与两个共享元素；撤销解析后重复调用。
     * 参数：目标类固定，requestCode=713。
     * 预期：首次 requestCode=713、无 extras、options 共享名固定；不可解析时零分派。
     * 边界：目标不可解析不产生平台记录。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultActivityClassSharedElementsKeepRequestCodeAndNames() {
        Completion567NavigationFixture(false).use { f ->
            ActivityUtils.startActivityForResult(
                f.host,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertNull(launch.intent.extras)
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                f.host,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, f.host.launchCount)
            assertNull(f.host.launch)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, Class, int) 带入 extras 且无选项。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：ActivityUtils.startActivityForResult(extras, host, Target::class.java, 713)。
     * 参数：extras 固定 label=fixed-payload、count=37。
     * 预期：requestCode=713、组件固定、extras 两项固定、options=null。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityClassKeepsPayloadWithoutOptions() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(extras, f.host, Completion567Target::class.java, REQUEST)

            val launch = requireNotNull(f.host.launch)
            assertEquals(1, f.host.launchCount)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            assertEquals(37, launch.intent.getIntExtra(COUNT, -1))
            assertNull(launch.options)

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(extras, f.host, Completion567Target::class.java, REQUEST)

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, Class, int, int, int) 生成固定动画选项。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：ActivityUtils.startActivityForResult(extras, host, Target::class.java, 713, fade_in, fade_out)。
     * 参数：extras 固定两项；动画固定 fade_in/fade_out。
     * 预期：requestCode=713、extras 两项、options 的 animType=1 且 enter/exit/packageName 固定。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityClassAnimationKeepsFixedBundle() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            val options = requireNotNull(launch.options)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))
            assertEquals(f.packageName, options.getString(ANIM_PACKAGE))

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, Class, int, Bundle?) 原样透传选项并支持 null。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次 options 两项固定；null 时 options=null；两次 requestCode 均为 713。
     * 边界：null 选项必须安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityClassOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()
            val supplied = f.options()

            ActivityUtils.startActivityForResult(extras, f.host, Completion567Target::class.java, REQUEST, supplied)

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals("fixed-option", requireNotNull(launch.options).getString(OPTION))
            assertEquals(19, requireNotNull(launch.options).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                Completion567Target::class.java,
                REQUEST,
                null as Bundle?,
            )

            assertEquals(REQUEST, requireNotNull(f.host.launch).requestCode)
            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, Class, int, vararg View) 同时带入 extras 与共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：ActivityUtils.startActivityForResult(extras, host, Target::class.java, 713, image, title)。
     * 参数：extras 固定两项，共享元素顺序 image→title。
     * 预期：requestCode=713、extras 两项、options 共享名顺序固定。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityClassSharedElementsKeepAllArguments() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            assertEquals(37, launch.intent.getIntExtra(COUNT, -1))
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, String, String, int) 的组件与负载。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：ActivityUtils.startActivityForResult(extras, host, packageName, targetName, 713)。
     * 参数：extras 固定两项。
     * 预期：requestCode=713、组件为 pkg/Target、extras 两项、options=null。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityPackageClassKeepsPayloadWithoutOptions() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            assertEquals(37, launch.intent.getIntExtra(COUNT, -1))
            assertNull(launch.options)

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
            )

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, String, String, int, int, int) 的动画选项。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：以包名/类名、extras 与固定动画参数调用。
     * 参数：extras 固定两项，动画 fade_in/fade_out。
     * 预期：requestCode=713、组件固定、options 动画四项固定。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityPackageClassAnimationKeepsFixedBundle() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            val options = requireNotNull(launch.options)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, String, String, int, Bundle?) 的选项透传与 null。
     * 初始化：夹具宿主 resume，目标组件已注册。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次选项两项固定；null 时 options=null。
     * 边界：null 选项安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityPackageClassOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()
            val supplied = f.options()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                supplied,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals("fixed-option", requireNotNull(launch.options).getString(OPTION))
            assertEquals(19, requireNotNull(launch.options).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                null as Bundle?,
            )

            assertNull(requireNotNull(f.host.launch).options)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Activity, String, String, int, vararg View) 的共享元素。
     * 初始化：夹具宿主开启转场并 resume，View 已附着。
     * 调用：以包名/类名、extras 与两个共享元素调用。
     * 参数：extras 固定两项，共享名顺序 image→title。
     * 预期：requestCode=713、组件固定、extras 两项、options 共享名固定。
     * 边界：撤销解析后零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasActivityPackageClassSharedElementsKeepAllArguments() {
        Completion567NavigationFixture(false).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                f.image,
                f.title,
            )

            val launch = requireNotNull(f.host.launch)
            assertEquals(REQUEST, launch.requestCode)
            assertEquals(ComponentName(f.packageName, Completion567Target::class.java.name), launch.intent.component)
            assertEquals("fixed-payload", launch.intent.getStringExtra(LABEL))
            val options = requireNotNull(launch.options)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.host,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, f.host.launchCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, Class, int) 将原始请求码与负载交给已附着片段。
     * 初始化：宿主 resume 后以 commitNow 附着 Completion567Fragment，并断言 fragment.activity 为宿主。
     * 调用：ActivityUtils.startActivityForResult(extras, fragment, Target::class.java, 713)。
     * 参数：extras 固定两项。
     * 预期：片段收到 requestCode=713、组件固定、extras 两项、options=null；宿主收到非 -1 的平台编码请求码。
     * 边界：撤销解析零分派；未附着片段不接收调用（独立夹具验证）。
     * 清理：use 关闭夹具并销毁宿主与片段。
     */
    @Test
    fun resultExtrasFragmentClassKeepsRawRequestAndPayload() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(extras, f.fragment, Completion567Target::class.java, REQUEST)

            assertEquals(1, f.fragment.rawCount)
            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertEquals("fixed-payload", f.fragment.rawIntent!!.getStringExtra(LABEL))
            assertEquals(37, f.fragment.rawIntent!!.getIntExtra(COUNT, -1))
            assertNull(f.fragment.rawOptions)
            assertTrue(requireNotNull(f.host.launch).requestCode != -1)

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(extras, f.fragment, Completion567Target::class.java, REQUEST)

            assertEquals(0, f.fragment.rawCount)
            assertNull(f.host.launch)
        }

        Completion567NavigationFixture(false).use { f ->
            val detached = Completion567Fragment()
            ActivityUtils.startActivityForResult(f.extras(), detached, Completion567Target::class.java, REQUEST)

            assertEquals(0, detached.rawCount)
            assertNull(f.host.launch)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, Class, int, int, int) 的动画选项与原始请求码。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：以 extras、类与固定动画调用。
     * 参数：extras 固定两项，动画 fade_in/fade_out。
     * 预期：片段 requestCode=713，options 动画四项固定，宿主平台请求码非 -1。
     * 边界：撤销解析零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentClassAnimationKeepsRawRequestAndBundle() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-payload", f.fragment.rawIntent!!.getStringExtra(LABEL))
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))
            assertTrue(requireNotNull(f.host.launch).requestCode != -1)

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, f.fragment.rawCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, Class, int, Bundle?) 的选项透传与 null。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次片段 options 两项固定；null 时 options=null；原始请求码均为 713。
     * 边界：null 选项安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentClassOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()
            val supplied = f.options()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                supplied,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-option", requireNotNull(f.fragment.rawOptions).getString(OPTION))
            assertEquals(19, requireNotNull(f.fragment.rawOptions).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                null as Bundle?,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertNull(f.fragment.rawOptions)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, Class, int, vararg View) 的共享元素。
     * 初始化：宿主开启转场并 resume，片段 commitNow 附着，View 已加入内容视图。
     * 调用：以 extras、类与两个共享元素调用。
     * 参数：extras 固定两项，共享名顺序 image→title。
     * 预期：片段 requestCode=713、extras 两项、options 共享名固定。
     * 边界：撤销解析零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentClassSharedElementsKeepAllArguments() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-payload", f.fragment.rawIntent!!.getStringExtra(LABEL))
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, f.fragment.rawCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, String, String, int) 的组件与负载。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：以 extras、包名/类名与 713 调用。
     * 参数：extras 固定两项。
     * 预期：片段 requestCode=713、组件 pkg/Target、extras 两项、options=null。
     * 边界：撤销解析零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentPackageClassKeepsRawRequestAndPayload() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertEquals("fixed-payload", f.fragment.rawIntent!!.getStringExtra(LABEL))
            assertNull(f.fragment.rawOptions)

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
            )

            assertEquals(0, f.fragment.rawCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, String, String, int, int, int) 的动画选项。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：以 extras、包名/类名与固定动画调用。
     * 参数：extras 固定两项，动画 fade_in/fade_out。
     * 预期：片段 requestCode=713，options 动画四项固定。
     * 边界：撤销解析零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentPackageClassAnimationKeepsFixedBundle() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, f.fragment.rawCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, String, String, int, Bundle?) 的选项与 null。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次片段 options 两项固定；null 时 options=null。
     * 边界：null 选项安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentPackageClassOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()
            val supplied = f.options()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                supplied,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-option", requireNotNull(f.fragment.rawOptions).getString(OPTION))
            assertEquals(19, requireNotNull(f.fragment.rawOptions).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                null as Bundle?,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertNull(f.fragment.rawOptions)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Bundle, Fragment, String, String, int, vararg View) 的共享元素。
     * 初始化：宿主开启转场并 resume，片段 commitNow 附着，View 已加入内容视图。
     * 调用：以 extras、包名/类名与两个共享元素调用。
     * 参数：extras 固定两项，共享名顺序 image→title。
     * 预期：片段 requestCode=713、extras 两项、options 共享名固定。
     * 边界：撤销解析零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultExtrasFragmentPackageClassSharedElementsKeepAllArguments() {
        Completion567NavigationFixture(true).use { f ->
            val extras = f.extras()

            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-payload", f.fragment.rawIntent!!.getStringExtra(LABEL))
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )

            f.clearRecords()
            f.unresolveTarget()
            ActivityUtils.startActivityForResult(
                extras,
                f.fragment,
                f.packageName,
                Completion567Target::class.java.name,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, f.fragment.rawCount)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Intent, int, int, int) 的原始请求码与动画选项。
     * 初始化：宿主 resume 并 commitNow 附着片段，richIntent 已注册。
     * 调用：ActivityUtils.startActivityForResult(fragment, richIntent, 713, fade_in, fade_out)。
     * 参数：richIntent 固定 action/data/type/label/count。
     * 预期：片段 requestCode=713、组件与负载固定、options 动画四项固定。
     * 边界：未附着片段不接收调用（独立夹具验证）。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentIntentAnimationKeepsRawRequestAndBundle() {
        Completion567NavigationFixture(true).use { f ->
            ActivityUtils.startActivityForResult(
                f.fragment,
                f.richIntent,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertEquals("content://completion567/first", f.fragment.rawIntent!!.dataString)
            assertEquals("text/plain", f.fragment.rawIntent!!.type)
            assertEquals(Intent.ACTION_VIEW, f.fragment.rawIntent!!.action)
            assertEquals("first", f.fragment.rawIntent!!.getStringExtra(LABEL))
            assertEquals(11, f.fragment.rawIntent!!.getIntExtra(COUNT, -1))
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))
        }

        Completion567NavigationFixture(false).use { f ->
            val detached = Completion567Fragment()
            ActivityUtils.startActivityForResult(
                detached,
                f.richIntent,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, detached.rawCount)
            assertNull(f.host.launch)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Intent, int, Bundle?) 的选项透传与 null。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次片段 options 两项固定；null 时 options=null；请求码均为 713。
     * 边界：null 选项安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentIntentOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(true).use { f ->
            val supplied = f.options()

            ActivityUtils.startActivityForResult(f.fragment, f.richIntent, REQUEST, supplied)

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertEquals("content://completion567/first", f.fragment.rawIntent!!.dataString)
            assertEquals("text/plain", f.fragment.rawIntent!!.type)
            assertEquals(Intent.ACTION_VIEW, f.fragment.rawIntent!!.action)
            assertEquals("first", f.fragment.rawIntent!!.getStringExtra(LABEL))
            assertEquals(11, f.fragment.rawIntent!!.getIntExtra(COUNT, -1))
            assertEquals("fixed-option", requireNotNull(f.fragment.rawOptions).getString(OPTION))
            assertEquals(19, requireNotNull(f.fragment.rawOptions).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(f.fragment, f.richIntent, REQUEST, null as Bundle?)

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertNull(f.fragment.rawOptions)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Intent, int, vararg View) 的共享元素。
     * 初始化：宿主开启转场并 resume，片段 commitNow 附着，View 已加入内容视图。
     * 调用：以 richIntent 与两个共享元素调用。
     * 参数：richIntent 固定负载，共享名顺序 image→title。
     * 预期：片段 requestCode=713、组件固定、options 共享名固定。
     * 边界：未附着片段零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentIntentSharedElementsKeepRequestCodeAndNames() {
        Completion567NavigationFixture(true).use { f ->
            ActivityUtils.startActivityForResult(f.fragment, f.richIntent, REQUEST, f.image, f.title)

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertEquals("content://completion567/first", f.fragment.rawIntent!!.dataString)
            assertEquals("text/plain", f.fragment.rawIntent!!.type)
            assertEquals(Intent.ACTION_VIEW, f.fragment.rawIntent!!.action)
            assertEquals("first", f.fragment.rawIntent!!.getStringExtra(LABEL))
            assertEquals(11, f.fragment.rawIntent!!.getIntExtra(COUNT, -1))
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )
        }

        Completion567NavigationFixture(false).use { f ->
            val detached = Completion567Fragment()
            ActivityUtils.startActivityForResult(detached, f.richIntent, REQUEST, f.image, f.title)

            assertEquals(0, detached.rawCount)
            assertNull(f.host.launch)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Class, int, int, int) 的原始请求码与动画选项。
     * 初始化：宿主 resume 并 commitNow 附着片段，目标组件已注册。
     * 调用：以类与固定动画调用。
     * 参数：目标类固定，动画 fade_in/fade_out。
     * 预期：片段 requestCode=713、无 extras、options 动画四项固定。
     * 边界：未附着片段零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentClassAnimationKeepsRawRequestAndBundle() {
        Completion567NavigationFixture(true).use { f ->
            ActivityUtils.startActivityForResult(
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertNull(f.fragment.rawIntent!!.extras)
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(1, options.getInt(ANIM_TYPE, -1))
            assertEquals(android.R.anim.fade_in, options.getInt(ANIM_ENTER, -1))
            assertEquals(android.R.anim.fade_out, options.getInt(ANIM_EXIT, -1))
        }

        Completion567NavigationFixture(false).use { f ->
            val detached = Completion567Fragment()
            ActivityUtils.startActivityForResult(
                detached,
                Completion567Target::class.java,
                REQUEST,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

            assertEquals(0, detached.rawCount)
            assertNull(f.host.launch)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Class, int, Bundle?) 的选项与 null。
     * 初始化：宿主 resume 并 commitNow 附着片段。
     * 调用：先传固定 options，再传 null。
     * 参数：options 固定 option=fixed-option、optionCount=19。
     * 预期：首次片段 options 两项固定；null 时 options=null。
     * 边界：null 选项安全透传。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentClassOptionsKeepsSuppliedAndNullBoundary() {
        Completion567NavigationFixture(true).use { f ->
            val supplied = f.options()

            ActivityUtils.startActivityForResult(f.fragment, Completion567Target::class.java, REQUEST, supplied)

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals("fixed-option", requireNotNull(f.fragment.rawOptions).getString(OPTION))
            assertEquals(19, requireNotNull(f.fragment.rawOptions).getInt(OPTION_COUNT, -1))

            f.clearRecords()
            ActivityUtils.startActivityForResult(
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                null as Bundle?,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertNull(f.fragment.rawOptions)
        }
    }

    /**
     * 用途：验证 startActivityForResult(Fragment, Class, int, vararg View) 的共享元素。
     * 初始化：宿主开启转场并 resume，片段 commitNow 附着，View 已加入内容视图。
     * 调用：以类与两个共享元素调用。
     * 参数：目标类固定，共享名顺序 image→title。
     * 预期：片段 requestCode=713、无 extras、options 共享名固定。
     * 边界：未附着片段零分派。
     * 清理：use 关闭夹具。
     */
    @Test
    fun resultFragmentClassSharedElementsKeepRequestCodeAndNames() {
        Completion567NavigationFixture(true).use { f ->
            ActivityUtils.startActivityForResult(
                f.fragment,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(REQUEST, f.fragment.rawRequest)
            assertEquals(
                ComponentName(f.packageName, Completion567Target::class.java.name),
                requireNotNull(f.fragment.rawIntent).component,
            )
            assertNull(f.fragment.rawIntent!!.extras)
            val options = requireNotNull(f.fragment.rawOptions)
            assertEquals(5, options.getInt(ANIM_TYPE, -1))
            assertEquals(
                listOf("completion567-image", "completion567-title"),
                options.getStringArrayList(SHARED_NAMES),
            )
        }

        Completion567NavigationFixture(false).use { f ->
            val detached = Completion567Fragment()
            ActivityUtils.startActivityForResult(
                detached,
                Completion567Target::class.java,
                REQUEST,
                f.image,
                f.title,
            )

            assertEquals(0, detached.rawCount)
            assertNull(f.host.launch)
        }
    }
}
