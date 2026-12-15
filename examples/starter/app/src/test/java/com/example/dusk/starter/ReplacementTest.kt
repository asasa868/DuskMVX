/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:10
 * @version 2.7.0
 * @description: 整页替换与调试默认关闭测试
 *
 * 将整个登录入口交给宿主，验证原页面不会出现。
 */
package com.example.dusk.starter

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.debug.DuskDebug
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = StarterApplication::class)
class ReplacementTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun replaceWholeAccountPage() {
        val app = compose.activity.application as StarterApplication
        // region snippet:starter.replace
        val custom: Replacement = { Text("企业登录") }
        compose.setContent { Starter(app, mapOf(Page.ACCOUNT to custom)) }
        // endregion snippet:starter.replace
        compose.onNodeWithText("企业登录").assertExists()
        compose.onNodeWithText("游客阅读").assertDoesNotExist()
        assertFalse(DuskDebug.enabled)
        assertFalse(DuskDebug.captureActive)
    }
}
