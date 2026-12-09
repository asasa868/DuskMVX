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

/** 设置通过点击生效，并在活动和存储重建后保留相同快照。 */
class SettingsDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    @Before fun setup(){backend=MockWanServer();app.storage.saveUser(User());app.storage.updateSettings{WanSettings(darkMode="light")};scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));compose.waitUntilEvidence(15000){backend.paths.any{it.startsWith("/article/list/")}};compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+"settings"));compose.onNodeWithTag(WanTestTags.MENU+"settings").performClick()}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    private fun click(tag:String){compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(WanTestTags.SETTINGS+tag));compose.onNodeWithTag(WanTestTags.SETTINGS+tag).performClick();compose.waitForIdle()}
    private fun capture(name:String){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);assertTrue(device.takeScreenshot(File(dir,"$name.png")));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun themeImagesTopAndDynamicPersist(){
        click("dark");assertEquals("dark",app.storage.settings.value.darkMode);capture("T8-settings-dark")
        click("coral");click("dynamic");click("images");click("top")
        val expected=app.storage.settings.value;assertTrue(expected.dynamic);assertTrue(expected.noImages);assertFalse(expected.showTop)
        scenario!!.recreate();compose.waitForIdle();assertEquals(expected,WanStorage(app.getSharedPreferences("reader-settings",0)).settings.value)
        click("light");capture("T8-settings-light")
    }
    @Test fun autoTimesOpenExpressivePickerAndCacheDoesNotEraseAccount(){
        click("auto");compose.onNodeWithTag("night-start").performClick();compose.onNodeWithText("确定").performClick();assertEquals("auto",app.storage.settings.value.darkMode)
        val file=File(app.cacheDir,"settings-test-cache").apply{writeText("缓存验证")};assertTrue(file.exists());app.storage.rememberSearch("Compose");val searches=app.storage.searches()
        click("cache");compose.waitUntilEvidence(10000){!file.exists()};assertEquals(searches,app.storage.searches());capture("T8-cache-cleared")
    }
}
