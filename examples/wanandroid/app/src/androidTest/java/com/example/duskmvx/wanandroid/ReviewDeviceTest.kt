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

/** 每个修正都从真实界面取证，覆盖初始、重建和空内容边界。 */
class ReviewDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    private val device=UiDevice.getInstance(instrumentation)
    private fun capture(name:String){compose.waitForIdle();android.os.SystemClock.sleep(500);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};assertTrue(device.takeScreenshot(File(dir,"$name.png")));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun bannerFailureCanRetryAndNoImageModeStopsRequests(){
        MockWanServer().use{backend->
            backend.imageFail.set(true);app.storage.saveUser(User());app.cookies.clear();app.storage.updateSettings{WanSettings(darkMode="light")}
            ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).useScenario(compose){
                compose.waitUntilEvidence(15000){compose.onAllNodesWithText("图片未加载，点此重试").fetchSemanticsNodes().isNotEmpty()}
                capture("review-banner-error-light");app.storage.updateSettings{it.copy(darkMode="dark")};capture("review-banner-error-dark")
                backend.imageFail.set(false);compose.onNodeWithText("图片未加载，点此重试").performClick()
                compose.waitUntilEvidence(10000){(1..3).any{id->compose.onAllNodesWithTag("banner-image-loaded-"+id,useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty()}}
                capture("review-banner-recovered")
                app.storage.updateSettings{it.copy(noImages=true)};compose.waitForIdle();val before=backend.paths.count{it.startsWith("/image/")}
                compose.mainClock.advanceTimeBy(5000);compose.waitForIdle();assertEquals(before,backend.paths.count{it.startsWith("/image/")});capture("review-banner-no-images")
            }
        }
    }
    @Test fun reviewedScreensHaveBothThemesAndStableInitialStates(){
        MockWanServer().use{backend->
            app.storage.saveUser(User());app.cookies.clear();app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.clearSearches();app.storage.rememberSearch("Kotlin")
            ActivityScenario.launch<MainActivity>(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).useScenario(compose){scenario->
                compose.waitUntilEvidence(15000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()}
                for(mode in listOf("light","dark")){
                    app.storage.updateSettings{it.copy(darkMode=mode)}
                    compose.onNodeWithTag(WanTestTags.NAV+0).performClick();capture("review-home-$mode")
                    compose.onNodeWithTag(WanTestTags.SEARCH).performClick();compose.onNodeWithText("热门搜索").assertIsDisplayed();assertTrue(compose.onAllNodesWithText("Kotlin").fetchSemanticsNodes().isNotEmpty());capture("review-search-initial-$mode");compose.onNodeWithTag(WanTestTags.BACK).performClick()
                    compose.onNodeWithTag(WanTestTags.NAV+1).performClick();capture("review-tree-collapsed-$mode")
                    compose.onNodeWithTag(WanTestTags.NAV+3).performClick();compose.onNodeWithText("开发工具").assertIsDisplayed();capture("review-navigation-$mode")
                    compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag(WanTestTags.LOGIN).assertIsDisplayed();capture("review-profile-guest-$mode")
                    compose.onNodeWithTag(WanTestTags.LOGIN).performClick();compose.onNodeWithTag("login-mode").performClick();capture("review-register-$mode");device.pressBack();compose.waitForIdle();compose.onNodeWithTag(WanTestTags.LOGIN).assertIsDisplayed()
                }
                scenario.recreate();compose.onNodeWithTag(WanTestTags.LOGIN).assertIsDisplayed()
                app.storage.saveUser(User(id=99,nickname="暮光读者"))
                for(mode in listOf("light","dark")){
                    app.storage.updateSettings{it.copy(darkMode=mode)};compose.onNodeWithTag(WanTestTags.NAV+4).performClick()
                    compose.waitUntilEvidence(15000){var ready=false;scenario.withActivity{ready=it.model.state.value.coin.level==2};ready}
                    capture("review-profile-member-$mode")
                    compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+Feed.COLLECTIONS.name));compose.onNodeWithTag(WanTestTags.MENU+Feed.COLLECTIONS.name).performClick();compose.waitUntilEvidence(10000){compose.onAllNodesWithText("还没有收藏").fetchSemanticsNodes().isNotEmpty()};capture("review-empty-collections-$mode");compose.onNodeWithTag(WanTestTags.BACK).performClick()
                }
            }
        }
    }
}
