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

/** 第三轮验证收藏记录身份、会话页恢复与可中断的撤销提示。 */
class ThirdReviewDeviceTest {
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
    @After fun cleanup(){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};File(dir,"third-requests-"+testName.methodName+".json").writeText(evidenceJson(backend.paths));closeScenario(compose,scenario);backend.close()}
    private fun menu(feed:Feed){
        compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()
        compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("profile-list").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick()
    }
    private fun requested(path:String){compose.waitUntilEvidence(15000){backend.paths.contains(path)};compose.waitForIdle()}
    private fun captures(name:String){for(theme in listOf("light","dark")){app.storage.updateSettings{it.copy(darkMode=theme)};compose.waitForIdle();android.os.SystemClock.sleep(300);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);assertTrue(device.takeScreenshot(File(dir,"third-$name-$theme.png")));device.dumpWindowHierarchy(File(dir,"third-$name-$theme.xml"))}}
    private fun todo(id:Int)=mapOf("id" to id,"title" to "会话恢复待办","content" to "切换会话仍可恢复","dateStr" to "2026-12-08","status" to 0,"type" to 1,"priority" to 1)
    private fun submitLogin(){
        compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture")
        compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("fixture-only")
        val attempts=backend.loginAttempts()
        compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.loginAttempts()>attempts}
    }
    @Test fun bannerCollectionCanBeCancelledFromCollectionsByRecordId(){
        compose.onAllNodesWithText("发现值得读的好内容",substring=true).onFirst().performClick()
        val favorite = hasContentDescription("收藏文章")
        compose.waitUntilEvidence(10000, "等待横幅文章可收藏") {
            compose.onAllNodes(favorite and isOff()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(favorite).assertIsDisplayed().performClick()
        compose.waitUntilEvidence(10000, "等待收藏记录和选中状态") {
            backend.collectionRows.size == 1 && compose.onAllNodes(favorite and isOn()).fetchSemanticsNodes().isNotEmpty()
        }
        val id = backend.collectionRows.single()["id"] as Int
        // 入队和同步完成都能撤销，先等最终提示，避免关闭后又被替换。
        compose.waitUntilEvidence(10000, "等待收藏完成后的撤销提示") {
            compose.onAllNodesWithText("已收藏").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()
        }
        // 关闭点击可能在提示入场时落空，残留的提示会挡住返回首页后的“我的”。
        compose.clickUntilEffect(snackbarCloseButton, timeoutMillis = 5000) {
            compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(snackbarCloseButton).fetchSemanticsNodes().isEmpty()
        }
        repeat(4){if(compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isNotEmpty()){compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()}}
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.READER).fetchSemanticsNodes().isEmpty()}
        menu(Feed.COLLECTIONS)
        compose.awaitTag(WanTestTags.DELETE + id, description = "等待收藏记录的删除按钮")
        compose.onNodeWithTag(WanTestTags.DELETE + id).assertIsDisplayed().performClick()
        compose.waitUntilEvidence(10000, "等待取消收藏请求") { backend.paths.any { it.startsWith("/lg/uncollect") } }
        assertTrue(backend.paths.contains("/lg/uncollect/$id/json"))
        compose.waitUntilEvidence(10000){backend.collectionRows.isEmpty() && compose.onAllNodesWithTag(WanTestTags.DELETE+id).fetchSemanticsNodes().isEmpty()}
        assertFalse(backend.paths.any{Regex("/lg/(un)?collect[^/]*/[0-9]+/json").matches(it) && !it.startsWith("/lg/uncollect/$id/")})
        assertTrue(backend.forms.any{it["originId"]=="-1"});captures("collection-cancel")
    }
    @Test fun collectionArticleKeepsOriginIdWhenCancelled(){
        backend.collectionRows+=mapOf("id" to 77,"originId" to 3956,"title" to "站内收藏文章","link" to "https://juejin.cn/post/a")
        menu(Feed.COLLECTIONS);compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+77).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+77).performClick();requested("/lg/uncollect/77/json")
        assertTrue(backend.forms.any{it["originId"]=="3956"})
    }
    @Test fun todoPageReloadsAfterExpiredSessionLogin(){
        backend.todoRows+=todo(720);menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+720).fetchSemanticsNodes().isNotEmpty()}
        backend.failures["/lg/todo/done/720/json"]=-1001 to "登录已失效"
        compose.onNodeWithTag(WanTestTags.DONE+720).performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isNotEmpty()}
        backend.failures.clear();submitLogin()
        compose.waitUntilEvidence(15000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isEmpty() && compose.onAllNodesWithTag(WanTestTags.DELETE+720).fetchSemanticsNodes().isNotEmpty()}
        captures("todo-reloaded")
    }
    @Test fun logoutOnTodoPageShowsLoginEntryWithoutAutomaticLoginOrRequests(){
        backend.todoRows+=todo(721);menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+721).fetchSemanticsNodes().isNotEmpty()}
        scenario.withActivity{it.model.logout()};compose.waitUntilEvidence(10000){app.storage.user.value.id==0};compose.waitForIdle()
        compose.onNodeWithText("登录后可用").assertIsDisplayed()
        compose.onNodeWithTag(WanTestTags.USERNAME).assertDoesNotExist()
        compose.onNodeWithTag(WanTestTags.CANCEL).assertDoesNotExist()
        compose.onNodeWithTag("todo-fab").assertDoesNotExist()
        compose.onNodeWithTag(WanTestTags.ADD).assertDoesNotExist()
        val requests=backend.paths.count{it.startsWith("/lg/todo/v2/list/")}
        compose.onNodeWithTag(WanTestTags.REFRESH).performClick();compose.waitForIdle()
        assertEquals(requests,backend.paths.count{it.startsWith("/lg/todo/v2/list/")});captures("todo-guest")
        compose.onNodeWithText("去登录").performClick();compose.onNodeWithTag(WanTestTags.USERNAME).assertIsDisplayed()
    }
    @Test fun ordinaryFailureInterruptsUndoAndUndoReturnsAfterDismissal(){
        backend.todoRows+=todo(722);menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+722).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+722).performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        scenario.withActivity{it.model.notice("正在提交");it.model.action{throw WanFailure.Business(-1,"提交失败，请检查内容")}}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("提交失败，请检查内容").fetchSemanticsNodes().isNotEmpty()}
        captures("failure-interrupts-undo");compose.onNode(snackbarCloseButton).performClick()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("撤销").performClick();compose.waitUntilEvidence(10000){backend.todoRows.size==1}
        assertEquals("会话恢复待办",backend.todoRows.single()["title"])
    }
    @Test fun failedLoginKeepsSheetShowsReasonAndEditingClearsIt(){
        app.storage.saveUser(User());compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick()
        backend.failures["/user/login"]=-1 to "口令不正确";submitLogin()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("form-error").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("form-error").assertTextEquals("口令不正确");compose.onNodeWithTag(WanTestTags.USERNAME).assertIsDisplayed()
        UiDevice.getInstance(instrumentation).pressBack();compose.waitForIdle()
        compose.onNodeWithTag("form-error").performScrollTo().assertIsDisplayed();captures("login-error")
        compose.onNodeWithTag(WanTestTags.PASSWORD).performTextReplacement("corrected")
        compose.onNodeWithTag("form-error").assertDoesNotExist()
        backend.failures.clear();val attempts=backend.loginAttempts();compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.loginAttempts()>attempts}
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isEmpty()}
        assertEquals(99,app.storage.user.value.id)
    }
    @Test fun failedTodoFormShowsReasonWhileUndoRemainsAvailable(){
        backend.todoRows+=todo(723);backend.todoRows+=todo(724)+("title" to "保留待办");menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+723).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+723).performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        compose.waitUntilEvidence(5000){var running=true;scenario.withActivity{running=it.model.state.value.actionRunning};!running && compose.onAllNodesWithTag(WanTestTags.EDIT+724).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.EDIT+724).performClick()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.TITLE).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("提交会失败的待办")
        backend.failures["/lg/todo/update/724/json"]=-1 to "待办提交失败"
        compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT),5000){backend.paths.contains("/lg/todo/update/724/json")}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag("form-error").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("form-error").assertTextEquals("待办提交失败")
        val device=UiDevice.getInstance(instrumentation);device.pressBack();compose.waitForIdle()
        if(compose.onAllNodesWithTag(WanTestTags.SUBMIT).fetchSemanticsNodes().isNotEmpty()){device.pressBack();compose.waitForIdle()}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.SUBMIT).fetchSemanticsNodes().isEmpty()}
        compose.onNode(snackbarCloseButton).performClick()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        backend.failures.clear();compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(10000){backend.todoRows.size==2}
        assertEquals(setOf("会话恢复待办","保留待办"),backend.todoRows.map{it["title"]}.toSet())
    }
    @Test fun failedRegistrationKeepsSheetAndReason(){
        app.storage.saveUser(User());compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick()
        compose.onNodeWithTag("login-mode").performClick()
        compose.onNodeWithTag(WanTestTags.REPEATED).performTextInput("fixture-only")
        backend.failures["/user/register"]=-1 to "用户名已存在";submitLogin()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("form-error").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("form-error").assertTextEquals("用户名已存在")
        compose.onNodeWithTag(WanTestTags.REPEATED).assertExists()
        compose.onNodeWithTag(WanTestTags.USERNAME).performTextReplacement("new-fixture")
        compose.onNodeWithTag("form-error").assertDoesNotExist()
    }
}
