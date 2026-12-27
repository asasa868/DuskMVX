/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 18:42
 * @version 2.9.0
 * @description: 玻璃背景与前景分层测试
 *
 * 对旧版及新版的实际绘制取样，确保降级仍有可见底色且前景保持清晰。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.*
import com.lzq.dusk.ui.theme.DuskDarkColorScheme
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.theme.DuskThemeOptions
import com.lzq.dusk.ui.theme.LocalDuskThemeOptions
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskGlassRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun directHighContrastOptionsPaintOpaqueGlassWithoutThemeWrapper() {
        compose.setContent {
            MaterialTheme(colorScheme = DuskDarkColorScheme) {
                CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(highContrast = true)) {
                    Box(Modifier.size(100.dp).background(Color.Red).duskGlass(DuskGlassMaterial.CLEAR).testTag("direct"))
                }
            }
        }
        val pixels = compose.onNodeWithTag("direct").captureToImage().toPixelMap()
        assertEquals(DuskDarkColorScheme.surface.toArgb(), pixels[pixels.width / 2, pixels.height / 2].toArgb())
    }

    @Test fun staticFallbackPaintsMaterialWithoutBlurringForeground() {
        compose.setContent {
            CompositionLocalProvider(LocalDuskGlassPolicy provides DuskGlassPolicy(effectsEnabled = true, scrolling = true)) {
                DuskTheme {
                    DuskGlassBackdrop(
                        Modifier.size(160.dp).testTag("frame"),
                        background = { Box(Modifier.fillMaxSize().background(Color.Red)) },
                    ) {
                        Box(Modifier.size(100.dp).align(Alignment.Center).duskGlass().testTag("glass"), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(20.dp).background(Color.Blue))
                        }
                    }
                }
            }
        }
        val pixels = compose.onNodeWithTag("glass").captureToImage().toPixelMap()
        val center = pixels[pixels.width / 2, pixels.height / 2]
        val face = pixels[pixels.width / 2, pixels.height / 4]
        assertTrue("前景保持纯蓝，未被背景模糊", center.blue > 0.98f && center.red < 0.02f && center.green < 0.02f)
        assertTrue("降级材质遮住高饱和背景", face.green > 0.5f && face.blue > 0.5f)
        assertEquals(1f, face.alpha, 0.001f)
    }
}
