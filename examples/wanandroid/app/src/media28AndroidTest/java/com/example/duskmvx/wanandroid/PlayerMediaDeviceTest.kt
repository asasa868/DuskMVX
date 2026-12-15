/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 设备播放控件测试
 *
 * 绑定真实内核切换静音与全屏。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PlayerMediaDeviceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun controls() {
        compose.setContent { PlayerDemo() }
        compose.onNodeWithText("静音").performClick()
        compose.onNodeWithText("取消静音").assertIsDisplayed().performClick()
        compose.onNodeWithText("全屏").performClick()
        compose.onNodeWithText("选择本机音视频").assertDoesNotExist()
        compose.onNodeWithText("退出全屏").performClick()
        compose.onNodeWithText("选择本机音视频").assertIsDisplayed()
    }
}
