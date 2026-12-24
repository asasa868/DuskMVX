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

/** 第五轮验证公开入口补载与账号表单草稿的会话隔离。 */
class FifthReviewDeviceTest {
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
        File(dir,"fifth-requests-"+testName.methodName+".json").writeText(evidenceJson(backend.paths))
        closeScenario(compose,scenario);backend.close()
    }
    private fun count(path:String)=backend.paths.count{it.substringBefore('?')==path}
    private fun settle(){compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()}
    private fun nav(index:Int){compose.onNodeWithTag(WanTestTags.NAV+index).performClick();settle()}
    private fun project(){nav(1);compose.onNodeWithTag(WanTestTags.TAB+"1-1").performClick();settle()}
    private fun logout(){scenario.withActivity{it.model.logout()};compose.waitUntilEvidence(10000){app.storage.user.value.id==0};settle()}
    private fun assertGuest(){compose.onNodeWithTag(WanTestTags.USERNAME).assertDoesNotExist()}
    private fun captures(name:String){
        for(theme in listOf("light","dark")){
            app.storage.updateSettings{it.copy(darkMode=theme)};settle();android.os.SystemClock.sleep(200)
            val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation)
            assertTrue(device.takeScreenshot(File(dir,"fifth-$name-$theme.png")));device.dumpWindowHierarchy(File(dir,"fifth-$name-$theme.xml"))
        }
    }
    private fun expire(){
        scenario.withActivity{it.model.action{throw WanFailure.LoginRequired}}
        compose.waitUntilEvidence(5000){app.storage.user.value.id==0 && compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isNotEmpty()}
        settle()
    }
    private fun login(){
        compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture")
        compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("fixture-only")
        val attempts=backend.loginAttempts()
        compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.loginAttempts()>attempts}
        compose.waitUntilEvidence(10000){app.storage.user.value.id>0 && compose.onAllNodesWithTag(WanTestTags.USERNAME).fetchSemanticsNodes().isEmpty()};settle()
    }
    private fun share(){
        nav(0);compose.onNodeWithTag(WanTestTags.TAB+"0-2").performClick();settle()
        compose.onNodeWithTag("square-fab").performClick();compose.onNodeWithText("分享文章").performClick();settle()
    }
    private fun collection(){
        nav(4);compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag("profile-add-collection"))
        compose.onNodeWithTag("profile-add-collection").performClick();settle()
    }
    private fun draft(){
        compose.onNodeWithTag(WanTestTags.TITLE).performTextInput("旧会话文章草稿")
        compose.onNodeWithTag(WanTestTags.LINK).performTextInput("https://example.com/draft")
    }
    private fun title(value:String){compose.onNodeWithTag(WanTestTags.TITLE).assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText,androidx.compose.ui.text.AnnotatedString(value)))}
    @Test fun wxFirstLoadInterruptedByLogoutReloadsAutomatically(){
        val path="/wxarticle/chapters/json";backend.responseDelays[path]=15000
        nav(2);compose.waitUntilEvidence(5000){count(path)==1};assertEquals(1,count(path))
        backend.responseDelays[path]=0;logout()
        compose.waitUntilEvidence(10000){count(path)==2 && compose.onAllNodesWithText("鸿洋").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("鸿洋").assertIsDisplayed();assertEquals(2,count(path));assertGuest();captures("wx-recovered")
    }
    @Test fun projectFirstLoadInterruptedByLogoutReloadsAutomatically(){
        val path="/project/tree/json";backend.responseDelays[path]=15000
        project();compose.waitUntilEvidence(5000){count(path)==1};assertEquals(1,count(path))
        backend.responseDelays[path]=0;logout()
        compose.waitUntilEvidence(10000){count(path)==2 && compose.onAllNodesWithText("移动开发").fetchSemanticsNodes().isNotEmpty()}
        compose.onNode(hasText("移动开发") and isSelected()).assertIsDisplayed();assertEquals(2,count(path));assertGuest();captures("project-recovered")
    }
    @Test fun completedWxKeepsTabsWithoutSessionRefetchAndOtherSectionsNeverLoadChapters(){
        val path="/wxarticle/chapters/json"
        nav(1);nav(3);nav(0);assertEquals(0,count(path))
        nav(2);compose.waitUntilEvidence(10000){compose.onAllNodesWithText("鸿洋").fetchSemanticsNodes().isNotEmpty()};assertEquals(1,count(path))
        logout();compose.onNodeWithText("鸿洋").assertIsDisplayed();assertEquals(1,count(path));assertGuest()
    }
    @Test fun completedProjectKeepsCategoriesUntilReentryThenReloads(){
        val path="/project/tree/json";project()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("移动开发").fetchSemanticsNodes().isNotEmpty()};assertEquals(1,count(path))
        logout();compose.onNode(hasText("移动开发") and isSelected()).assertIsDisplayed();assertEquals(1,count(path));assertGuest()
        nav(0);nav(1)
        compose.waitUntilEvidence(10000){count(path)==2};assertEquals(2,count(path));assertGuest()
    }
    @Test fun expiredSessionClosesShareDraftAndLoginDoesNotReopenIt(){
        share();draft();captures("share-draft");expire()
        compose.onNodeWithText("新增分享文章").assertDoesNotExist()
        login();compose.onNodeWithTag(WanTestTags.TITLE).assertDoesNotExist()
        share();title("");captures("share-empty");assertEquals(0,count("/lg/user_article/add/json"))
    }
    @Test fun expiredSessionClosesCollectionDraftAndLoginDoesNotReopenIt(){
        collection();draft();captures("collection-draft");expire()
        compose.onNodeWithText("新增收藏文章").assertDoesNotExist()
        login();compose.onNodeWithTag(WanTestTags.TITLE).assertDoesNotExist()
        collection();title("");captures("collection-empty");assertEquals(0,count("/lg/collect/add/json"))
    }
    @Test fun failedShareSubmissionKeepsDraftWithinSameSession(){
        backend.failures["/lg/user_article/add/json"]=-1 to "分享暂时失败"
        share();draft();compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT),5000){count("/lg/user_article/add/json")>0}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("分享暂时失败").fetchSemanticsNodes().isNotEmpty()}
        title("旧会话文章草稿");assertEquals(1,count("/lg/user_article/add/json"));assertEquals(99,app.storage.user.value.id)
    }
    @Test fun failedCollectionSubmissionKeepsDraftWithinSameSession(){
        backend.failures["/lg/collect/add/json"]=-1 to "收藏暂时失败"
        collection();draft();compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT),5000){count("/lg/collect/add/json")>0}
        compose.waitUntilEvidence(5000){compose.onAllNodesWithText("收藏暂时失败").fetchSemanticsNodes().isNotEmpty()}
        title("旧会话文章草稿");assertEquals(1,count("/lg/collect/add/json"));assertEquals(99,app.storage.user.value.id)
    }
}
