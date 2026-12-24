/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 16:30
 * @version 2.9.0
 * @description: 一体按钮组语义与边界测试
 *
 * 空组不占操作位，禁用动作不会通过玻璃父层触发。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.component.button.DuskButtonGroup
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskButtonGroupTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun actionsKeepSeparateCallbacksAndDisabledState() {
        var first = 0
        var second = 0
        compose.setContent {
            DuskTheme { DuskButtonGroup(listOf(DuskAction("复制") { first++ }, DuskAction("分享", false) { second++ })) }
        }
        compose.onNodeWithText("复制").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("分享").assertIsNotEnabled().performClick()
        assertEquals(1, first)
        assertEquals(0, second)
    }

    @Test fun emptyGroupHasNoClickableNodes() {
        compose.setContent { DuskTheme { Column { DuskButtonGroup(emptyList()) } } }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }
}
