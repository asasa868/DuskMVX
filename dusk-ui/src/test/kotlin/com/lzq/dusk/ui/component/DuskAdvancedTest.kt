/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 22:01
 * @version 2.6.0
 * @description: 进阶组件交互和无障碍断言
 *
 * 校验读屏操作、错误提示、焦点次序、选择路径、禁用状态与手势回调。
 */
package com.lzq.dusk.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.ui.component.action.*
import com.lzq.dusk.ui.component.feedback.*
import com.lzq.dusk.ui.component.list.*
import com.lzq.dusk.ui.component.media.*
import com.lzq.dusk.ui.component.picker.*
import com.lzq.dusk.ui.form.*
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import android.net.Uri

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskAdvancedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun errorsAndOrder() {
        val form = DuskFormController().apply {
            register("a", "", DuskFormRule.required("必填"))
            register("b")
        }
        compose.setContent {
            Column {
                DuskFormField(form, "a", "标题", Modifier.testTag("first"))
                DuskFormField(form, "b", "正文", Modifier.testTag("second"))
                DuskBanner("通知")
            }
        }
        compose.runOnIdle { assertFalse(form.submit { fail() }) }
        compose.onNodeWithTag("first").assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 0f))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "必填")).performTextInput("内容")
        compose.onNodeWithTag("first").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        compose.onNodeWithTag("second").assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f))
        compose.onNodeWithText("通知").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test fun stepsRatingAndPanel() {
        var score by mutableIntStateOf(0)
        var step by mutableIntStateOf(0)
        var open by mutableStateOf(false)
        compose.setContent {
            Column {
                DuskStepper(listOf("选书", "评价"), step, { step = it })
                DuskRating(score, { score = it }, { "$it 星" })
                DuskAccordion("更多", open, { open = it }) { Text("详情") }
            }
        }
        compose.onNodeWithText("2 · 评价").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("5 星").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).performClick().assertIsSelected()
        compose.onNodeWithText("详情").assertDoesNotExist()
        compose.onNodeWithText("更多").performClick()
        compose.onNodeWithText("详情").assertExists()
        compose.onNodeWithText("更多").performClick()
        compose.onNodeWithText("详情").assertDoesNotExist()
    }

    @Test fun menuTooltipAndBottomAction() {
        var hits = 0
        compose.setContent {
            Column {
                DuskDropdownMenu("菜单", listOf(DuskAction("不可用", false) { fail() }, DuskAction("执行") { hits++ }))
                DuskBottomActionBar(listOf(DuskAction("完成") { hits++ }))
                DuskTooltip("帮助", "提示内容")
            }
        }
        compose.onNodeWithText("菜单").performClick()
        compose.onNodeWithText("不可用").assertIsNotEnabled()
        compose.onNodeWithText("执行").performClick()
        compose.onNodeWithText("完成").performClick()
        compose.onNodeWithText("帮助").performClick()
        compose.onNodeWithText("提示内容").assertExists()
        compose.runOnIdle { assertEquals(2, hits) }
    }

    @Test fun selectionAndCancellation() {
        var path by mutableStateOf(listOf("one", "leaf"))
        var time: LocalTime? = null
        val options = listOf(DuskChoice("one", "一级", listOf(DuskChoice("leaf", "叶子"))), DuskChoice("two", "另一级"))
        compose.setContent {
            Column {
                DuskCascadePicker(options, path, { path = it }, "选择")
                DuskDatePicker(LocalDate.of(2024, 2, 29), { fail() }, "日期", "确定", "取消")
                DuskTimePicker(LocalTime.NOON, { time = it }, "时间", "确定", "取消")
            }
        }
        compose.onNodeWithText("一级").performClick()
        compose.onNodeWithText("另一级").performClick()
        compose.onNodeWithText("叶子").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("two"), path) }
        compose.onNodeWithText("日期 2024-02-29").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("时间 12:00").performClick()
        compose.onNodeWithText("确定").performClick()
        compose.runOnIdle { assertEquals(LocalTime.NOON, time) }
    }

    @Test fun gridCapAndUploadFailure() {
        var selected by mutableStateOf<Uri?>(null)
        var failure: Exception? = null
        compose.setContent {
            Column {
                DuskUpload(selected, "上传", { throw IllegalArgumentException("坏图") }, { failure = it })
                DuskImageGrid((1..10).toList()) { Text("图片 $it") }
            }
        }
        compose.onNodeWithText("上传").assertIsNotEnabled()
        compose.onNodeWithText("图片 9").assertExists()
        compose.onNodeWithText("图片 10").assertDoesNotExist()
        compose.runOnIdle { selected = Uri.parse("file:///missing.jpg") }
        compose.onNodeWithText("上传").performClick()
        compose.runOnIdle { assertEquals("坏图", failure?.message) }
        compose.onNodeWithText("上传").assertIsEnabled()
    }

    @Test fun sortAndSwipe() {
        var moved = -1
        var archived = 0
        compose.setContent {
            Column {
                Spacer(Modifier.height(120.dp))
                DuskActionRow(1, 3, { moved = it }, "上移", "下移", "归档", { archived++ }, Modifier.testTag("row")) { Text("书摘") }
            }
        }
        val row = compose.onNodeWithTag("row")
        val actions = row.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("上移", "下移", "归档"), actions.map { it.label })
        compose.runOnIdle { assertTrue(actions.first().action()); assertEquals(0, moved) }
        row.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(1, archived) }
        row.performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(0f, height.toFloat()))
            up()
        }
        compose.runOnIdle { assertEquals(2, moved) }
    }

    @Test fun reducedMotionOverride() {
        compose.setContent {
            CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                check(duskReducedMotion())
                DuskSkeleton(animated = true)
            }
        }
        compose.onNodeWithTag("DuskSkeleton").assertExists()
    }
}
