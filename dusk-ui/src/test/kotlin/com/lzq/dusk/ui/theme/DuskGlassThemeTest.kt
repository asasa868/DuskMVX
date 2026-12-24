/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 13:00
 * @version 2.10.0
 * @description: 玻璃组件主题 opt-in 与组合边界测试
 *
 * 覆盖默认无玻璃、显式启用恢复玻璃、嵌套关闭、主题包装不重置，以及暗色高对比 RTL 大字号减少动效组合。
 */
package com.lzq.dusk.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy
import com.lzq.dusk.ui.token.LocalDuskReducedMotion
import com.lzq.dusk.ui.token.duskReducedMotion
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskGlassThemeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun defaultThemeDoesNotPaintGlassAndExplicitThemeRestoresIt() {
        var glass by mutableStateOf(false)
        compose.setContent {
            DuskTheme(darkTheme = false) {
                if (glass) {
                    DuskGlassTheme { SecondaryStage() }
                } else {
                    SecondaryStage()
                }
            }
        }
        compose.waitForIdle()
        val defaultImage = compose.onNodeWithTag("secondary").captureToImage().toPixelMap()
        val sampleX = minOf(12, defaultImage.width / 4)
        val sampleY = defaultImage.height / 2
        val defaultPixel = defaultImage[sampleX, sampleY]
        val expected = DuskLightColorScheme.secondaryContainer
        assertColorClose(expected, defaultPixel)

        compose.runOnIdle { glass = true }
        compose.waitForIdle()
        val glassImage = compose.onNodeWithTag("secondary").captureToImage().toPixelMap()
        val glassPixel = glassImage[sampleX, sampleY]
        val delta = abs(glassPixel.red - defaultPixel.red) +
            abs(glassPixel.green - defaultPixel.green) +
            abs(glassPixel.blue - defaultPixel.blue)
        assertTrue("显式玻璃主题应恢复可见玻璃外观，实际色差 $delta", delta > 0.12f)
    }

    @Test
    fun nestedGlassThemeAndThemeWrappersKeepExplicitChoice() {
        val observed = BooleanArray(7)
        compose.setContent {
            Column {
                DuskTheme { GlassProbe(0, observed) }
                DuskGlassTheme { GlassProbe(1, observed) }
                DuskGlassTheme { DuskTheme { GlassProbe(2, observed) } }
                DuskTheme { DuskGlassTheme { GlassProbe(3, observed) } }
                DuskGlassTheme {
                    DuskBrandTheme(Color(0xFF146C63), dark = false) { GlassProbe(4, observed) }
                }
                DuskGlassTheme {
                    DuskGlassTheme(enabled = false) { GlassProbe(5, observed) }
                }
                DuskGlassTheme(enabled = false) {
                    DuskGlassTheme { GlassProbe(6, observed) }
                }
            }
        }
        compose.waitForIdle()
        assertArrayEquals(
            booleanArrayOf(false, true, true, true, true, false, true),
            observed,
        )
    }

    @Test
    fun glassThemeCombinesWithDarkHighContrastRtlLargeTextAndReducedMotion() {
        var highContrast = false
        var reduced = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(1f, 1.6f),
                LocalDuskReducedMotion provides true,
                LocalDuskThemeOptions provides DuskThemeOptions(highContrast = true),
            ) {
                DuskGlassTheme {
                    DuskTheme(darkTheme = true) {
                        Column(
                            modifier = Modifier.width(320.dp).padding(16.dp)
                                .background(MaterialTheme.colorScheme.background)
                                .testTag("combined-root"),
                        ) {
                            val policyHighContrast = LocalDuskGlassPolicy.current.highContrast
                            val currentReduced = duskReducedMotion()
                            SideEffect {
                                highContrast = policyHighContrast
                                reduced = currentReduced
                            }
                            DuskButton(
                                text = "继续阅读",
                                onClick = {},
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DuskTextField(
                                value = "正文内容",
                                onValueChange = {},
                                label = "阅读标题",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DuskSwitch(checked = true, onCheckedChange = {}, label = "夜间模式")
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue("高对比设置必须传递到玻璃策略", highContrast)
        assertTrue("减少动效设置必须保持生效", reduced)
        compose.onNodeWithText("继续阅读").assertHeightIsAtLeast(48.dp)
        compose.onNode(hasSetTextAction()).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("夜间模式").assertHeightIsAtLeast(48.dp)
        val image = compose.onNodeWithTag("combined-root").captureToImage().toPixelMap()
        assertTrue(image.width > 0 && image.height > 0)
    }

    @Composable
    private fun SecondaryStage() {
        Box(
            modifier = Modifier.size(width = 360.dp, height = 160.dp)
                .background(Color(0xFFFF00FF)),
            contentAlignment = Alignment.Center,
        ) {
            DuskButton(
                text = "Secondary",
                onClick = {},
                modifier = Modifier.testTag("secondary"),
                variant = DuskButtonVariant.SECONDARY,
            )
        }
    }

    @Composable
    private fun GlassProbe(index: Int, observed: BooleanArray) {
        val enabled = LocalDuskGlassThemeEnabled.current
        SideEffect { observed[index] = enabled }
    }

    private fun assertColorClose(expected: Color, actual: Color) {
        assertTrue(
            "颜色不一致：expected=$expected actual=$actual",
            abs(expected.red - actual.red) < 0.04f &&
                abs(expected.green - actual.green) < 0.04f &&
                abs(expected.blue - actual.blue) < 0.04f,
        )
    }
}
