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

/** 通过真实组合界面验证子页、过滤、章节和服务端搜索。 */
class DiscoveryDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){backend=MockWanServer();app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User());app.cookies.clear();app.storage.clearSearches();scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));requested("/article/list/0/json")}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    private fun requested(path:String){compose.waitUntilEvidence(15000){backend.paths.any{it.startsWith(path)}};compose.waitForIdle()}
    private fun tab(section:Int,index:Int){compose.onNodeWithTag(WanTestTags.TAB+section+"-"+index).performClick();compose.waitForIdle()}
    private fun nav(index:Int){compose.onNodeWithTag(WanTestTags.NAV+index).performClick();compose.waitForIdle()}
    private fun capture(name:String){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun homeHasFourFeedsAndBannerAndRefresh(){
        compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()};capture("T4-home-light")
        tab(0,1);requested("/wenda/list/1/json");capture("T4-qa")
        tab(0,2);requested("/user_article/list/0/json");capture("T4-square")
        tab(0,3);requested("/article/listproject/0/json");capture("T4-latest")
        tab(0,0);app.storage.updateSettings{it.copy(darkMode="dark")};compose.waitForIdle();capture("T4-home-dark")
    }
    @Test fun fullScreenSearchUsesPostAndPersistsHistory(){
        compose.onNodeWithTag(WanTestTags.SEARCH).performClick()
        compose.onNodeWithTag(WanTestTags.SEARCH_INPUT).performTextInput("Compose 中文 & Kotlin")
        compose.onNodeWithTag(WanTestTags.SEARCH_SUBMIT).performClick();requested("/article/query/0/json")
        assertEquals("Compose 中文 & Kotlin",backend.forms.single{it.containsKey("k")}["k"])
        compose.awaitTag(WanTestTags.ARTICLE+1);compose.onNodeWithTag(WanTestTags.ARTICLE+1).assertExists();assertEquals("Compose 中文 & Kotlin",app.storage.searches().first());capture("T4-search")
        compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.onNodeWithTag(WanTestTags.NAV+0).assertIsSelected()
    }
    @Test fun treeFilterChapterAndEveryKnowledgeTab(){
        nav(1);requested("/tree/json")
        compose.waitUntilEvidence(10000,"等待体系章节"){compose.onAllNodesWithText("Android").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("catalog-filter").assertDoesNotExist();compose.onNodeWithTag(WanTestTags.SEARCH).performClick()
        compose.onNodeWithTag("catalog-filter").performTextInput("不存在的章节");compose.onNodeWithText("Android").assertDoesNotExist()
        compose.onNodeWithTag("catalog-filter").performTextClearance();compose.onNodeWithText("Android").performClick();requested("/article/list/0/json?cid=60");capture("T5-chapter")
        compose.onNodeWithTag(WanTestTags.BACK).performClick()
        for((index,path) in listOf(1 to "/project/tree/json",2 to "/chapter/547/sublist/json",3 to "/harmony/index/json",4 to "/popular/column/json",5 to "/popular/route/json")){tab(1,index);requested(path);capture("T5-knowledge-$index")}
    }
    @Test fun officialAccountPagerAndScopedSearch(){
        nav(2);requested("/wxarticle/list/408/1/json");tab(2,1);requested("/wxarticle/list/409/1/json");capture("T5-wx")
        compose.onNodeWithTag(WanTestTags.SEARCH).performClick();compose.onNodeWithTag(WanTestTags.SEARCH_INPUT).performTextInput("Kotlin");compose.onNodeWithTag(WanTestTags.SEARCH_SUBMIT).performClick();requested("/wxarticle/list/409/1/json?k=Kotlin");capture("T5-wx-search")
    }
    @Test fun navigationToolsAndMavenHaveActualDestinations(){
        nav(3);requested("/navi/json");capture("T5-navigation")
        tab(3,1);requested("/friend/json");tab(3,2);requested("/tools/list/json")
        tab(3,3);requested("/maven_pom/package/json");compose.waitUntilEvidence(10000,"等待 Maven 包列表"){compose.onAllNodesWithText("androidx.compose").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("androidx.compose").performClick();requested("/maven_pom/search/json?k=androidx.compose")
        compose.waitUntilEvidence(10000,"等待 Maven 搜索结果"){compose.onAllNodesWithText("androidx.compose:runtime:1.13.0").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("androidx.compose:runtime:1.13.0").assertIsDisplayed().performClick();capture("T5-maven")
    }
}
