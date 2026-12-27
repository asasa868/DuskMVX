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
    private fun login(){compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick();compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture");compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("fixture-only");val attempts=backend.loginAttempts();compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT),15000){backend.loginAttempts()>attempts};requested("/user/login");compose.waitUntilEvidence(10000){app.storage.user.value.id==99};compose.waitForIdle()}
    private fun menu(feed:Feed){compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+feed.name));compose.onNodeWithTag(WanTestTags.MENU+feed.name).performClick();compose.waitForIdle()}

    /** 新增提交后先等弹层真正关闭，避免下一条用例在退场动画里点空。 */
    private fun add(title:String,link:String?=null,effect:()->Boolean){if(compose.onAllNodesWithTag("todo-fab").fetchSemanticsNodes().isNotEmpty())compose.onNodeWithTag("todo-fab").performClick();compose.onNodeWithTag(WanTestTags.ADD).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextInput(title);if(link!=null)compose.onNodeWithTag(WanTestTags.LINK).performTextInput(link);compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT),effect=effect);compose.awaitNoTag(WanTestTags.TITLE,description="等待新增弹层关闭");compose.waitForIdle()}

    /** 页面刷新与写操作都是应用自己的协程，Compose 的空闲判定不覆盖它们：点击下一步之前先等页面真正加载完。 */
    private fun awaitIdle(feed:Feed){compose.waitUntilEvidence(15000,"等待页面刷新结束"){var busy=true;scenario!!.withActivity{activity->val state=activity.model.state.value;busy=state.actionRunning||state.pages[PageKey(feed)]?.loading==true};!busy}}

    @Test fun officialArticleCollectAndUncollectUseResponseId(){
        backend.internalArticles.set(true);login();compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.onNodeWithContentDescription("更多").performClick();compose.onNodeWithTag(WanTestTags.REFRESH).performClick()
        compose.waitUntilEvidence(15000){var official=false;scenario!!.withActivity{official=(it.model.state.value.pages[PageKey(Feed.HOME)]?.items?.firstOrNull() as? Article)?.link?.startsWith("https://wanandroid.com/")==true};official}
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1))
        // 收藏按钮会切换状态，不能在等待请求时重复点击，否则响应后会再次取消收藏。
        compose.waitUntilEvidence(10000){compose.onAllNodes(hasTestTag(WanTestTags.FAVORITE+1) and isOff()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.FAVORITE+1).performClick()
        compose.waitUntilEvidence(10000){backend.paths.any{it.startsWith("/lg/collect/1/json")}}
        compose.waitUntilEvidence(10000){backend.collectionRows.any{it["originId"]==1}}
        compose.waitUntilEvidence(10000){compose.onAllNodes(hasTestTag(WanTestTags.FAVORITE+1) and isOn()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag(WanTestTags.FAVORITE+1).performClick()
        compose.waitUntilEvidence(10000){backend.paths.any{it.startsWith("/lg/uncollect_originId/1/json")}}
        compose.waitUntilEvidence(10000){backend.collectionRows.isEmpty()}
        assertTrue(backend.collectionRows.isEmpty());assertFalse(backend.paths.contains("/lg/collect/add/json"))
    }
    @Test fun emptyLoginAndRegisterMismatchNeverReachServer(){
        compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).performClick();compose.onNodeWithTag(WanTestTags.SUBMIT).performClick();compose.onNodeWithTag("form-error").assertIsDisplayed();assertFalse(backend.paths.contains("/user/login"))
        compose.onNodeWithTag("login-mode").performClick();compose.onNodeWithTag(WanTestTags.USERNAME).performTextInput("fixture");compose.onNodeWithTag(WanTestTags.PASSWORD).performTextInput("first");compose.onNodeWithTag(WanTestTags.REPEATED).performTextInput("second");compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){compose.onAllNodesWithTag("form-error").fetchSemanticsNodes().isNotEmpty()};compose.waitForIdle();compose.onNodeWithTag("form-error").assertTextEquals("两次密码不一致");assertFalse(backend.paths.contains("/user/register"));capture("T6-register-validation")
    }
    @Test fun loginAndAccountReadDestinationsUseAuthenticatedService(){
        login();requested("/user/lg/userinfo/json");requested("/lg/coin/userinfo/json");capture("T6-profile-light")
        for((feed,path) in listOf(Feed.COINS to "/lg/coin/list/1/json",Feed.RANKING to "/coin/rank/1/json",Feed.UNREAD to "/message/lg/unread_list/1/json",Feed.PRIVATE to "/user/lg/private_articles/1/json")){menu(feed);requested(path);capture("T6-"+feed.name);compose.onNodeWithTag(WanTestTags.BACK).performClick()}
    }
    @Test fun todoCreateEditCompleteDeleteAndUndo(){
        login();menu(Feed.TODOS);add("待办初稿"){backend.todoRows.size==1};val id=backend.todoRows.first()["id"] as Int
        compose.awaitTag(WanTestTags.EDIT+id,description="新增待办行进入语义树");awaitIdle(Feed.TODOS)
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("待办已修改");compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.todoRows.first()["title"]=="待办已修改"}
        compose.awaitNoTag(WanTestTags.TITLE,description="等待编辑弹层关闭");awaitIdle(Feed.TODOS)
        compose.onNodeWithTag(WanTestTags.DONE+id).performClick();compose.waitUntilEvidence(10000){backend.todoRows.first()["status"]==1};awaitIdle(Feed.TODOS);capture("T6-todo-completed")
        compose.waitUntilEvidence(10000, "等待完成状态刷新到待办行") {
            compose.onAllNodes(hasTestTag(WanTestTags.DONE + id) and hasText("恢复")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.clickUntilEffect(hasTestTag(WanTestTags.DELETE + id)) { backend.todoRows.isEmpty() }
        compose.awaitNoTag(WanTestTags.DELETE + id, description = "删除后待办行离开语义树")
        compose.waitUntilEvidence(10000, "等待删除提示与撤销入口") {
            compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("已删除").assertIsDisplayed()
        compose.onNodeWithText("已保存").assertDoesNotExist()
        compose.onNodeWithText("撤销").assertIsDisplayed().performClick()
        compose.waitUntilEvidence(10000, "等待撤销恢复已完成的待办") {
            backend.todoRows.singleOrNull()?.get("status") == 1
        }
        assertEquals("待办已修改", backend.todoRows.single()["title"])
        capture("T6-todo-undo")
    }
    @Test fun websitesCanCreateEditAndDelete(){
        login();menu(Feed.USER_TOOLS);add("测试网站","https://example.com"){backend.toolRows.size==1};val id=backend.toolRows.first()["id"] as Int
        compose.awaitTag(WanTestTags.EDIT+id,description="新增网站行进入语义树");awaitIdle(Feed.USER_TOOLS)
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("修改网站");compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.toolRows.first()["name"]=="修改网站"}
        compose.awaitNoTag(WanTestTags.TITLE,description="等待编辑弹层关闭");awaitIdle(Feed.USER_TOOLS)
        compose.clickUntilEffect(hasTestTag(WanTestTags.DELETE+id)){backend.toolRows.isEmpty()};compose.awaitNoTag(WanTestTags.DELETE+id,description="删除后网站行离开语义树");capture("T6-websites")
    }
    @Test fun externalFavoriteUsesReturnedCollectionIdAndUndo(){
        login();compose.onNodeWithTag(WanTestTags.NAV+0).performClick()
        compose.waitUntilEvidence(30000){compose.onAllNodesWithText("发现值得读的好内容",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onAllNodesWithText("发现值得读的好内容",substring=true).onFirst().performClick()
        // 收藏图标的内容描述不随选中状态变化，用内容描述做点击循环会在服务端响应慢于节流时重复点击、把切换态翻回去：
        // 先确认按钮就绪，只点一次，再用切换态证明这次点击确实生效。
        fun awaitFavoriteToggle(state:SemanticsMatcher){compose.waitUntilEvidence(30000,"等待收藏切换态"){compose.onAllNodes(hasContentDescription("收藏文章") and state).fetchSemanticsNodes().isNotEmpty()}}
        awaitFavoriteToggle(isOff())
        compose.onNodeWithContentDescription("收藏文章").performClick()
        awaitFavoriteToggle(isOn())
        compose.waitUntilEvidence(30000){backend.collectionRows.isNotEmpty()};val id=backend.collectionRows.first()["id"] as Int
        // 先收起第一次收藏的撤销提示：关闭按钮的点击可能被动画吞掉，提示到时会自动消失，等它离开语义树即可。
        compose.waitUntilEvidence(30000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        try {
            compose.clickUntilEffect(snackbarCloseButton,30000){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isEmpty()}
        } catch (error: Throwable) {
            capture("T6-favorite-dismiss-failed")
            File(app.getExternalFilesDir(null),"v2-evidence/T6-favorite-dismiss-semantics.txt").writeText(compose.onRoot(useUnmergedTree=true).printToString())
            throw error
        }
        // 切换态仍为已收藏，此时再点一次就是取消收藏，同样等切换态确认点击生效，再核对请求与撤销结果。
        awaitFavoriteToggle(isOn())
        compose.onNodeWithContentDescription("收藏文章").performClick()
        awaitFavoriteToggle(isOff())
        compose.waitUntilEvidence(30000){backend.paths.any{it.startsWith("/lg/uncollect/$id/json")}}
        compose.waitUntilEvidence(30000){backend.collectionRows.isEmpty()}
        compose.waitUntilEvidence(30000){compose.onAllNodesWithText("已取消收藏").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("撤销").performClick()
        compose.waitUntilEvidence(30000){backend.collectionRows.size==1}
        capture("T6-favorite-undo")
    }
    @Test fun manualCollectionCanBeAddedEditedAndRemoved(){
        login();menu(Feed.COLLECTIONS);add("自添收藏","https://example.com/collection"){backend.collectionRows.size==1};val id=backend.collectionRows.first()["id"] as Int
        // 后端有行不等于界面有行：先等这一行进入语义树，再点它的编辑与删除。
        compose.awaitTag(WanTestTags.EDIT+id,description="新增收藏行进入语义树");awaitIdle(Feed.COLLECTIONS)
        compose.onNodeWithTag(WanTestTags.EDIT+id).performClick();compose.onNodeWithTag(WanTestTags.TITLE).performTextReplacement("收藏已修改");compose.clickUntilEffect(hasTestTag(WanTestTags.SUBMIT)){backend.collectionRows.first()["title"]=="收藏已修改"}
        compose.awaitNoTag(WanTestTags.TITLE,description="等待编辑弹层关闭");awaitIdle(Feed.COLLECTIONS)
        // 收藏行的删除同样经过收藏切换；刷新移除旧行前重复点击会把它重新收藏。
        compose.onNodeWithTag(WanTestTags.DELETE+id).performClick();compose.waitUntilEvidence(10000){backend.collectionRows.isEmpty()};compose.awaitNoTag(WanTestTags.DELETE+id,description="删除后收藏行离开语义树");capture("T6-manual-collection")
    }
    @Test fun shareCanBePublishedAndDeletedFromOwnPage(){
        login();menu(Feed.SHARES);add("公开分享","https://example.com/share"){backend.shareRows.size==1};val id=backend.shareRows.first()["id"] as Int
        compose.awaitTag(WanTestTags.DELETE+id,description="新增分享行进入语义树");awaitIdle(Feed.SHARES)
        compose.clickUntilEffect(hasTestTag(WanTestTags.DELETE+id)){backend.shareRows.isEmpty()};compose.awaitNoTag(WanTestTags.DELETE+id,description="删除后分享行离开语义树");capture("T6-share-deleted")
    }
    @Test fun unreadAndReadTabsBothHaveRoutes(){
        login();menu(Feed.UNREAD);requested("/message/lg/unread_list/1/json");compose.onNodeWithText("已读消息").performClick();requested("/message/lg/readed_list/1/json");capture("T6-read-messages")
    }
}
