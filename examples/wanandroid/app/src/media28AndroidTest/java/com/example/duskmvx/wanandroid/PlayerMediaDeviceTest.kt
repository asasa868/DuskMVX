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
import com.lzq.dusk.R as DuskR
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PlayerMediaDeviceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun controls() {
        compose.setContent { PlayerDemo() }
        val mute = verifiedDuskText(DuskR.string.dusk_text_player_controls_mute, "静音", "Mute")
        val unmute = verifiedDuskText(DuskR.string.dusk_text_player_controls_unmute, "取消静音", "Unmute")
        val full = verifiedDuskText(DuskR.string.dusk_text_player_controls_fullscreen, "全屏", "Fullscreen")
        val exit = verifiedDuskText(DuskR.string.dusk_text_player_controls_exit_fullscreen, "退出全屏", "Exit fullscreen")
        compose.onNodeWithText(mute).performClick()
        compose.onNodeWithText(unmute).assertIsDisplayed().performClick()
        compose.onNodeWithText(full).performClick()
        compose.onNodeWithText("选择本机音视频").assertDoesNotExist()
        compose.onNodeWithText(exit).performClick()
        compose.onNodeWithText("选择本机音视频").assertIsDisplayed()
    }
}
