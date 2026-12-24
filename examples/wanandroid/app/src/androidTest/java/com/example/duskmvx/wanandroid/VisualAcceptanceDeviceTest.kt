package com.example.duskmvx.wanandroid

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 同一产物核验昼夜、放大字体、最小宽度与双栏，结束恢复设备设置。 */
class VisualAcceptanceDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    private val device=UiDevice.getInstance(instrumentation)

    /** 取证不要求严格空闲：改配置后旧窗口的动画回调会被丢弃，此时无界的 waitForIdle 会永远等不到下一帧
     *  （2.3.0 发布轮询在 CI 上就是这样卡满 300 秒看门狗）。这里只限时推进测试帧并留出真实绘制时间；
     *  截图本身失败仍由 captureScreenshot 抛错，不静默放过。 */
    private fun settle(){repeat(3){compose.mainClock.advanceTimeByFrame()};android.os.SystemClock.sleep(700)}

    private fun capture(name:String){settle();val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}

    private fun currentPage(scenario:ActivityScenario<MainActivity>)=scenario.withActivity(5000,"读取当前页面"){it}

    /** 改配置会重建页面；若在重建窗口内先进入 Compose 的空闲等待，框架会把帧回调挂到正在销毁的旧窗口上，
     *  之后永远等不到下一帧。这里只用限时主线程读取（不经过 Compose 同步）确认新页面已重建并完成首帧布局。 */
    private fun awaitRecreated(scenario:ActivityScenario<MainActivity>,before:Activity,description:String,timeoutMs:Long=20000){
        compose.waitUntilEvidence(timeoutMs,description) {
            runCatching{scenario.withActivity(2000,description){activity->
                activity!==before&&!activity.isDestroyed&&!activity.isFinishing&&activity.window.decorView.let{it.isAttachedToWindow&&it.width>0&&it.height>0}
            }}.getOrDefault(false)
        }
    }

    @Test fun primaryScreensHaveStableLayoutInAllRequiredConfigurations(){
        val offlineReading=app.featureFlags.offlineReading()
        val font=device.executeShellCommand("settings get system font_scale").trim()
        val animation=listOf("window_animation_scale","transition_animation_scale","animator_duration_scale").associateWith{device.executeShellCommand("settings get global $it").trim()}
        MockWanServer().use{backend->
            try {
                app.featureFlags.setOfflineReading(false)
                device.executeShellCommand("wm size reset");device.executeShellCommand("wm density reset");device.executeShellCommand("settings put system font_scale 1.0")
                app.storage.saveUser(User());app.storage.updateSettings{WanSettings(darkMode="light")}
                ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).useScenario(compose) {scenario->
                    compose.waitUntilEvidence(15000){backend.paths.any{it.startsWith("/article/list/")}}
                    for(mode in listOf("light","dark")) {app.storage.updateSettings{it.copy(darkMode=mode)};for(index in 0..4){compose.onNodeWithTag(WanTestTags.NAV+index).performClick().assertIsSelected();capture("T10-primary-$index-$mode")}}
                    app.storage.updateSettings{it.copy(darkMode="light")}
                    var page=currentPage(scenario)
                    device.executeShellCommand("settings put system font_scale 1.3");awaitRecreated(scenario,page,"字体放大后页面重建")
                    for(index in 0..4){compose.onNodeWithTag(WanTestTags.NAV+index).performClick().assertIsSelected();capture("T10-font130-$index")}
                    page=currentPage(scenario)
                    device.executeShellCommand("settings put system font_scale 1.0");device.executeShellCommand("wm size 1080x1920");device.executeShellCommand("wm density 480");awaitRecreated(scenario,page,"最小宽度配置后页面重建")
                    for(index in 0..4){compose.onNodeWithTag(WanTestTags.NAV+index).performClick().assertIsSelected();capture("T10-min360-$index")}
                    page=currentPage(scenario)
                    device.executeShellCommand("wm size 1400x1000");device.executeShellCommand("wm density 160");awaitRecreated(scenario,page,"双栏配置后页面重建")
                    for(index in 0..4){compose.onNodeWithTag(WanTestTags.NAV+index).performClick().assertIsSelected();capture("T10-wide-$index")}
                    compose.onNodeWithTag(WanTestTags.NAV+2).performClick()
                    compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.ARTICLE+21).fetchSemanticsNodes().isNotEmpty()}
                    compose.onNodeWithTag(WanTestTags.ARTICLE+21).performClick()
                    try {
                        compose.waitUntilEvidence(15000){compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty()}
                    } catch (failure: Throwable) {
                        capture("T10-wide-reader-failed")
                        throw failure
                    }
                    compose.onNodeWithTag(WanTestTags.WIDE).assertIsDisplayed()
                    val pane=compose.onNodeWithTag(WanTestTags.WIDE).fetchSemanticsNode().boundsInRoot
                    assertTrue("宽屏正文栏必须至少 360dp：$pane",pane.width >= 360f)
                    capture("T10-wide-reader")
                    compose.onNodeWithTag(WanTestTags.BACK).performClick()
                    animation.keys.forEach{device.executeShellCommand("settings put global $it 0")};compose.onNodeWithTag(WanTestTags.NAV+0).performClick();capture("T10-animations-off")
                }
            }finally {
                app.featureFlags.setOfflineReading(offlineReading)
                device.executeShellCommand("wm size reset");device.executeShellCommand("wm density reset");device.executeShellCommand("settings put system font_scale $font");animation.forEach{(key,value)->device.executeShellCommand("settings put global $key $value")}
            }
        }
    }
}
