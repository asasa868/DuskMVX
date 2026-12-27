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

import android.content.pm.ApplicationInfo
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.ui.component.feedback.DuskAlertDialog
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.feedback.DuskConfirmDialog
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.component.feedback.DuskProgressBar
import com.lzq.dusk.ui.component.feedback.DuskSkeleton
import com.lzq.dusk.ui.component.feedback.DuskSkeletonTag
import com.lzq.dusk.ui.theme.DuskDarkColorScheme
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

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

        compose.onNodeWithText("提示").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("内容").assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("稍后").performClick()

        assertEquals(1, confirms)
        assertEquals(1, dismisses)
    }

    @Test
    fun alertSeparatesOptionalDismissActionFromBackRequests() {
        val showAction = mutableStateOf(false)
        var requests = 0
        var clicks = 0
        compose.setContent {
            DuskTheme {
                DuskAlertDialog(
                    message = "操作提示",
                    confirmText = "继续",
                    onConfirm = {},
                    onDismiss = { requests++ },
                    dismissText = if (showAction.value) "稍后" else null,
                    onDismissClick = { clicks++ },
                    dismissible = !showAction.value,
                )
            }
        }

        compose.onNodeWithText("操作提示").assertIsDisplayed()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        pressDialogBack()
        assertEquals(1, requests)

        compose.runOnIdle { showAction.value = true }
        compose.onNodeWithText("稍后").performClick()
        pressDialogBack()
        assertEquals(1, clicks)
        assertEquals(1, requests)
    }

    @Test
    fun confirmKeepsCancelActiveWhenBackIsBlockedAndUsesDangerColorOnlyWhenRequested() {
        val destructive = mutableStateOf(true)
        var dismisses = 0
        compose.runOnIdle {
            // 独立弹窗窗口遵循宿主应用的从右向左支持声明和系统字号。
            val appInfo = compose.activity.applicationInfo
            appInfo.flags = appInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            RuntimeEnvironment.setFontScale(1.6f)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale = 1.6f),
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDuskReducedMotion provides true,
            ) {
                // 暗色主题能区分主操作和危险操作的文字颜色。
                DuskTheme(darkTheme = true) {
                    DuskConfirmDialog(
                        title = "删除确认",
                        message = "无法撤销",
                        confirmText = "删除",
                        cancelText = "保留",
                        onConfirm = {},
                        onDismiss = { dismisses++ },
                        destructive = destructive.value,
                        dismissible = !destructive.value,
                    )
                }
            }
        }

        compose.onNodeWithText("删除确认").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("无法撤销").assertIsDisplayed()
        val label = buttonTextLayout("删除").layoutInput
        assertEquals(DuskDarkColorScheme.onError, label.style.color)
        assertEquals(LayoutDirection.Rtl, label.layoutDirection)
        assertEquals(1.6f, label.density.fontScale, 0f)
        val confirm = compose.onNodeWithText("删除").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val cancel = compose.onNodeWithText("保留").assertIsDisplayed()
        val cancelBounds = cancel.fetchSemanticsNode().boundsInRoot
        assertTrue("确认按钮应位于取消按钮的左侧：$confirm、$cancelBounds", confirm.right <= cancelBounds.left)
        pressDialogBack()
        assertEquals(0, dismisses)
        cancel.performClick()
        assertEquals(1, dismisses)

        compose.runOnIdle { destructive.value = false }
        pressDialogBack()
        assertEquals(2, dismisses)
        assertEquals(DuskDarkColorScheme.onPrimary, buttonTextLayout("删除").layoutInput.style.color)
    }

    private fun pressDialogBack() {
        compose.runOnIdle {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun buttonTextLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
        return results.single()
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
