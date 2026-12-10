package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dawn.page.PageLoadStatus
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 真实站点仅复用仓外专用账号，不重复注册，不重复既有写入探测。 */
class LiveNetworkDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    private val device=UiDevice.getInstance(instrumentation)
    private fun capture(name:String){compose.waitForIdle();android.os.SystemClock.sleep(500);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};assertTrue(device.takeScreenshot(File(dir,"$name.png")));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun realPrimaryPagesReaderAndAuthenticatedMenus(){
        coil3.SingletonImageLoader.get(app).memoryCache?.clear()
        coil3.SingletonImageLoader.get(app).diskCache?.clear()
        app.storage.saveUser(User());app.cookies.clear();app.configureBaseUrl("https://wanandroid.com/");app.storage.updateSettings{WanSettings(darkMode="light")}
        ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url","https://wanandroid.com/").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).useScenario(compose){scenario->
            fun awaitPage(key:PageKey){compose.waitUntilEvidence(45000){var done=false;scenario.withActivity {val paged=it.model.pageListState(key)?.value;done=if(paged!=null) paged.hasLoaded && !paged.isRefreshing else {val page=it.model.state.value.pages[key];page?.started==true && !page.loading}};done};scenario.withActivity{val paged=it.model.pageListState(key)?.value;if(paged!=null){assertFalse("真实接口加载失败："+key,paged.refreshStatus is PageLoadStatus.Error);assertTrue(paged.items.isNotEmpty())}else{assertNull("真实接口加载失败："+key,it.model.state.value.pages[key]?.error);assertTrue(it.model.state.value.pages[key]?.items?.isNotEmpty()==true)}}}
            awaitPage(PageKey(Feed.HOME))
            compose.waitUntilEvidence(45000){var ids=emptyList<Int>();scenario.withActivity{ids=it.model.state.value.banners.map{banner->banner.id}};ids.any{id->compose.onAllNodesWithTag("banner-image-loaded-"+id,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()}}
            for(mode in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=mode)};capture("review-real-home-"+mode)}
            app.storage.updateSettings{it.copy(darkMode="light")};capture("T10-real-home")
            for((index,key)in listOf(1 to PageKey(Feed.TREE),2 to PageKey(Feed.WX_CHAPTERS),3 to PageKey(Feed.NAV))){compose.onNodeWithTag(WanTestTags.NAV+index).performClick();awaitPage(key);capture("T10-real-primary-$index")}
            compose.onNodeWithTag(WanTestTags.NAV+0).performClick();compose.onNodeWithTag(WanTestTags.LIST).performTouchInput{swipeUp()};compose.waitForIdle()
            var first:Article?=null;scenario.withActivity{first=it.model.pageListState(PageKey(Feed.HOME))!!.value.items.first().let(it.model.client::article)}
            compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+first!!.id));compose.onNodeWithTag(WanTestTags.ARTICLE+first!!.id).performClick()
            compose.waitUntilEvidence(30000){compose.onAllNodesWithText("原文加载完成").fetchSemanticsNodes().isNotEmpty()};capture("T10-real-reader");compose.onNodeWithTag(WanTestTags.BACK).performClick()
            compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick()
            val args=InstrumentationRegistry.getArguments();val username=requireNotNull(args.getString("wan_username"));val password=requireNotNull(args.getString("wan_password"))
            compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput(username);compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput(password);compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitUntilEvidence(30000){app.storage.user.value.id>0};capture("T10-real-profile")
            for(feed in listOf(Feed.COINS,Feed.RANKING,Feed.UNREAD,Feed.COLLECTIONS,Feed.USER_TOOLS,Feed.SHARES,Feed.PRIVATE,Feed.TODOS)) {
                compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick()
                compose.waitUntilEvidence(30000){var finished=false;scenario.withActivity{val page=it.model.state.value.pages.entries.lastOrNull{(key,_)->key.feed==feed}?.value;finished=page?.started==true && !page.loading};finished}
                scenario.withActivity{val page=it.model.state.value.pages.entries.last{(key,_)->key.feed==feed}.value;assertNull("真实账号接口失败："+feed,page.error)}
                capture("T10-real-account-"+feed.name);compose.onNodeWithTag(WanTestTags.BACK).performClick()
            }
            scenario.withActivity{it.model.logout()};compose.waitUntilEvidence(15000){app.storage.user.value.id==0};assertTrue(app.cookies.loadForRequest(okhttp3.HttpUrl.Builder().scheme("https").host("wanandroid.com").build()).isEmpty())
        }
    }
}
