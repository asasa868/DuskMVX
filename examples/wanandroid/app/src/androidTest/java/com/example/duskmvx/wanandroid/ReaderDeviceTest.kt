package com.example.duskmvx.wanandroid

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

/** 保留旧分页、刷新、重试、取消与共享模型行为，新增五页和二级返回验证。 */
class ReaderDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){backend=MockWanServer();app.storage.saveUser(User());app.storage.updateSettings {WanSettings()};app.cookies.clear()}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    private fun launch(){scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
    // 页面启动后由组合效果首次写入首页，等待期间可能尚无此键。
    private fun homePageOrNull() = read { it.model.state.value.pages[PageKey(Feed.HOME)] }
    private fun page() = checkNotNull(homePageOrNull()) { "首页状态缺失" }
    private fun <T> read(block:(MainActivity)->T):T {
        var result:Result<T>?=null
        scenario!!.withActivity {result=runCatching{block(it)}}
        return checkNotNull(result){"Activity 场景未执行"}.getOrThrow()
    }
    private fun ready() {
        try {
            compose.waitUntilEvidence(15000) {
                homePageOrNull()?.let { it.items.isNotEmpty() && !it.loading } == true
            }
        } catch (error: Throwable) {
            capture("failure-current")
            throw AssertionError("首页未就绪：${homePageOrNull()}；受控服务请求=${backend.paths}；地址=${backend.base}", error)
        }
    }
    private fun capture(name:String){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun fivePrimaryPagesAndSecondaryReturnKeepSharedModel(){
        launch();ready()
        val identity=read{System.identityHashCode(it.model)}
        for(index in 0..4){
            compose.onNodeWithTag(WanTestTags.NAV+index).performClick().assertIsSelected()
            if(index<4){val key=PageKey(listOf(Feed.HOME,Feed.TREE,Feed.WX_CHAPTERS,Feed.NAV)[index]);compose.waitUntilEvidence(10000){read{it.model.state.value.pages[key]?.items?.isNotEmpty()==true || it.model.state.value.pages[key]?.items?.isNotEmpty()==true}}}
            for(mode in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=mode)};compose.waitForIdle();android.os.SystemClock.sleep(200);capture("T3-primary-$index-$mode")}
        }
        app.storage.updateSettings{it.copy(darkMode="light")}
        compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1))
        compose.onNodeWithTag(WanTestTags.ARTICLE+1).performClick()
        compose.onNodeWithTag(WanTestTags.BACK).assertIsDisplayed().performClick()
        compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected()
        scenario!!.recreate();ready();assertEquals(identity,read{System.identityHashCode(it.model)})
        assertEquals(20,page().items.size);capture("T3-navigation")
    }
    @Test fun realReaderSupportsPagingRefreshChannelsDetailAndSharedModel(){
        launch();ready()
        val before=backend.paths.count{it.startsWith("/article/list/0/")}
        compose.onNodeWithTag(WanTestTags.LIST).performTouchInput{swipeDown()}
        compose.waitUntilEvidence(10000){backend.paths.count{it.startsWith("/article/list/0/")}>before} ; ready()
        repeat(8){compose.onNodeWithTag(WanTestTags.LIST).performTouchInput{swipeUp()}}
        compose.waitUntilEvidence(10000){(page().next)>1}
        assertEquals(40,page().items.size);assertTrue(page().over)
        compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.onNodeWithTag("banner").assertIsDisplayed();compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1));compose.onNodeWithTag(WanTestTags.ARTICLE+1).assertIsDisplayed();capture("pagination-and-top")
    }
    @Test fun disconnectedRefreshPreservesContentAndRetryRecovers(){
        launch();ready();backend.fail.set(true)
        scenario!!.withActivity{it.model.refresh(PageKey(Feed.HOME))}
        compose.waitUntilEvidence(10000){page().error != null}
        assertEquals(20,page().items.size);capture("refresh-error")
        backend.fail.set(false);compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.RETRY))
        compose.onNodeWithTag(WanTestTags.RETRY).performClick();ready()
        assertFalse(page().error != null);assertEquals(1,page().next);capture("refresh-recovered")
    }
    @Test fun disconnectedFirstLoadCanRetryWithoutCrash(){
        backend.fail.set(true);launch();compose.waitUntilEvidence(10000){homePageOrNull()?.error != null}
        assertTrue(page().items.isEmpty());compose.onNodeWithTag(WanTestTags.RETRY).assertIsDisplayed()
        backend.fail.set(false);compose.onNodeWithTag(WanTestTags.RETRY).performClick();ready()
        assertFalse(page().error != null);assertEquals(20,page().items.size);capture("first-load-retried")
    }
    @Test fun weakNetworkCancellationDoesNotBecomeFailure(){
        launch();ready();backend.delay.set(2000)
        val homeKey=PageKey(Feed.HOME)
        var running=false
        scenario!!.withActivity{it.model.refresh(homeKey);running=it.model.state.value.pages[homeKey]?.loading==true;it.model.cancel(homeKey)}
        assertTrue("必须实际观察到运行任务",running)
        compose.waitUntilEvidence(10000){read{val current=it.model.state.value.pages[homeKey];current!=null && !current.loading && current.cancelled}}
        assertFalse(page().error != null);assertFalse(page().loading);assertEquals(20,page().items.size);capture("cancelled-request")
    }
    @Test fun wideWindowShowsRailAndDetailPaneAndRestoresDevice(){
        val device=UiDevice.getInstance(instrumentation)
        try {
            // 根据实际屏宽计算密度，保证小屏真机也越过双栏断点。
            val density = (device.displayWidth * 160 / 960).coerceAtLeast(72)
            device.executeShellCommand("wm density $density")
            compose.waitUntilEvidence(15000, "等系统下发双栏配置") { app.resources.configuration.screenWidthDp >= 840 }
            launch();ready();compose.onNodeWithTag(WanTestTags.NAV+1).performClick()
            compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.WIDE).fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithTag(WanTestTags.WIDE).assertIsDisplayed();compose.onNodeWithTag(WanTestTags.NAV+1).assertIsSelected()
            capture("T3-wide-rail-and-pane")
        }finally{
            // 先恢复密度并等配置下发，再结束页面；否则紧接的用例收尾会卡在 STOPPING。
            try {
                device.executeShellCommand("wm density reset");settleDisplay(device)
            } finally {
                try { closeScenario(compose,scenario) } finally { scenario=null }
            }
        }
    }

    /** 等显示参数真正下发：`wm ... reset` 返回后配置变更仍在异步传播，过渡期建页会停在暂停态。 */
    private fun settleDisplay(device:UiDevice){
        val deadline=android.os.SystemClock.elapsedRealtime()+15000
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            val current=device.executeShellCommand("wm density")
            if(!current.contains("Override density"))break
            android.os.SystemClock.sleep(200)
        }
        device.waitForIdle()
        android.os.SystemClock.sleep(1500)
    }
}
