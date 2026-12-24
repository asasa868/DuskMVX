/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 18:00
 * @version 2.5.0
 * @description: 展示组测试
 *
 * 覆盖卡片点击、列表项语义与点击、标签/头像/角标渲染、角标上限、分区标题操作触控高度，
 * 并用 RTL 组合断言前置图标跟随布局方向镜像。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.display.DuskAvatar
import com.lzq.dusk.ui.component.display.DuskBadge
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskDivider
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.display.DuskTag
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskDisplayTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cardRendersContentAndReceivesClick() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskCard(onClick = { clicks++ }) { Text("卡片内容") }
            }
        }

        compose.onNodeWithText("卡片内容").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun listItemExposesIconDescriptionAndClick() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskListItem(
                    headline = "标题",
                    supportingText = "说明",
                    leadingIcon = DuskIcons.Search,
                    leadingContentDescription = "搜索",
                    trailingIcon = null,
                    onClick = { clicks++ },
                )
            }
        }

        compose.onNodeWithContentDescription("搜索").assertExists()
        compose.onNodeWithText("标题").assertExists()
        compose.onNodeWithText("说明").assertExists()
        compose.onNodeWithText("标题").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun tagAvatarAndBadgeRenderContent() {
        compose.setContent {
            DuskTheme {
                androidx.compose.foundation.layout.Column {
                    DuskTag(text = "新")
                    DuskAvatar(initials = "张", contentDescription = "张三")
                    DuskBadge(count = 120, maxCount = 99, contentDescription = "99 条以上未读")
                }
            }
        }

        compose.onNodeWithText("新").assertExists()
        compose.onNodeWithContentDescription("张三").assertExists()
        compose.onNodeWithText("99+").assertExists()
    }

    @Test
    fun dividerKeepsNeighboursVisible() {
        compose.setContent {
            DuskTheme {
                androidx.compose.foundation.layout.Column {
                    Text("上方")
                    DuskDivider(insetStart = 16.dp)
                    Text("下方")
                }
            }
        }

        compose.onNodeWithText("上方").assertExists()
        compose.onNodeWithText("下方").assertExists()
    }

    @Test
    fun sectionHeaderActionIsClickableWithTouchTarget() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskSectionHeader(
                    title = "分区",
                    supportingText = "说明",
                    actionText = "查看全部",
                    onActionClick = { clicks++ },
                )
            }
        }

        val action = compose.onNodeWithText("查看全部")
        action.assertHeightIsAtLeast(48.dp)
        action.performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun leadingIconMirrorsUnderRtl() {
        var rtl by mutableStateOf(false)
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    DuskListItem(
                        headline = "标题",
                        leadingIcon = DuskIcons.Search,
                        leadingContentDescription = "前置图标",
                        trailingIcon = null,
                    )
                }
            }
        }

        val ltrLeft = compose.onNodeWithContentDescription("前置图标").getUnclippedBoundsInRoot().left
        compose.runOnIdle { rtl = true }
        val rtlLeft = compose.onNodeWithContentDescription("前置图标").getUnclippedBoundsInRoot().left

        assertTrue("RTL 下前置图标必须镜像到右侧：LTR=$ltrLeft RTL=$rtlLeft", rtlLeft > ltrLeft)
    }
}
