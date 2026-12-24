/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 17:45
 * @version 2.5.0
 * @description: 按钮组测试
 *
 * 覆盖点击、加载中禁用、无 Role 缺失、48dp 触控目标与图标描述；加载态不得吞掉状态回调。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskFloatingActionButton
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun buttonClickInvokesCallback() {
        var clicks = 0
        compose.setContent {
            DuskTheme { DuskButton(text = "保存", onClick = { clicks++ }) }
        }

        compose.onNodeWithText("保存").performClick()

        assertEquals("点击必须回调一次", 1, clicks)
    }

    @Test
    fun loadingButtonBlocksClickAndShowsProgress() {
        var clicks = 0
        compose.setContent {
            DuskTheme { DuskButton(text = "提交", onClick = { clicks++ }, loading = true) }
        }

        compose.onNodeWithText("提交").performClick()

        assertEquals("加载中不得回调", 0, clicks)
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
    }

    @Test
    fun disabledButtonDoesNotClick() {
        var clicks = 0
        compose.setContent {
            DuskTheme { DuskButton(text = "禁用", onClick = { clicks++ }, enabled = false) }
        }

        compose.onNodeWithText("禁用").performClick()

        assertEquals("禁用状态不得回调", 0, clicks)
    }

    @Test
    fun allVariantsRenderText() {
        val variants = DuskButtonVariant.entries
        compose.setContent {
            DuskTheme {
                Column {
                    variants.forEach { variant ->
                        DuskButton(text = variant.name, onClick = {}, variant = variant)
                    }
                }
            }
        }

        variants.forEach { variant ->
            compose.onNodeWithText(variant.name).assertExists()
        }
    }

    @Test
    fun iconButtonExposesRoleDescriptionAndTouchTarget() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskIconButton(
                    icon = DuskIcons.Close,
                    contentDescription = "关闭",
                    onClick = { clicks++ },
                )
            }
        }

        val node = compose.onNodeWithContentDescription("关闭")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        node.assertHeightIsAtLeast(48.dp)
        node.performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun roundFabIsClickableAndDescribed() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskFloatingActionButton(
                    icon = DuskIcons.Check,
                    contentDescription = "完成",
                    onClick = { clicks++ },
                )
            }
        }

        compose.onNodeWithContentDescription("完成").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun extendedFabShowsTextAndClicks() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskFloatingActionButton(
                    icon = DuskIcons.Check,
                    contentDescription = "新建",
                    onClick = { clicks++ },
                    extendedText = "新建",
                )
            }
        }

        compose.onNodeWithText("新建").assertExists().assertHasClickAction()
        compose.onNodeWithText("新建").performClick()

        assertEquals(1, clicks)
    }
}
