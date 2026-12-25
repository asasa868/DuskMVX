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

/** 第二轮使用真实界面验证链接入口、提示顺序、置顶选中及退出反馈。 */
class SecondReviewDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    @get:Rule(order = 2) val testName=org.junit.rules.TestName()
    private lateinit var backend:MockWanServer
    private lateinit var scenario:ActivityScenario<MainActivity>
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){
        backend=MockWanServer();backend.internalBanner.set(true)
        app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User(id=99));app.cookies.clear()
        scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        compose.waitUntilEvidence(15000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()}
    }
    @After fun cleanup(){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};File(dir,"second-requests-"+testName.methodName+".json").writeText(evidenceJson(backend.paths));closeScenario(compose,scenario);backend.close()}
    private fun menu(feed:Feed){compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick()}
    private fun requested(path:String){compose.waitUntilEvidence(15000){backend.paths.contains(path)};compose.waitForIdle()}
    private fun captures(name:String){for(theme in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=theme)};compose.waitForIdle();android.os.SystemClock.sleep(300);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);assertTrue(device.takeScreenshot(File(dir,"second-$name-$theme.png")));device.dumpWindowHierarchy(File(dir,"second-$name-$theme.xml"))}}
    @Test fun bannerReaderCollectsLinkRatherThanBannerId(){
        compose.onAllNodesWithText("发现值得读的好内容",substring=true).onFirst().performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithContentDescription("收藏文章").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("收藏文章").performClick()
        compose.waitUntilEvidence(10000){backend.paths.any{it=="/lg/collect/add/json" || Regex("/lg/collect/[0-9]+/json").matches(it)}}
        assertTrue(backend.paths.contains("/lg/collect/add/json"))
        assertFalse(backend.paths.any{Regex("/lg/collect/[0-9]+/json").matches(it)})
        compose.mainClock.advanceTimeBy(1000);compose.waitForIdle();android.os.SystemClock.sleep(800);captures("banner-reader")
    }
    @Test fun savedWebsiteReaderCollectsLinkRatherThanWebsiteId(){
        backend.toolRows+=mapOf("id" to 30,"name" to "站内导航网站","link" to "https://www.wanandroid.com/navi")
        menu(Feed.USER_TOOLS);compose.waitUntilEvidence(10000){compose.onAllNodesWithText("站内导航网站").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("站内导航网站").performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithContentDescription("收藏文章").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("收藏文章").performClick()
        compose.waitUntilEvidence(10000){backend.paths.any{it=="/lg/collect/add/json" || Regex("/lg/collect/[0-9]+/json").matches(it)}}
        assertTrue(backend.paths.contains("/lg/collect/add/json"));assertFalse(backend.paths.any{Regex("/lg/collect/[0-9]+/json").matches(it)})
        compose.mainClock.advanceTimeBy(1000);compose.waitForIdle();android.os.SystemClock.sleep(800);captures("website-reader")
    }
    @Test fun twoRapidTodoDeletionsEachKeepTheirOwnUndo(){
        backend.todoRows+=mapOf("id" to 710,"title" to "第一条撤销","content" to "连续删除仍能恢复","dateStr" to "2026-12-08","status" to 0,"type" to 1,"priority" to 1)
        backend.todoRows+=mapOf("id" to 711,"title" to "第二条撤销","content" to "连续删除仍能恢复","dateStr" to "2026-12-08","status" to 0,"type" to 1,"priority" to 1)
        menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+710).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+710).performClick()
        compose.waitUntilEvidence(10000){var running=true;scenario.withActivity{running=it.model.state.value.actionRunning};!running && backend.todoRows.size==1 && compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty() && compose.onAllNodesWithTag(WanTestTags.DELETE+711).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+711).performClick();compose.waitUntilEvidence(10000){backend.todoRows.isEmpty()}
        compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(10000){backend.todoRows.size==1}
        assertEquals("第一条撤销",backend.todoRows.single()["title"])
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        captures("queued-undo");compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(10000){backend.todoRows.size==2}
        assertEquals(setOf("第一条撤销","第二条撤销"),backend.todoRows.map{it["title"]}.toSet())
    }
    @Test fun pinnedFavoriteUpdatesItsToggleAndGuestNeverKeepsItSelected(){
        compose.awaitTag(WanTestTags.FAVORITE+101,description="等待置顶文章收藏按钮")
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.FAVORITE+101))
        compose.onNodeWithTag(WanTestTags.FAVORITE+101).assertIsOff().performClick()
        compose.waitUntilEvidence(10000){var selected=false;scenario.withActivity{selected=it.model.isFavorite(it.model.state.value.top.single())};selected}
        compose.onNodeWithTag(WanTestTags.FAVORITE+101).assertIsOn();captures("pinned-favorite")
        scenario.withActivity{it.model.logout()};compose.waitUntilEvidence(10000){app.storage.user.value.id==0}
        compose.onNodeWithTag(WanTestTags.FAVORITE+101).assertIsOff()
    }
    @Test fun pendingLogoutDisablesEntryShowsFeedbackAndEndsAsGuest(){
        compose.onNodeWithTag(WanTestTags.NAV+4).performClick()
        compose.onNodeWithTag("profile-list").performScrollToNode(hasText("退出登录"))
        backend.delay.set(8000);compose.onNodeWithText("退出登录").performClick();requested("/user/logout/json")
        compose.onNodeWithText("正在退出登录").assertIsDisplayed().assertIsNotEnabled();captures("logout-pending")
        compose.waitUntilEvidence(20000){app.storage.user.value.id==0};backend.delay.set(0)
        compose.onNodeWithTag("profile-list").performScrollToIndex(0);compose.onNodeWithTag(WanTestTags.LOGIN).assertIsEnabled();captures("profile-guest")
    }
}
