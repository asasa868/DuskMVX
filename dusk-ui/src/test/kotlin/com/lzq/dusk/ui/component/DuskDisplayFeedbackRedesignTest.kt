/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:50
 * @version 2.9.0
 * @description: 展示反馈改造的状态与无障碍回归
 *
 * 覆盖减少动效的静态反馈、非法进度、禁用点击、折叠焦点树及放大字号。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.component.action.DuskDropdownMenu
import com.lzq.dusk.ui.component.display.DuskAvatar
import com.lzq.dusk.ui.component.display.DuskBadge
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskCardVariant
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.feedback.DuskAccordion
import com.lzq.dusk.ui.component.feedback.DuskErrorState
import com.lzq.dusk.ui.component.feedback.DuskLoading
import com.lzq.dusk.ui.component.feedback.DuskProgressBar
import com.lzq.dusk.ui.component.feedback.DuskSkeleton
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskDisplayFeedbackRedesignTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reducedLoadingKeepsIndeterminateSemanticsAndStablePixels() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                    Column(Modifier.testTag("feedback")) {
                        DuskLoading(text = "正在加载", modifier = Modifier.testTag("loading"))
                        DuskProgressBar(contentDescription = "等待同步")
                        DuskSkeleton(animated = true)
                    }
                }
            }
        }
        compose.waitForIdle()
        val indeterminate = SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate,
        )
        compose.onNodeWithTag("loading").assert(indeterminate)
        compose.onNodeWithContentDescription("等待同步").assert(indeterminate)
        val before = compose.onNodeWithTag("feedback").captureToImage().pixels()
        assertTrue("截图必须包含实际绘制内容", before.distinct().size > 1)

        compose.mainClock.advanceTimeBy(640)
        compose.waitForIdle()
        val after = compose.onNodeWithTag("feedback").captureToImage().pixels()

        assertArrayEquals("减少动效时加载与骨架必须保持静态", before, after)
    }

    @Test
    fun determinateProgressClampsBoundsAndRejectsNanInSemantics() {
        var progress by mutableFloatStateOf(Float.NaN)
        compose.setContent {
            DuskTheme { DuskProgressBar(progress = progress, contentDescription = "下载进度") }
        }
        val node = compose.onNodeWithContentDescription("下载进度")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0f, 0f..1f)))

        listOf(-1f to 0f, 0.4f to 0.4f, 2f to 1f, Float.NEGATIVE_INFINITY to 0f, Float.POSITIVE_INFINITY to 1f).forEach { (input, expected) ->
            compose.runOnIdle { progress = input }

            node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(expected, 0f..1f)))
        }
    }

    @Test
    fun disabledCardsAndRowsDoNotDispatchTouch() {
        var clicks = 0
        compose.setContent {
            DuskTheme {
                Column {
                    DuskCard(Modifier.testTag("card"), variant = DuskCardVariant.ELEVATED, enabled = false, onClick = { clicks++ }) { Text("抬升卡片") }
                    DuskListItem("禁用行", Modifier.testTag("row"), onClick = { clicks++ }, enabled = false)
                }
            }
        }

        compose.onNodeWithTag("card").assertIsNotEnabled().assertHeightIsAtLeast(48.dp).performTouchInput { click() }
        compose.onNodeWithTag("row").assertIsNotEnabled().assertHeightIsAtLeast(64.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performTouchInput { click() }

        compose.runOnIdle { assertEquals(0, clicks) }
    }

    @Test
    fun menuDisablesUnavailableActionsAndRecoversWhenAnActionBecomesEnabled() {
        var enabled by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                    DuskDropdownMenu("操作", listOf(DuskAction("执行", enabled) { clicks++ }))
                }
            }
        }
        compose.onNodeWithText("操作").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithText("执行").assertDoesNotExist()

        compose.runOnIdle { enabled = true }
        compose.onNodeWithText("操作").assertIsEnabled().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("执行").assertHeightIsAtLeast(48.dp).performClick()

        compose.onNodeWithText("执行").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun menuClosesWhenItsLastEnabledActionIsDisabled() {
        var enabled by mutableStateOf(true)
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                    DuskDropdownMenu("操作", listOf(DuskAction("执行", enabled) { error("禁用操作不得执行") }))
                }
            }
        }
        compose.onNodeWithText("操作").performClick()
        compose.onNodeWithText("执行").assertExists()

        compose.runOnIdle { enabled = false }

        compose.onNodeWithText("执行").assertDoesNotExist()
        compose.onNodeWithText("操作").assertIsNotEnabled()
    }

    @Test
    fun reducedAccordionRemovesContentAndItsAccessibilityActionImmediately() {
        var expanded by mutableStateOf(true)
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                    DuskAccordion("更多", expanded, { expanded = it }) { Text("隐藏内容") }
                }
            }
        }
        compose.onNodeWithText("更多").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))

        compose.onNodeWithText("更多").performClick()

        compose.onNodeWithText("隐藏内容", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("更多").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
    }

    @Test
    fun sectionHeadingAndErrorAnnouncementRemainAvailableWithLargeRtlText() {
        var retries = 0
        compose.setContent {
            DuskTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalDensity provides Density(1f, fontScale = 1.6f),
                ) {
                    Column {
                        DuskSectionHeader("阅读分区", actionText = "查看", onActionClick = {})
                        DuskListItem("阅读标题", Modifier.testTag("largeRow"), supportingText = "多行说明")
                        DuskErrorState("加载失败", retryText = "重试", onRetry = { retries++ })
                    }
                }
            }
        }

        compose.onNodeWithText("阅读分区").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag("largeRow").assertHeightIsAtLeast(64.dp)
        compose.onNodeWithText("加载失败").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("重试").assertHeightIsAtLeast(48.dp).performClick()

        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun avatarUsesOneDescriptionAndBadgeRetainsItsVisibleCount() {
        compose.setContent {
            DuskTheme {
                Column {
                    DuskAvatar("张", contentDescription = "张三头像")
                    DuskBadge(count = 120, contentDescription = "超过九十九条未读")
                }
            }
        }

        compose.onNodeWithContentDescription("张三头像").assertExists()
        compose.onNodeWithText("张").assertDoesNotExist()
        compose.onNodeWithText("99+").assertExists()
        compose.onNodeWithContentDescription("超过九十九条未读").assertExists()
    }

    private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }
}
