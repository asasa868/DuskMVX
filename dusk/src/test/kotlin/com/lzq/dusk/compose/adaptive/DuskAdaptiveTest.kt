/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 17:05
 * @version 2.8.0
 * @description 窗口边界、铰链与焦点验收
 *
 * 在同一窗口模拟分屏、书写方向变化和极大字号，验证实际测量结果。
 */
package com.lzq.dusk.compose.adaptive

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1100dp-h800dp-normal-land-mdpi")
class DuskAdaptiveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun gridBreakpointsAndLocalWidth() {
        assertEquals(listOf(4, 8, 8, 12), listOf(599, 600, 839, 840).map { duskGridColumns(it.dp) })
        assertThrows(IllegalArgumentException::class.java) { duskGridColumns(Dp.Unspecified) }
        compose.setContent {
            DuskBoundedContent(limit = 640.dp) { BasicText("列数 $it", Modifier.fillMaxWidth()) }
        }
        compose.onNodeWithText("列数 8").assertWidthIsEqualTo(640.dp)
    }

    @Test fun offsetCreaseAndTabletopAvoidPhysicalPixels() {
        val frame = IntRect(0, 0, 900, 660)
        val origin = Offset(100f, 60f)
        val crease = DuskHinge(Rect(550f, 0f, 550f, 1000f), true)
        val middle = DuskHinge(Rect(0f, 360.5f, 1000f, 380.5f), false)
        assertEquals(listOf(frame.copy(left = 450), frame.copy(right = 450)), safePanes(frame, listOf(crease), origin, true))
        assertEquals(listOf(frame.copy(bottom = 300), frame.copy(top = 321)), safePanes(frame, listOf(middle), origin, false))
        assertTrue(safePanes(frame, listOf(DuskHinge(Rect(0f, 0f, 1000f, 900f), true)), origin, false).isEmpty())
    }

    @Test fun resizeKeepsSelectionAndMovesListToStartInRtl() {
        var width by mutableStateOf(960.dp)
        var selected by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DuskListDetailScaffold(selected, Modifier.width(width), currentDuskWindow(),
                    list = { BasicText("收件箱", Modifier.fillMaxSize()) },
                    detail = { BasicText("信件", Modifier.fillMaxSize()) })
            }
        }
        compose.onNodeWithText("收件箱").assertWidthIsEqualTo(480.dp)
        assertTrue(compose.onNodeWithText("收件箱").fetchSemanticsNode().boundsInRoot.left >=
            compose.onNodeWithText("信件").fetchSemanticsNode().boundsInRoot.right)
        compose.runOnIdle { width = 420.dp }
        compose.onNodeWithText("收件箱").assertDoesNotExist()
        compose.onNodeWithText("信件").assertWidthIsEqualTo(420.dp)
        compose.runOnIdle { selected = false }
        compose.onNodeWithText("收件箱").assertIsDisplayed()
        compose.onNodeWithText("信件").assertDoesNotExist()
    }

    @Test fun capIsLocalAndStackingUsesOriginalScale() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                Column {
                    DuskFontScaleLayout(maxScale = 1.2f) { stacked -> BasicText("$stacked "+LocalDensity.current.fontScale) }
                    DuskFontScaleLayout { BasicText("系统 "+LocalDensity.current.fontScale) }
                }
            }
        }
        val first = compose.onNodeWithText("true 1.2").assertIsDisplayed().fetchSemanticsNode()
        val second = compose.onNodeWithText("系统 2.0").assertIsDisplayed().fetchSemanticsNode()
        assertTrue(first.boundsInRoot.bottom <= second.boundsInRoot.top)
    }

    @Test fun keyboardAndControllerOnlyConsumeMatchingFirstPresses() {
        fun command(code: Int, meta: Int = 0, repeat: Int = 0) = duskCommand(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, repeat, meta))
        assertEquals(DuskCommand.ACTIVATE, command(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(DuskCommand.DISMISS, command(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(DuskCommand.SEARCH, command(KeyEvent.KEYCODE_F, KeyEvent.META_CTRL_ON))
        assertEquals(DuskCommand.PREVIOUS, command(KeyEvent.KEYCODE_TAB, KeyEvent.META_SHIFT_ON))
        assertEquals(DuskCommand.NEXT, command(KeyEvent.KEYCODE_TAB))
        assertNull(command(KeyEvent.KEYCODE_F))
        assertNull(command(KeyEvent.KEYCODE_ENTER, repeat = 1))
        assertNull(command(KeyEvent.KEYCODE_ENTER, KeyEvent.META_ALT_ON))
        assertNull(duskCommand(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)))
    }

    @Test fun stylusEventsReachObserverWithoutReplacingClick() {
        val observed = mutableListOf<PointerType>()
        var clicks = 0
        compose.setContent {
            Box(Modifier.fillMaxSize().duskInput({ type, _ -> observed.add(type) }) { false }
                .clickable { clicks++ })
        }
        compose.runOnIdle {
            val pen = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_STYLUS }
            val point = MotionEvent.PointerCoords().apply { x = 180f; y = 180f; pressure = 0.6f }
            val now = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, 1, arrayOf(pen), arrayOf(point),
                    0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
                try {
                    compose.activity.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
        }
        compose.runOnIdle {
            assertTrue(observed.contains(PointerType.Stylus))
            assertEquals(1, clicks)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun mouseObservationPreservesFocusAndTouch() {
        val observed = mutableSetOf<PointerType>()
        compose.setContent {
            Box(Modifier.size(80.dp).testTag("输入").duskInput({ type, _ -> observed.add(type) }) { false })
        }
        val input = compose.onNodeWithTag("输入")
        input.requestFocus().assertIsFocused()
        input.performMouseInput { click() }
        input.performTouchInput { click() }
        compose.runOnIdle { assertTrue(observed.containsAll(listOf(PointerType.Mouse, PointerType.Touch))) }
    }
}
