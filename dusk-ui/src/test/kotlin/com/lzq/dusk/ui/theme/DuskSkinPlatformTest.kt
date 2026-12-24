/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 平台动态色与嵌套策略测试
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 30, 31, 37])
class DuskSkinPlatformTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun dynamicColorsApplyOnlyOnSupportedPlatformsAndBrandKeepsItsSeed() {
        val skin = DuskSkins.brand("platform", Color.Magenta)
        val samples = mutableMapOf<String, DuskResolvedTheme>()
        var expected = Color.Unspecified
        compose.setContent {
            val context = LocalContext.current
            val selected = if (Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(context).primary else skin.light.primary
            SideEffect { expected = selected }
            CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(dynamicColor = true)) {
                DuskSkinTheme(skin, false) {
                    Probe("skin", samples)
                    DuskTheme(false) { Probe("legacy", samples) }
                    DuskBrandTheme(Color.Blue, false) { Probe("brand", samples) }
                }
            }
        }
        compose.waitForIdle()
        for (name in listOf("skin", "legacy")) {
            assertEquals(expected, samples.getValue(name).colors.primary)
            assertTrue(samples.getValue(name).dynamicColorRequested)
            assertEquals(Build.VERSION.SDK_INT >= 31, samples.getValue(name).dynamicColorApplied)
            assertSame(skin.tokens, samples.getValue(name).tokens)
        }
        assertEquals(DuskBrandPalette(Color.Blue).light.primary, samples.getValue("brand").colors.primary)
        assertFalse(samples.getValue("brand").dynamicColorApplied)
    }

    @Test fun nestedSkinAndFalseLocalsCannotWeakenAccessibilityOrLeakGlassState() {
        val samples = mutableMapOf<String, Triple<Boolean, Boolean, Boolean>>()
        compose.setContent {
            CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(highContrast = true), LocalDuskReducedMotion provides true) {
                DuskSkinTheme(DuskSkins.Neutral, false) {
                    DuskGlassTheme(false) {
                        PolicyProbe("off", samples)
                        DuskGlassTheme(true) { PolicyProbe("on", samples) }
                    }
                    DuskGlassTheme(true) {
                        DuskGlassTheme(false) { PolicyProbe("inner-off", samples) }
                        CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(), LocalDuskReducedMotion provides false, LocalDuskGlassPolicy provides DuskGlassPolicy()) {
                            DuskSkinTheme(DuskSkins.brand("nested", Color.Red), false) { PolicyProbe("nested", samples) }
                        }
                        PolicyProbe("restored", samples)
                    }
                }
            }
            DuskTheme(false) { PolicyProbe("sibling", samples) }
        }
        compose.waitForIdle()
        listOf("off", "on", "inner-off", "nested", "restored").forEach { assertTrue(samples.getValue(it).first); assertTrue(samples.getValue(it).second) }
        assertFalse(samples.getValue("off").third)
        assertTrue(samples.getValue("on").third)
        assertFalse(samples.getValue("inner-off").third)
        assertTrue(samples.getValue("nested").third)
        assertTrue(samples.getValue("restored").third)
        assertEquals(Triple(false, false, false), samples.getValue("sibling"))
    }

    @Test fun systemAccessibilityAndLegacyUiWrappersUseSameResolver() {
        val resolver = compose.activity.contentResolver
        Settings.Secure.putInt(resolver, "high_text_contrast_enabled", 1)
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val skin = DuskSkins.brand("ui-wrapper", Color.Green)
        val samples = mutableMapOf<String, DuskResolvedTheme>()
        compose.setContent {
            DuskSkinTheme(skin, false) {
                DuskUiTheme(DuskThemeMode.DARK, false) { Probe("legacy-ui", samples) }
            }
            DuskUiSkinTheme(skin, DuskThemeMode.LIGHT, true) { Probe("skin-ui", samples) }
        }
        compose.waitForIdle()
        assertEquals(skin.dark.primary, samples.getValue("legacy-ui").colors.primary)
        assertEquals(skin.light.primary, samples.getValue("skin-ui").colors.primary)
        samples.values.forEach { assertTrue(it.highContrast); assertTrue(it.reducedMotion); assertSame(skin.tokens, it.tokens) }
    }

    @Composable private fun Probe(name: String, samples: MutableMap<String, DuskResolvedTheme>) {
        val resolved = requireNotNull(LocalDuskResolvedTheme.current)
        SideEffect { samples[name] = resolved }
    }

    @Composable private fun PolicyProbe(name: String, samples: MutableMap<String, Triple<Boolean, Boolean, Boolean>>) {
        val value = Triple(LocalDuskGlassPolicy.current.highContrast, duskReducedMotion(), LocalDuskGlassThemeEnabled.current)
        SideEffect { samples[name] = value }
    }
}

