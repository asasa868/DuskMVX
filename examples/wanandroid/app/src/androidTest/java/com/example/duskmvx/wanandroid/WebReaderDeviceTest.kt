package com.example.duskmvx.wanandroid

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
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

/** 新阅读器的正文、即时字号、失败、超时、返回与释放必须在设备上成立。 */
class WebReaderDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    private var offlineReading = true
    @Before fun setup(){offlineReading=app.featureFlags.offlineReading();app.featureFlags.setOfflineReading(false);backend=MockWanServer();app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User());app.cookies.clear()}
    @After fun cleanup(){try { closeScenario(compose,scenario) } finally { backend.close();app.featureFlags.setOfflineReading(offlineReading) }}
    private fun launch(){scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));compose.waitUntilEvidence(15000){compose.onAllNodesWithTag(WanTestTags.LIST).fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1));compose.onNodeWithTag(WanTestTags.ARTICLE+1).performClick()}
    private fun status(value:String,timeout:Long=15000){compose.waitUntilEvidence(timeout){compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()}}
    private fun web(view:View):WebView?=if(view is WebView)view else if(view is ViewGroup)(0 until view.childCount).firstNotNullOfOrNull{web(view.getChildAt(it))}else null
    private fun capture(name:String){compose.waitForIdle();android.os.SystemClock.sleep(400);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun bodyAndSettingsAreLiveAndLeavingReleasesView(){
        launch();status("原文加载完成");capture("T7-reader-light")
        var before:WebView?=null
        scenario!!.withActivity{before=web(it.window.decorView);assertNotNull(before);assertTrue(before!!.settings.javaScriptEnabled);assertFalse(before!!.settings.allowFileAccess);assertFalse(before!!.settings.allowContentAccess)}
        app.storage.updateSettings{it.copy(textZoom=140,darkMode="dark")};compose.waitForIdle();scenario!!.withActivity{assertEquals(140,web(it.window.decorView)!!.settings.textZoom)};capture("T7-reader-dark")
        compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected();compose.waitForIdle();assertNull(before!!.parent)
    }
    @Test fun httpErrorHasRecoveryAndDoesNotCoverNavigation(){
        backend.webStatus.set(503);launch();status("原文服务器返回 503，请重试");capture("T7-http-error")
        backend.webStatus.set(200);compose.onNodeWithTag(WanTestTags.READER_RETRY).performClick();status("原文加载完成");capture("T7-http-recovered")
    }
    @Test fun timeoutCanRetryWithFreshView(){
        backend.webDelay.set(24000);launch()
        // 阅读页的超时是 LaunchedEffect 里的 delay(20000)：界面测试里效果协程跑在测试调度器上，这段延时按虚拟时间走，只有测试线程推进主时钟才前进。
        // 等待循环每轮只推 16 毫秒虚拟时间、真实睡 10 毫秒，要循环约 1250 轮才到点；替身服务器的 24 秒延迟却是真实时间，
        // 循环一慢页面就先加载完、超时效果被取消。这里显式把虚拟时间推过应用的超时时长，让超时确定性地先到达，不依赖循环速度。
        compose.mainClock.advanceTimeBy(21000)
        status("原文加载超时（20 秒），请重试",30000);capture("T7-timeout")
        backend.webDelay.set(0);compose.onNodeWithTag(WanTestTags.READER_RETRY).performClick();status("原文加载完成");capture("T7-timeout-recovered")
    }
    @Test fun loadingDoesNotBlockBack(){backend.webDelay.set(24000);launch();compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected();capture("T7-returned-loading")}
    @Test fun mainDocumentFailureAfterHistoryAllowsToolbarAndSystemBack(){
        for(systemBack in listOf(false,true)) {
            backend.webStatus.set(200);launch();status("原文加载完成")
            scenario!!.withActivity { web(it.window.decorView)!!.loadUrl(backend.base+"web/history") }
            compose.waitUntilEvidence(15000){backend.paths.any{it=="/web/history"}}
            var hasHistory=false
            // 历史条目提交后仍可能在加载，等正文完成后再注入下一次主文档失败。
            compose.waitUntilEvidence(15000){scenario!!.withActivity{val page=web(it.window.decorView);hasHistory=page?.canGoBack()==true && page.url==backend.base+"web/history" && page.progress==100};hasHistory}
            status("原文加载完成")
            backend.webStatus.set(503)
            scenario!!.withActivity { web(it.window.decorView)!!.loadUrl(backend.base+"web/failure") }
            status("原文服务器返回 503，请重试");compose.waitForIdle()
            capture("review-reader-history-error-"+systemBack)
            if(systemBack)UiDevice.getInstance(instrumentation).pressBack() else compose.onNodeWithTag(WanTestTags.BACK).performClick()
            compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.NAV+0).fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected()
            closeScenario(compose,scenario);scenario=null
        }
    }
    @Test fun recreatedThemeKeepsTheCurrentWebViewAndBackWorks(){
        launch();status("原文加载完成")
        app.storage.updateSettings{it.copy(darkMode="dark")}
        compose.waitForIdle();status("原文加载完成")
        scenario!!.withActivity{assertNotNull(web(it.window.decorView));web(it.window.decorView)!!.loadUrl(backend.base+"web/theme-history")}
        var canBack=false
        compose.waitUntilEvidence(15000){scenario!!.withActivity{canBack=web(it.window.decorView)?.canGoBack()==true};canBack}
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.waitUntilEvidence(10000){var isStart=false;scenario!!.withActivity{isStart=web(it.window.decorView)?.url==backend.base+"web/ok?id=1"};isStart}
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected()
    }
    @Test fun tutorialNextAndPreviousKeepTheCurrentInstanceForHistoryBack(){
        launch();status("原文加载完成");compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.onNodeWithTag(WanTestTags.NAV+1).performClick();compose.onNodeWithTag(WanTestTags.TAB+"1-2").performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("移动开发").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("移动开发").performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.ARTICLE+1).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.ARTICLE+1).performClick();status("原文加载完成")
        for((button,theme) in listOf("reader-next" to "light","reader-previous" to "dark")){
            app.storage.updateSettings{it.copy(darkMode=theme)};compose.onNodeWithTag(button).performClick();status("原文加载完成")
            scenario!!.withActivity{web(it.window.decorView)!!.loadUrl(backend.base+"web/tutorial-"+theme)}
            compose.waitUntilEvidence(15000){var ready=false;scenario!!.withActivity{ready=web(it.window.decorView)?.canGoBack()==true};ready}
            capture("review-tutorial-reader-"+theme);compose.onNodeWithTag(WanTestTags.BACK).performClick()
            compose.waitUntilEvidence(10000){var ready=false;scenario!!.withActivity{ready=web(it.window.decorView)?.url==backend.base+"web/ok?id="+(if(button=="reader-next")2 else 1)};ready}
        }
        compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.onNodeWithTag(WanTestTags.ARTICLE+1).assertExists()
    }
}
