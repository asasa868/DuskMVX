package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 第四轮端到端验证撤销并行、首载恢复、表单清理及前台计时。 */
class FourthReviewDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    @get:Rule(order = 2) val testName=org.junit.rules.TestName()
    private lateinit var backend:MockWanServer
    private lateinit var scenario:ActivityScenario<MainActivity>
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){
        backend=MockWanServer()
        app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User(id=99));app.cookies.clear()
        scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        compose.waitUntilEvidence(15000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()}
    }
    @After fun cleanup(){
        val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()}
        File(dir,"fourth-requests-"+testName.methodName+".json").writeText(evidenceJson(backend.paths))
        closeScenario(compose,scenario);backend.close()
    }
    private fun menu(feed:Feed){
        compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()
        compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("profile-list").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick()
    }
    private fun todo(id:Int,title:String)=mapOf("id" to id,"title" to title,"content" to "收口回归内容","dateStr" to "2026-12-08","status" to 0,"type" to 1,"priority" to 1)
    private fun waitUndo(){compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}}
    private fun deleteTodo(){
        backend.todoRows+=todo(801,"可恢复待办");menu(Feed.TODOS)
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.DELETE+801).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.DELETE+801).performClick();waitUndo()
    }
    private fun submitLogin(){
        compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture")
        compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("fixture-only")
        val attempts=backend.loginAttempts()
        compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.loginAttempts()>attempts}
    }
    private fun captures(name:String){
        for(theme in listOf("light","dark")){
            app.storage.updateSettings{it.copy(darkMode=theme)};compose.waitForIdle();android.os.SystemClock.sleep(200)
            val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation)
            assertTrue(device.takeScreenshot(File(dir,"fourth-$name-$theme.png")));device.dumpWindowHierarchy(File(dir,"fourth-$name-$theme.xml"))
        }
    }
    @Test fun deletingThenCompletingAnotherTodoDoesNotLoseUndo(){
        backend.todoRows+=todo(802,"另一条待办");deleteTodo()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.DONE+802).fetchSemanticsNodes().isNotEmpty()}
        backend.responseDelays["/lg/todo/done/802/json"]=5000
        compose.onNodeWithTag(WanTestTags.DONE+802).performClick()
        compose.waitUntilEvidence(5000){backend.paths.contains("/lg/todo/done/802/json")}
        compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(3500){backend.todoRows.any{it["title"]=="可恢复待办"}}
        assertEquals(1,backend.todoRows.count{it["title"]=="可恢复待办"})
        compose.waitUntilEvidence(12000){var running=true;scenario.withActivity{running=it.model.state.value.actionRunning};!running}
        captures("busy-undo-restored")
    }
    @Test fun failedUndoShowsFailureNotice(){
        deleteTodo();backend.failures["/lg/todo/add/json"]=-1 to "撤销恢复失败"
        compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("撤销恢复失败").fetchSemanticsNodes().isNotEmpty()}
        assertTrue(backend.todoRows.isEmpty())
    }
    @Test fun squareFirstLoadInterruptedByLoginReloadsAutomatically(){
        scenario.withActivity{it.model.logout()};compose.waitUntilEvidence(10000){app.storage.user.value.id==0}
        backend.responseDelays["/user_article/list/0/json"]=15000
        compose.onNodeWithTag(WanTestTags.NAV+0).performClick();compose.onNodeWithText("广场").performClick()
        compose.waitUntilEvidence(5000){backend.paths.contains("/user_article/list/0/json")}
        compose.onNodeWithTag("square-fab").performClick();compose.onNodeWithText("分享文章").performClick()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isNotEmpty()}
        backend.responseDelays["/user_article/list/0/json"]=0;submitLogin()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.TITLE).fetchSemanticsNodes().isNotEmpty()}
        UiDevice.getInstance(instrumentation).pressBack();compose.waitForIdle()
        if(compose.onAllNodesWithTag(WanTestTags.TITLE).fetchSemanticsNodes().isNotEmpty())UiDevice.getInstance(instrumentation).pressBack()
        compose.waitUntilEvidence(10000){backend.paths.count{it=="/user_article/list/0/json"}==2 && compose.onAllNodesWithTag(WanTestTags.ARTICLE+1).fetchSemanticsNodes().isNotEmpty()}
        captures("square-reloaded")
    }
    @Test fun expiredSessionClosesNewTodoFormAndLoginDoesNotReopenIt(){
        backend.todoRows+=todo(803,"表单会话待办");menu(Feed.TODOS)
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag("todo-fab").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("todo-fab").performClick();compose.onNodeWithTag(WanTestTags.ADD).performClick()
        compose.onNodeWithTag(WanTestTags.TITLE).performTextInput("旧会话草稿");captures("form-before-expiry")
        scenario.withActivity{it.model.action{throw WanFailure.LoginRequired}}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isNotEmpty()}
        submitLogin();compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isEmpty()}
        compose.waitForIdle();compose.onNodeWithTag(WanTestTags.TITLE).assertDoesNotExist();captures("form-cleared")
        compose.onNodeWithTag("todo-fab").performClick();compose.onNodeWithTag(WanTestTags.ADD).performClick()
        compose.onNodeWithTag(WanTestTags.TITLE).assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText,androidx.compose.ui.text.AnnotatedString("")));captures("form-reopened")
        assertFalse(backend.paths.contains("/lg/todo/add/json"))
    }
    @Test fun undoRemainsAvailableAfterMoreThanTenSecondsInBackground(){
        deleteTodo();val device=UiDevice.getInstance(instrumentation);device.pressHome()
        compose.waitUntilEvidence(5000){var resumed=true;scenario.withActivity{resumed=it.lifecycle.currentState==Lifecycle.State.RESUMED};!resumed}
        android.os.SystemClock.sleep(11000)
        compose.mainClock.advanceTimeBy(12000);compose.waitForIdle()
        app.startActivity(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        waitUndo();compose.onNodeWithText("撤销").assertIsDisplayed();captures("undo-after-background")
        var undoId=0L;scenario.withActivity{undoId=it.model.pendingEffects.value.first{(it.effect as? WanEffect.Notice)?.undo!=null}.id}
        compose.onNodeWithText("撤销").performClick();compose.waitUntilEvidence(10000){backend.todoRows.size==1}
        compose.onNodeWithText("撤销").assertDoesNotExist()
        scenario.withActivity{assertFalse(it.model.pendingEffects.value.any{effect->effect.id==undoId})}
        assertEquals("可恢复待办",backend.todoRows.single()["title"])
    }
    @Test fun undoStillTimesOutWhileForeground(){
        deleteTodo();compose.mainClock.advanceTimeBy(12000);compose.waitForIdle()
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isEmpty()}
        var pending=true;scenario.withActivity{pending=it.model.pendingEffects.value.any{(it.effect as? WanEffect.Notice)?.undo!=null}}
        assertFalse(pending);assertTrue(backend.todoRows.isEmpty())
    }
}
