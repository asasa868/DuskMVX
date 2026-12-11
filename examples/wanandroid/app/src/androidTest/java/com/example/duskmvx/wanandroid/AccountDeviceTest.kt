package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** 账号写操作使用有状态受控服务，从界面提交并核对远端状态。 */
class AccountDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){backend=MockWanServer();app.storage.saveUser(User());app.storage.updateSettings{WanSettings(darkMode="light")};app.cookies.clear();scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));compose.waitUntilEvidence(15000){backend.paths.any{it.startsWith("/article/list/")}}}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    private fun requested(path:String){compose.waitUntilEvidence(15000){backend.paths.any{it.startsWith(path)}};compose.waitForIdle()}
    private fun capture(name:String){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    private fun login(){compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick();compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture");compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("fixture-only");compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();requested("/user/login");compose.waitUntilEvidence(10000){app.storage.user.value.id==99};compose.waitForIdle()}
    private fun menu(feed:Feed){compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick();compose.waitForIdle()}
    private fun add(title:String,link:String?=null){if(compose.onAllNodesWithTag("todo-fab").fetchSemanticsNodes().isNotEmpty())compose.onNodeWithTag("todo-fab").performClick();compose.onNodeWithTag(WanTestTags.ADD).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextInput(title);if(link!=null)compose.onNodeWithTag(WanTestTags.LINK).performTextInput(link);compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitForIdle()}
    @Test fun officialArticleCollectAndUncollectUseResponseId(){
        backend.internalArticles.set(true);login();compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.onNodeWithContentDescription("更多").performClick();compose.onNodeWithTag(WanTestTags.REFRESH).performClick()
        compose.waitUntilEvidence(15000){var official=false;scenario!!.withActivity{official=it.model.state.value.pages[PageKey(Feed.HOME)]?.items?.firstOrNull()?.text("link")?.startsWith("https://wanandroid.com/")==true};official}
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1))
        compose.onNodeWithTag(WanTestTags.FAVORITE+1).performClick();requested("/lg/collect/1/json")
        compose.waitUntilEvidence(10000){backend.collectionRows.any{it["originId"]==1}}
        compose.onNodeWithTag(WanTestTags.FAVORITE+1).performClick();requested("/lg/uncollect_originId/1/json")
        assertTrue(backend.collectionRows.isEmpty());assertFalse(backend.paths.contains("/lg/collect/add/json"))
    }
    @Test fun emptyLoginAndRegisterMismatchNeverReachServer(){
        compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick();compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.onNodeWithTag("form-error").assertIsDisplayed();assertFalse(backend.paths.contains("/user/login"))
        compose.onNodeWithTag("login-mode").performClick();compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture");compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("first");compose.onNodeWithTag(WanTestTags.REPEATED).performTextInput("second");compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitForIdle();compose.onNodeWithTag("form-error").assertTextEquals("两次密码不一致");assertFalse(backend.paths.contains("/user/register"));capture("T6-register-validation")
    }
    @Test fun loginAndAccountReadDestinationsUseAuthenticatedService(){
        login();requested("/user/lg/userinfo/json");requested("/lg/coin/userinfo/json");capture("T6-profile-light")
        for((feed,path) in listOf(Feed.COINS to "/lg/coin/list/1/json",Feed.RANKING to "/coin/rank/1/json",Feed.UNREAD to "/message/lg/unread_list/1/json",Feed.PRIVATE to "/user/lg/private_articles/1/json")){menu(feed);requested(path);capture("T6-"+feed.name);compose.onNodeWithTag(WanTestTags.BACK).performClick()}
    }
    @Test fun todoCreateEditCompleteDeleteAndUndo(){
        login();menu(Feed.TODOS);add("待办初稿");compose.waitUntilEvidence(10000){backend.todoRows.size==1};val id=backend.todoRows.first()["id"] as Int
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("待办已修改");compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitUntilEvidence(10000){backend.todoRows.first()["title"]=="待办已修改"}
        compose.onNodeWithTag(WanTestTags.DONE+id).performClick();compose.waitUntilEvidence(10000){backend.todoRows.first()["status"]==1};capture("T6-todo-completed")
        compose.onNodeWithTag(WanTestTags.DELETE+id).performClick();compose.waitUntilEvidence(10000){backend.todoRows.isEmpty()};compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("撤销").performClick();compose.waitUntilEvidence(10000){backend.todoRows.size==1};capture("T6-todo-undo")
    }
    @Test fun websitesCanCreateEditAndDelete(){
        login();menu(Feed.USER_TOOLS);add("测试网站","https://example.com");compose.waitUntilEvidence(10000){backend.toolRows.size==1};val id=backend.toolRows.first()["id"] as Int
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("修改网站");compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitUntilEvidence(10000){backend.toolRows.first()["name"]=="修改网站"}
        compose.onNodeWithTag(WanTestTags.DELETE+id).performClick();compose.waitUntilEvidence(10000){backend.toolRows.isEmpty()};capture("T6-websites")
    }
    @Test fun externalFavoriteUsesReturnedCollectionIdAndUndo(){
        login();compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("发现值得读的好内容",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onAllNodesWithText("发现值得读的好内容",substring=true).onFirst().performClick()
        compose.waitUntilEvidence(10000){compose.onAllNodesWithContentDescription("收藏文章").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("收藏文章").performClick();compose.waitUntilEvidence(10000){backend.collectionRows.size==1};val id=backend.collectionRows.first()["id"] as Int
        // 先处理第一次收藏的撤销提示，再单独验证取消收藏的撤销。
        compose.waitUntilEvidence(10000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithContentDescription("Dismiss").performClick()
        // 后端行已删除不等于取消收藏的可撤销提示已出现；等该提示独有的文案进入语义树再点撤销，避免响应尚未处理完时取到还没有撤销入口的树。
        compose.onNodeWithContentDescription("收藏文章").performClick();requested("/lg/uncollect/$id/json");compose.waitUntilEvidence(10000){backend.collectionRows.isEmpty()};compose.waitUntilEvidence(10000){compose.onAllNodesWithText("已取消收藏").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("撤销").performClick();compose.waitUntilEvidence(10000){backend.collectionRows.size==1};capture("T6-favorite-undo")
    }
    @Test fun manualCollectionCanBeAddedEditedAndRemoved(){
        login();menu(Feed.COLLECTIONS);add("自添收藏","https://example.com/collection");compose.waitUntilEvidence(10000){backend.collectionRows.size==1};val id=backend.collectionRows.first()["id"] as Int
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("收藏已修改");compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.waitUntilEvidence(10000){backend.collectionRows.first()["title"]=="收藏已修改"}
        compose.onNodeWithTag(WanTestTags.DELETE+id).performClick();compose.waitUntilEvidence(10000){backend.collectionRows.isEmpty()};capture("T6-manual-collection")
    }
    @Test fun shareCanBePublishedAndDeletedFromOwnPage(){
        login();menu(Feed.SHARES);add("公开分享","https://example.com/share");compose.waitUntilEvidence(10000){backend.shareRows.size==1};val id=backend.shareRows.first()["id"] as Int
        compose.onNodeWithTag(WanTestTags.DELETE+id).performClick();compose.waitUntilEvidence(10000){backend.shareRows.isEmpty()};capture("T6-share-deleted")
    }
    @Test fun unreadAndReadTabsBothHaveRoutes(){
        login();menu(Feed.UNREAD);requested("/message/lg/unread_list/1/json");compose.onNodeWithText("已读消息").performClick();requested("/message/lg/readed_list/1/json");capture("T6-read-messages")
    }
}
