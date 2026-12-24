/**
 * @projectName io.github.asasa868.duskmvx.fixture.uicore
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具主题与像素契约测试
 *
 * 通过公开 API 验证中性默认色、默认不透明表面、玻璃切换、嵌套关闭与亮暗对比度。
 */
package io.github.asasa868.duskmvx.fixture.uicore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.display.DuskCardVariant
import com.lzq.dusk.ui.theme.DuskDarkColorScheme
import com.lzq.dusk.ui.theme.DuskGlassTheme
import com.lzq.dusk.ui.theme.DuskLightColorScheme
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.theme.duskContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class UiCoreContractTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun defaultPaletteIsNeutralAndMeetsContrast() {
        val twilight = setOf(
            Color(0xFF17685F),
            Color(0xFFA0D5C8),
            Color(0xFFF3F6F5),
            Color(0xFF101716),
            Color(0xFF146C63),
            Color(0xFF14564D),
        )
        for (scheme in listOf(DuskLightColorScheme, DuskDarkColorScheme)) {
            assertFalse("默认主色不得沿用暮光品牌色", scheme.primary in twilight)
            assertFalse("默认背景不得沿用暮光品牌色", scheme.background in twilight)
            assertFalse("默认表面不得沿用暮光品牌色", scheme.surface in twilight)
            val pairs = listOf(
                scheme.primary to scheme.onPrimary,
                scheme.primaryContainer to scheme.onPrimaryContainer,
                scheme.secondary to scheme.onSecondary,
                scheme.secondaryContainer to scheme.onSecondaryContainer,
                scheme.tertiary to scheme.onTertiary,
                scheme.tertiaryContainer to scheme.onTertiaryContainer,
                scheme.background to scheme.onBackground,
                scheme.surface to scheme.onSurface,
                scheme.surfaceVariant to scheme.onSurfaceVariant,
                scheme.error to scheme.onError,
                scheme.errorContainer to scheme.onErrorContainer,
                scheme.inverseSurface to scheme.inverseOnSurface,
            )
            for ((foreground, background) in pairs) {
                assertTrue(
                    "默认主题对比度不足：$foreground on $background = ${duskContrast(foreground, background)}",
                    duskContrast(foreground, background) >= 4.5f,
                )
            }
            assertTrue("轮廓对比度不足", duskContrast(scheme.outline, scheme.surface) >= 3f)
        }
        assertEquals(Color(0xFF0B6FD2), DuskLightColorScheme.primary)
        assertEquals(Color(0xFFF2F2F7), DuskLightColorScheme.background)
        assertEquals(Color(0xFF7CC0FF), DuskDarkColorScheme.primary)
        assertEquals(Color(0xFF1C1C1E), DuskDarkColorScheme.surface)
    }

    @Test
    fun defaultThemeIsOpaqueAndGlassThemeTogglesAndNestsOff() {
        var glass by mutableStateOf(false)
        compose.setContent {
            DuskTheme(darkTheme = false) {
                Box(
                    Modifier.size(320.dp, 280.dp)
                        .background(Color.Magenta)
                        .padding(12.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        if (glass) {
                            DuskGlassTheme {
                                DuskButton(
                                    text = "",
                                    onClick = {},
                                    modifier = Modifier.fillMaxWidth().testTag("button-probe"),
                                    variant = DuskButtonVariant.SECONDARY,
                                )
                                Spacer(Modifier.height(8.dp))
                                DuskCard(
                                    modifier = Modifier.fillMaxWidth().height(64.dp).testTag("card-probe"),
                                    variant = DuskCardVariant.OUTLINED,
                                ) {}
                            }
                        } else {
                            DuskButton(
                                text = "",
                                onClick = {},
                                modifier = Modifier.fillMaxWidth().testTag("button-probe"),
                                variant = DuskButtonVariant.SECONDARY,
                            )
                            Spacer(Modifier.height(8.dp))
                            DuskCard(
                                modifier = Modifier.fillMaxWidth().height(64.dp).testTag("card-probe"),
                                variant = DuskCardVariant.OUTLINED,
                            ) {}
                        }
                        Spacer(Modifier.height(8.dp))
                        DuskGlassTheme(enabled = false) {
                            DuskButton(
                                text = "",
                                onClick = {},
                                modifier = Modifier.fillMaxWidth().testTag("nested-button"),
                                variant = DuskButtonVariant.SECONDARY,
                            )
                            Spacer(Modifier.height(8.dp))
                            DuskCard(
                                modifier = Modifier.fillMaxWidth().height(64.dp).testTag("nested-card"),
                                variant = DuskCardVariant.OUTLINED,
                            ) {}
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val expectedButton = DuskLightColorScheme.secondaryContainer
        val expectedCard = DuskLightColorScheme.surface
        val defaultButton = centerPixel("button-probe")
        val defaultCard = centerPixel("card-probe")
        assertColorClose(expectedButton, defaultButton)
        assertColorClose(expectedCard, defaultCard)
        assertColorClose(expectedButton, centerPixel("nested-button"))
        assertColorClose(expectedCard, centerPixel("nested-card"))

        compose.runOnIdle { glass = true }
        compose.waitForIdle()
        val glassButton = centerPixel("button-probe")
        val glassCard = centerPixel("card-probe")
        assertTrue("显式玻璃主题应改变按钮填充", colorDelta(glassButton, defaultButton) > 0.12f)
        assertTrue("显式玻璃主题应改变卡片填充", colorDelta(glassCard, defaultCard) > 0.12f)
        assertColorClose(expectedButton, centerPixel("nested-button"))
        assertColorClose(expectedCard, centerPixel("nested-card"))

        compose.runOnIdle { glass = false }
        compose.waitForIdle()
        assertColorClose(expectedButton, centerPixel("button-probe"))
        assertColorClose(expectedCard, centerPixel("card-probe"))
    }

    private fun centerPixel(tag: String): Color {
        val image = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
        return image[image.width / 2, image.height / 2]
    }

    private fun colorDelta(first: Color, second: Color): Float = maxOf(
        abs(first.red - second.red),
        abs(first.green - second.green),
        abs(first.blue - second.blue),
    )

    private fun assertColorClose(expected: Color, actual: Color) {
        assertTrue(
            "颜色不一致：expected=$expected actual=$actual",
            colorDelta(expected, actual) < 0.03f,
        )
    }

}
