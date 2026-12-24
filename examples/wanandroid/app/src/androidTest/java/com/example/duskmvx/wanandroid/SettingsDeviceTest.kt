package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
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
    private fun capture(name:String){val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};val device=UiDevice.getInstance(instrumentation);captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    @Test fun themeImagesTopAndDynamicPersist(){
        click("dark");assertEquals("dark",app.storage.settings.value.darkMode);capture("T8-settings-dark")
        click("coral")
        // 动态取色依赖 Android 12 的壁纸取色，低版本开关应为禁用态。
        val dynamicSupported=android.os.Build.VERSION.SDK_INT>=31
        if(dynamicSupported) click("dynamic")
        click("images");click("top")
        val expected=app.storage.settings.value
        assertEquals(dynamicSupported,expected.dynamic);assertTrue(expected.noImages);assertFalse(expected.showTop)
        // 先等待异步落盘完成，再从同一份 DataStore 重新水合；验证的是磁盘快照而不是内存单例。
        runBlocking { app.storage.flush() }
        scenario!!.recreate();compose.waitForIdle()
        // 同一个 DataStore 实例不允许并行打开，直接校验落盘原文再反序列化。
        val raw=runBlocking { DuskStorageRuntime.keyValueStore(app).read("settings") }
        assertEquals(expected,WanJson.decodeFromString(WanSettings.serializer(),requireNotNull(raw)))
        click("light");capture("T8-settings-light")
    }
    @Test fun autoTimesOpenExpressivePickerAndCacheDoesNotEraseAccount(){
        click("auto");compose.onNodeWithTag("night-start").performClick();compose.onNodeWithText("确定").performClick();assertEquals("auto",app.storage.settings.value.darkMode)
        val file=File(app.cacheDir,"settings-test-cache").apply{writeText("缓存验证")};assertTrue(file.exists());app.storage.rememberSearch("Compose");val searches=app.storage.searches()
        click("cache");compose.waitUntilEvidence(10000){!file.exists()};assertEquals(searches,app.storage.searches());capture("T8-cache-cleared")
    }
}
