/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 设备滑动画廊用例
 *
 * 使用真实文件解码后双击缩放并翻页。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test

class GalleryMediaDeviceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun navigate() {
        compose.setContent { GalleryDemo() }
        fun waitForImage(name: String) {
            compose.waitUntil(15000) { compose.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() }
        }
        waitForImage("日出时的青山")
        val first = compose.onNodeWithContentDescription("日出时的青山")
        first.assertIsDisplayed().performTouchInput { doubleClick() }
        compose.onNode(hasText("还原") or hasText("Reset zoom")).performClick()
        first.performTouchInput { swipeLeft() }
        waitForImage("晚霞中的山谷")
        compose.onNodeWithContentDescription("晚霞中的山谷").assertIsDisplayed()
    }
}
