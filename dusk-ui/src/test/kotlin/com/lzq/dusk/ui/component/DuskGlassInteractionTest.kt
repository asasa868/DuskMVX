/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 16:20
 * @version 2.9.0
 * @description: 玻璃按压与取消交互测试
 *
 * 用实际交互源检验视觉膨胀和取消落定，减少动效时保持静态。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskFloatingActionButton
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskGlassInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun pressSwellsAndCancelRestoresOriginalBounds() {
        val source = MutableInteractionSource()
        compose.setContent {
            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(100.dp).duskPressEffect(source).testTag("glass"))
            }
        }
        val node = compose.onNodeWithTag("glass")
        val resting = node.fetchSemanticsNode().boundsInRoot.width
        val press = PressInteraction.Press(androidx.compose.ui.geometry.Offset.Zero)
        compose.runOnIdle { runBlocking { source.emit(press) } }
        compose.mainClock.advanceTimeBy(600)
        assertTrue(node.fetchSemanticsNode().boundsInRoot.width > resting)

        compose.runOnIdle { runBlocking { source.emit(PressInteraction.Cancel(press)) } }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(resting, node.fetchSemanticsNode().boundsInRoot.width, 0.05f)
    }

    @Test fun reducedMotionNeverChangesBoundsOnPress() {
        val source = MutableInteractionSource()
        compose.setContent {
            CompositionLocalProvider(LocalDuskReducedMotion provides true) {
                Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(100.dp).duskPressEffect(source).testTag("glass"))
                }
            }
        }
        val node = compose.onNodeWithTag("glass")
        val resting = node.fetchSemanticsNode().boundsInRoot.width
        compose.runOnIdle { runBlocking { source.emit(PressInteraction.Press(androidx.compose.ui.geometry.Offset.Zero)) } }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(resting, node.fetchSemanticsNode().boundsInRoot.width, 0.001f)
    }

    @Test fun disabledFabRetainsDescriptionAndBlocksAction() {
        var clicks = 0
        compose.setContent {
            DuskTheme { DuskFloatingActionButton(DuskIcons.Check, "新建阅读", { clicks++ }, enabled = false) }
        }
        compose.onNodeWithContentDescription("新建阅读").assertIsNotEnabled().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(0, clicks)
    }
}
