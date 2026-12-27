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

/** 动效对应真实状态变化：长按、评论弹层、横滑、待办滑删与教程切篇。 */
class InteractionDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private lateinit var backend:MockWanServer
    private var scenario:ActivityScenario<MainActivity>?=null
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val app get()=instrumentation.targetContext.applicationContext as WanApplication
    private val device=UiDevice.getInstance(instrumentation)
    @Before fun setup(){backend=MockWanServer();app.storage.updateSettings{WanSettings(darkMode="light")};app.storage.saveUser(User());app.cookies.clear();scenario=ActivityScenario.launch(Intent(app,MainActivity::class.java).putExtra("wan_base_url",backend.base).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));compose.waitUntilEvidence(15000){compose.onAllNodesWithTag("banner").fetchSemanticsNodes().isNotEmpty()}}
    @After fun cleanup(){closeScenario(compose,scenario);backend.close()}
    /** 射频命令返回不代表系统已完成默认网络切换，先确认真实状态再计界面响应时限。 */
    private fun awaitSystemConnectivity(connected:Boolean) {
        val manager=app.getSystemService(android.net.ConnectivityManager::class.java)
        val deadline=android.os.SystemClock.elapsedRealtime()+60000L
        while(android.os.SystemClock.elapsedRealtime()<deadline) {
            val capabilities=manager.getNetworkCapabilities(manager.activeNetwork)
            val usable=capabilities!=null && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if(usable==connected)return
            android.os.SystemClock.sleep(250)
        }
        throw AssertionError("系统网络未在六十秒内切换至 connected=$connected；${device.executeShellCommand("dumpsys connectivity")}")
    }
    /** 失败时同时记录系统与应用状态，避免把系统切换延迟误判为横幅没有响应。 */
    private fun awaitOfflineBanner(visible:Boolean) {
        try {
            compose.waitUntilEvidence(15000){compose.onAllNodesWithText("当前离线，浏览记录仍可查看").fetchSemanticsNodes().isNotEmpty()==visible}
        } catch(error:Throwable) {
            val manager=app.getSystemService(android.net.ConnectivityManager::class.java)
            val network=manager.activeNetwork
            error.addSuppressed(AssertionError("横幅现场：visible=$visible；connected=${com.lzq.dusk.Dusk.isConnected.value}；active=$network；capabilities=${manager.getNetworkCapabilities(network)}；系统=${device.executeShellCommand("dumpsys connectivity")}"))
            throw error
        }
    }
    private fun capture(name:String){compose.waitForIdle();android.os.SystemClock.sleep(400);val dir=File(app.getExternalFilesDir(null),"v2-evidence").apply{mkdirs()};captureScreenshot(device,File(dir,"$name.png"));device.dumpWindowHierarchy(File(dir,"$name.xml"))}
    private fun article(){
        compose.awaitHomeArticle(10000)
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE+1))
    }
    @Test fun unauthenticatedFavoriteOpensLoginAndLongPressOpensActions(){
        article();compose.onNodeWithTag(WanTestTags.FAVORITE+1).performClick();compose.onNodeWithTag(WanTestTags.USERNAME).assertIsDisplayed();device.pressBack();compose.waitForIdle()
        article();compose.onNodeWithTag(WanTestTags.ARTICLE+1).performTouchInput{longClick()};compose.onNodeWithText("复制链接").assertIsDisplayed();capture("T10-long-press-actions")
    }
    @Test fun questionCommentsAreBottomSheetAndSquareHasFabMenu(){
        compose.onNodeWithTag(WanTestTags.TAB+"0-1").performClick();compose.waitUntilEvidence(10000){compose.onAllNodesWithContentDescription("评论").fetchSemanticsNodes().isNotEmpty()};compose.onAllNodesWithContentDescription("评论").onFirst().performClick();compose.waitUntilEvidence(10000){backend.paths.any{it.startsWith("/wenda/comments/")}};compose.onNodeWithText("很有帮助的解答").assertIsDisplayed();capture("T10-comments-sheet");device.pressBack();compose.waitForIdle()
        compose.onNodeWithTag(WanTestTags.TAB+"0-2").performClick();compose.onNodeWithTag("square-fab").performClick();compose.onNodeWithText("分享文章").assertIsDisplayed();compose.onNodeWithText("我的分享").assertIsDisplayed();capture("T10-square-fab")
    }
    @Test fun tutorialReaderHasPreviousAndNext(){
        compose.onNodeWithTag(WanTestTags.NAV+1).performClick();compose.onNodeWithTag(WanTestTags.TAB+"1-2").performClick();compose.waitUntilEvidence(10000){compose.onAllNodesWithText("移动开发").fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithText("移动开发").performClick();compose.waitUntilEvidence(10000){compose.onAllNodesWithTag(WanTestTags.ARTICLE+1).fetchSemanticsNodes().isNotEmpty()};compose.onNodeWithTag(WanTestTags.ARTICLE+1).performClick();compose.onNodeWithTag("reader-previous").assertIsNotEnabled();compose.onNodeWithTag("reader-next").performClick();compose.onNodeWithText("阅读文章 2").assertExists();compose.onNodeWithTag("reader-previous").assertIsEnabled().performClick();compose.onNodeWithText("阅读文章 1").assertExists();capture("T10-tutorial-reader")
    }
    @Test fun routeCoverContinuesIntoArticleHeaderAndBack(){
        compose.onNodeWithTag(WanTestTags.NAV+1).performClick();compose.onNodeWithTag(WanTestTags.TAB+"1-5").performScrollTo().performClick();compose.onNodeWithTag(WanTestTags.TAB+"1-5").assertIsSelected()
        compose.waitUntilEvidence(10000){backend.paths.any{it.startsWith("/popular/route/json")}}
        compose.waitUntilEvidence(10000){var ready=false;scenario!!.withActivity{ready=it.model.state.value.pages[PageKey(Feed.ROUTES)]?.items?.isNotEmpty()==true};ready};capture("T10-route-before")
        scenario!!.withActivity{assertTrue((it.model.state.value.pages[PageKey(Feed.ROUTES)]!!.items.first() as Chapter).cover.orEmpty().isNotBlank())}
        compose.onNodeWithTag("route-cover",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("移动开发").performClick();compose.onNodeWithTag("route-cover",useUnmergedTree=true).assertIsDisplayed();capture("T10-route-detail")
        compose.onNodeWithTag(WanTestTags.BACK).performClick();compose.onNodeWithTag(WanTestTags.TAB+"1-5").assertIsSelected();capture("T10-route-return")
    }
    @Test fun actualOfflineBannerAppearsAndRestoresConnection(){
        val wifi=device.executeShellCommand("settings get global wifi_on").trim();val data=device.executeShellCommand("settings get global mobile_data").trim()
        val wifiEnabled=(wifi.toIntOrNull()?:0)!=0;val dataEnabled=(data.toIntOrNull()?:0)!=0
        val wifiConnectedBefore=runCatching{device.executeShellCommand("dumpsys connectivity")}.getOrDefault("").lineSequence().any{it.contains("NetworkAgentInfo{")&&it.contains("Transports: WIFI")}
        val deferMobileData=wifiEnabled && dataEnabled && wifiConnectedBefore
        // 新系统有专用命令，无需探测提权程序。部分真机执行不存在的程序时输出管道不会关闭。
        val rooted = android.os.Build.VERSION.SDK_INT < 30 && device.executeShellCommand("su 0 id").contains("uid=0")
        try {
            awaitSystemConnectivity(true)
            // API 26 上普通 shell 广播飞行模式会打崩 system_server；有 root 时按系统设置加广播，
            // 新系统用连通性命令，取不到 root 才退回直接关射频。
            if(android.os.Build.VERSION.SDK_INT>=30) {
                device.executeShellCommand("cmd connectivity airplane-mode enable")
                // 部分模拟器在飞行模式生效后几毫秒内就用虚拟网卡重新验证网络，离线窗口短到轮询抓不到；
                // 显式关闭 Wi-Fi 与移动数据让断网状态保持到断言完成，finally 会按原状态恢复。
                device.executeShellCommand("svc wifi disable")
                device.executeShellCommand("svc data disable")
            }
            else if(rooted) {
                device.executeShellCommand("su 0 settings put global airplane_mode_on 1")
                device.executeShellCommand("su 0 am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true")
            } else {device.executeShellCommand("svc wifi disable");device.executeShellCommand("svc data disable")}
            awaitSystemConnectivity(false)
            awaitOfflineBanner(true)
            capture("T10-offline-banner")
        }finally {
            // 飞行模式恢复时若移动数据先就绪，无线接管主网三十秒后会触发移动网滞留回收回调，干扰后续用例网络状态；这里先确保无线就绪再恢复移动数据。
            if(deferMobileData) device.executeShellCommand("svc data disable")
            if(android.os.Build.VERSION.SDK_INT>=30) device.executeShellCommand("cmd connectivity airplane-mode disable")
            else if(rooted) {
                device.executeShellCommand("su 0 settings put global airplane_mode_on 0")
                device.executeShellCommand("su 0 am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false")
            } else {device.executeShellCommand("svc wifi enable");if(!deferMobileData)device.executeShellCommand("svc data enable")}
            if(wifiEnabled)device.executeShellCommand("svc wifi enable")
            if(deferMobileData) {
                try {
                    val deadline=android.os.SystemClock.elapsedRealtime()+60000L
                    while(android.os.SystemClock.elapsedRealtime()<deadline) {
                        val dump=runCatching{device.executeShellCommand("dumpsys connectivity")}.getOrDefault("")
                        if(dump.lineSequence().any{it.contains("NetworkAgentInfo{")&&it.contains("Transports: WIFI")&&it.contains("VALIDATED")})break
                        android.os.SystemClock.sleep(250)
                    }
                }finally {
                    device.executeShellCommand("svc data enable")
                }
            } else if(dataEnabled) device.executeShellCommand("svc data enable")
        }
        awaitSystemConnectivity(true)
        awaitOfflineBanner(false);capture("T10-offline-restored")
    }
    @Test fun swipeTodoDeleteAndUndoPreserveCompletedState(){
        backend.todoRows+=mapOf("id" to 700,"title" to "滑动完成项","content" to "可撤销","dateStr" to "2026-12-07","status" to 1,"type" to 1,"priority" to 2)
        app.storage.saveUser(User(id=99,username="受控账号"));compose.onNodeWithTag(WanTestTags.NAV+4).performClick();compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU+Feed.TODOS.name));compose.onNodeWithTag(WanTestTags.MENU+Feed.TODOS.name).performClick();compose.waitUntilEvidence(10000){compose.onAllNodesWithTag("managed-700").fetchSemanticsNodes().isNotEmpty()};// 手势导航下从屏幕边缘起滑会被系统返回拦截，必须从行内起滑。
        compose.onNodeWithTag("managed-700").performTouchInput{swipeLeft(startX=width*0.9f,endX=width*0.1f,durationMillis=400)};compose.waitUntilEvidence(10000,"滑删未提交"){backend.todoRows.isEmpty()}
        compose.waitUntilEvidence(10000,"撤销提示未出现"){compose.onAllNodesWithText("撤销").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("撤销").performClick()
        try {
            compose.waitUntilEvidence(10000,"撤销未恢复"){backend.todoRows.size==1 && backend.todoRows.first()["status"]==1}
        } catch(error:Throwable) {
            throw AssertionError("撤销未恢复；rows=${backend.todoRows}；paths=${backend.paths}",error)
        }
        assertEquals(2,backend.todoRows.first()["priority"]);capture("T10-swipe-undo")
    }
}
