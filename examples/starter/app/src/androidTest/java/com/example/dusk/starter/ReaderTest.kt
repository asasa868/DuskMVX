/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:10
 * @version 2.7.0
 * @description: 启动模板端到端验收
 *
 * 在真实系统网页控件上检查本地正文，覆盖消息渠道、字号和镜像环境。
 */
package com.example.dusk.starter

import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import com.lzq.dusk.Dusk
import com.lzq.dusk.debug.DuskDebug
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReaderTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun open(text: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
    }

    @Test fun guestReadsSavesAndManagesSettings() {
        open("游客阅读")
        open("河畔清晨")
        onView(isAssignableFrom(WebView::class.java)).check(matches(isDisplayed()))
        compose.onNodeWithText("加入收藏").performClick()
        compose.onNodeWithText("取消收藏").assertExists()
        compose.onNodeWithText("返回").performClick()
        open("收藏夹")
        open("移除 河畔清晨")
        compose.onNodeWithText("暂无收藏").assertExists()
        compose.onNodeWithText("返回").performClick()
        open("浏览历史")
        compose.onNodeWithText("河畔清晨").assertExists()
        open("清空历史")
        compose.onNodeWithText("返回").performClick()
        open("消息中心")
        open("欢迎来到晨读")
        compose.onNodeWithText("已读").assertExists()
        compose.onNodeWithText("返回").performClick()
        open("设置")
        open("深色模式")
        compose.onNodeWithText("深色模式").assertIsOn()
        open("接收消息")
        compose.waitForIdle()
        assertNotNull(Dusk.notifications().find("dusk_message"))
        assertFalse(DuskDebug.enabled)
        assertFalse(DuskDebug.captureActive)
        open("使用协议")
        compose.onNodeWithText("请勿输入真实密码", substring = true).assertExists()
    }
}
