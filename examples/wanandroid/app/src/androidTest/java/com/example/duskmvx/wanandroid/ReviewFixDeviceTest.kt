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

/** 评审修复必须通过当前界面、服务器请求和活动重建共同验收。 */
class ReviewFixDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private lateinit var scenario:ActivityScenario<MainActivity>
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){backend=MockWanServer();app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User(id=99));app.cookies.clear();scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));compose.waitUntilEvidence(15000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()}}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    private fun requested(path:String){compose.waitUntilEvidence(15000){backend.paths.any{it==path}};compose.waitForIdle()}
    private fun menu(feed:Feed){compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick()}
    private fun capture(name:String){compose.waitForIdle();android.os.SystemClock.sleep(400);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun toolbarRefreshRetainsTodoFiltersInBothThemes(){
        backend.todoRows+=mapOf("id" to 700,"title" to "已完成的筛选项","content" to "刷新仍使用当前条件","dateStr" to "2026-12-08","status" to 1,"type" to 1,"priority" to 2)
        menu(Feed.TODOS);compose.onNodeWithText("已完成",substring=false).performClick()
        val path="/lg/todo/v2/list/1/json?status=1&orderby=4";requested(path)
        for(theme in listOf("light","dark")){
            app.storage.updateSettings{it.copy(darkMode=theme)};compose.waitForIdle()
            val before=backend.paths.count{it==path}
            compose.onNodeWithTag(WanTestTags.REFRESH).performClick()
            compose.waitUntilEvidence(10000){backend.paths.count{it==path}==before+1}
            compose.onNodeWithText("已完成的筛选项").assertIsDisplayed();capture("review-todos-filter-"+theme)
        }
    }
    @Test fun readMessageRefreshKeepsUnreadBadgeAndCurrentTab(){
        menu(Feed.UNREAD);requested("/message/lg/unread_list/1/json")
        compose.onNodeWithText("已读消息",substring=false).performClick();requested("/message/lg/readed_list/1/json")
        scenario.withActivity{it.model.account()};compose.waitUntilEvidence(10000){var count=0;scenario.withActivity{count=it.model.state.value.unread};count==2}
        val unreadBefore=backend.paths.count{it.startsWith("/message/lg/unread_list/")}
        val readBefore=backend.paths.count{it.startsWith("/message/lg/readed_list/")}
        compose.onNodeWithTag(WanTestTags.REFRESH).performClick()
        compose.waitUntilEvidence(10000){backend.paths.count{it.startsWith("/message/lg/readed_list/")}==readBefore+1}
        compose.waitForIdle();assertEquals(unreadBefore,backend.paths.count{it.startsWith("/message/lg/unread_list/")})
        scenario.withActivity{assertEquals(2,it.model.state.value.unread)}
        for(theme in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=theme)};capture("review-read-messages-"+theme)}
    }
    @Test fun changedMavenQueryIsTheTargetOfToolbarRefresh(){
        compose.onNodeWithTag(WanTestTags.NAV+3).performClick();compose.onNodeWithTag(WanTestTags.TAB+"3-3").performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("androidx.compose").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("androidx.compose").performClick();requested("/maven_pom/search/json?k=androidx.compose")
        compose.onNode(hasSetTextAction()).performTextReplacement("androidx.lifecycle");compose.onNodeWithText("查询",substring=false).performClick()
        val path="/maven_pom/search/json?k=androidx.lifecycle";requested(path);val before=backend.paths.count{it==path}
        compose.onNodeWithTag(WanTestTags.REFRESH).performClick();compose.waitUntilEvidence(10000){backend.paths.count{it==path}==before+1}
    }
    @Test fun deletionUndoSurvivesActivityRecreation(){
        backend.todoRows+=mapOf("id" to 701,"title" to "重建后可撤销","content" to "保留完成状态","dateStr" to "2026-12-08","status" to 1,"type" to 1,"priority" to 2)
        menu(Feed.TODOS);compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+701).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+701).performClick();compose.waitUntilEvidence(10000){backend.todoRows.isEmpty()}
        compose.onNodeWithText("撤销").assertIsDisplayed();scenario.recreate()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        capture("review-undo-recreated");compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(10000){backend.todoRows.size==1 && backend.todoRows.first()["status"]==1}
        assertEquals(2,backend.todoRows.first()["priority"])
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        compose.onNodeWithTag("profile-list").performScrollToIndex(0)
        for(theme in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=theme)};capture("review-profile-"+theme)}
    }
    @Test fun cancelledInitialLoadShowsRecoveryInsteadOfEmptyContent(){
        backend.delay.set(4000);compose.onNodeWithTag(WanTestTags.TAB+"0-1").performClick()
        requested("/wenda/list/1/json")
        // 等分页动画完成再定位，避免相邻页的加载按钮参与同一次匹配。
        compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()
        val questionPage=hasAnyAncestor(hasTestTag("feed-page-"+PageKey(Feed.QA).taskKey))
        compose.onNode(hasTestTag(WanTestTags.CANCEL) and questionPage).performClick();compose.onNodeWithText("请求已取消").assertIsDisplayed()
        compose.onNodeWithText("下拉刷新或点击按钮重新加载").assertIsDisplayed()
        backend.delay.set(0);compose.onNode(hasTestTag(WanTestTags.RETRY) and questionPage).performClick()
        compose.waitUntilEvidence(15000){compose.onAllNodesWithTag(WanTestTags.ARTICLE+21).fetchSemanticsNodes().isNotEmpty()}
    }
    @Test fun appendFailureButtonRetriesTheFailedPage(){
        compose.awaitHomeArticle(10000)
        backend.fail.set(true);compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.MORE))
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("重试加载").fetchSemanticsNodes().isNotEmpty()}
        val before=backend.paths.count{it=="/article/list/1/json"}
        backend.fail.set(false);compose.onNodeWithTag(WanTestTags.MORE).performClick()
        compose.waitUntilEvidence(10000){backend.paths.count{it=="/article/list/1/json"}==before+1}
        compose.waitUntilEvidence(10000){var count=0;scenario.withActivity{count=it.model.state.value.pages.getValue(PageKey(Feed.HOME)).items.size};count==40}
        scenario.withActivity{assertEquals(40,it.model.state.value.pages.getValue(PageKey(Feed.HOME)).items.size)}
    }
    @Test fun noImagesAlsoPreventsWebsiteIcons(){
        app.storage.updateSettings{it.copy(noImages=true)}
        compose.onNodeWithTag(WanTestTags.NAV+3).performClick();compose.onNodeWithTag(WanTestTags.TAB+"3-1").performClick()
        requested("/friend/json");compose.onAllNodesWithText("开发者工具").onFirst().assertExists();compose.waitForIdle()
        assertFalse(backend.paths.contains("/image/site.png"))
        app.storage.updateSettings{it.copy(noImages=false)};requested("/image/site.png")
    }
}
