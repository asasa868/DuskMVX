/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 18:05
 * @version 2.5.0
 * @description: 反馈组测试
 *
 * 覆盖弹窗确认/取消与内置按钮文案、底部弹层、加载/骨架/进度渲染、空错态操作与重试，
 * 并验证空态与错误态的回调抛异常时页面不崩溃。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.ui.component.feedback.DuskAlertDialog
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.feedback.DuskConfirmDialog
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.component.feedback.DuskProgressBar
import com.lzq.dusk.ui.component.feedback.DuskSkeleton
import com.lzq.dusk.ui.component.feedback.DuskSkeletonTag
import com.lzq.dusk.ui.theme.DuskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskFeedbackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun alertDialogConfirmAndDismissInvokeTheirCallbacks() {
        var confirms = 0
        var dismisses = 0
        compose.setContent {
            DuskTheme {
                DuskAlertDialog(
                    title = "提示",
                    message = "内容",
                    confirmText = "继续",
                    dismissText = "稍后",
                    onConfirm = { confirms++ },
                    onDismiss = { dismisses++ },
                )
            }
        }

        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("稍后").performClick()

        assertEquals(1, confirms)
        assertEquals(1, dismisses)
    }

    @Test
    fun confirmDialogUsesBuiltInActionLabels() {
        var confirms = 0
        var dismisses = 0
        compose.setContent {
            DuskTheme {
                DuskConfirmDialog(
                    message = "确定删除？",
                    onConfirm = { confirms++ },
                    onDismiss = { dismisses++ },
                    destructive = true,
                )
            }
        }

        compose.onNodeWithText("Confirm").assertIsDisplayed()
        compose.onNodeWithText("Confirm").performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(1, confirms)
        assertEquals(1, dismisses)
    }

    @Test
    fun bottomSheetRendersTitleAndContent() {
        compose.setContent {
            DuskTheme {
                DuskBottomSheet(onDismissRequest = {}, title = "选择操作") {
                    androidx.compose.material3.Text("弹层内容")
                }
            }
        }

        compose.onNodeWithText("选择操作").assertIsDisplayed()
        compose.onNodeWithText("弹层内容").assertIsDisplayed()
    }

    @Test
    fun loadingShowsText() {
        compose.setContent { DuskTheme { DuskLoading(text = "正在加载") } }

        compose.onNodeWithText("正在加载").assertIsDisplayed()
    }

    @Test
    fun skeletonRendersRequestedLines() {
        compose.setContent {
            DuskTheme { DuskSkeleton(lines = 3, showAvatar = true, animated = false) }
        }

        compose.onNodeWithTag(DuskSkeletonTag).assertExists()
    }

    @Test
    fun progressBarExposesDescriptionForBothModes() {
        compose.setContent {
            DuskTheme {
                androidx.compose.foundation.layout.Column {
                    DuskProgressBar(progress = 0.4f, contentDescription = "上传进度")
                    DuskProgressBar(progress = null, contentDescription = "等待进度")
                }
            }
        }

        compose.onNodeWithContentDescription("上传进度").assertExists()
        compose.onNodeWithContentDescription("等待进度").assertExists()
    }

    @Test
    fun emptyStateActionInvokesAndSurvivesThrowingCallback() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskEmptyState(
                    message = "暂无内容",
                    description = "稍后再试",
                    actionText = "刷新",
                    onActionClick = {
                        clicks++
                        throw IllegalStateException("空态操作内部失败")
                    },
                )
            }
        }

        compose.onNodeWithText("刷新").performClick()

        assertEquals("回调必须被调用一次", 1, clicks)
        compose.onNodeWithText("暂无内容").assertIsDisplayed()
    }

    @Test
    fun errorStateRetryInvokesAndSurvivesThrowingCallback() {
        var retries = 0
        compose.setContent {
            DuskTheme {
                DuskErrorState(
                    message = "加载失败",
                    retryText = "重试",
                    onRetry = {
                        retries++
                        throw IllegalStateException("重试内部失败")
                    },
                )
            }
        }

        compose.onNodeWithText("重试").performClick()

        assertEquals("重试必须被调用一次", 1, retries)
        compose.onNodeWithText("加载失败").assertIsDisplayed()
    }
}
