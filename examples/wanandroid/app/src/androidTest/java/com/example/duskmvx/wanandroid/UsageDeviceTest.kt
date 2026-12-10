package com.example.duskmvx.wanandroid

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import com.example.duskmvx.wanandroid.usage.UsageActivity
import com.example.duskmvx.wanandroid.usage.UsageCatalog
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** 六十三个组合界面条目逐一点击执行，同时核对真实结果和代码展开。 */
class UsageDeviceTest {
    @get:Rule(order = 0) val guard=DeviceGuardRule()
    @get:Rule(order = 1) val compose=createEmptyComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private val device=UiDevice.getInstance(instrumentation)
    private val evidence get()=File(context.getExternalFilesDir(null),"device-evidence").apply{mkdirs()}
    private fun reveal(list:String,description:String){compose.onNodeWithTag(list).performScrollToNode(hasContentDescription(description));compose.waitForIdle()}
    private fun capture(name:String){compose.waitForIdle();device.dumpWindowHierarchy(File(evidence,"$name.xml"));assertTrue(device.takeScreenshot(File(evidence,"$name.png")))}
    @Test fun everyUsagePageAndButtonProducesActualResult(){
        val results=JSONArray()
        ActivityScenario.launch<UsageActivity>(Intent(context,UsageActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).useScenario(compose){scenario->
            UsageCatalog.groups.forEach{group->
                scenario.withActivity{it.showGroups()};compose.waitForIdle()
                reveal("usage-groups","域:"+group.id);compose.onNodeWithContentDescription("域:"+group.id).performClick();compose.waitForIdle()
                group.items.forEach{item->
                    reveal("usage-items","执行:"+item.id);compose.onNodeWithContentDescription("执行:"+item.id).performClick()
                    if(item.notificationPermission || (item.id=="connectivity.permission.request" && com.lzq.dawn.util.network.LocalNetworkPermission.isRequired(context)))device.wait(Until.findObject(By.res("com.android.permissioncontroller","permission_allow_button")),5000)?.click()
                    var actual=""
                    try{compose.waitUntilEvidence(12000){scenario.withActivity{actual=it.lastResult};actual.startsWith(item.id+":")}}catch(error:Throwable){capture("failed-"+item.id);throw AssertionError("条目未完成："+item.id+"；上次结果："+actual,error)}
                    results.put(JSONObject().put("group",group.id).put("item",item.id).put("title",item.title).put("result",actual));File(evidence,"usage-results.json").writeText(results.toString(2))
                    assertFalse("演示失败：$actual",actual.removePrefix(item.id+":").startsWith("失败："));assertTrue(actual.contains("通过：")||actual.contains("需要外部条件："))
                    reveal("usage-items","代码:"+item.id);compose.onNodeWithContentDescription("代码:"+item.id).performClick();compose.waitForIdle()
                    reveal("usage-items","片段:"+item.id);compose.onNodeWithContentDescription("片段:"+item.id).assertTextContains(item.code,substring=true)
                    reveal("usage-items","代码:"+item.id);compose.onNodeWithContentDescription("代码:"+item.id).performClick()
                }
                capture("usage-"+group.id)
            }
        }
        assertEquals(63,results.length());assertEquals(UsageCatalog.groups.sumOf{it.items.size},results.length())
    }
}
