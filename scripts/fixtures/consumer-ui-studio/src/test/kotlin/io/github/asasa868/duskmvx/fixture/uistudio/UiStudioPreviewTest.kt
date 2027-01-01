/**
 * @projectName io.github.asasa868.duskmvx.fixture.uistudio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uistudio

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskThemeExport
import com.lzq.dusk.ui.token.*
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1200dp-normal-port-mdpi")
class UiStudioPreviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun runtimeSwitchUpdatesPreviewAndExportWithoutLeakingToSiblings() {
        var skin by mutableStateOf(StudioSkinFixture.Compact)
        var config by mutableStateOf(DuskThemePreviewConfig())
        val values = mutableMapOf<String, List<Any>>()
        compose.setContent { DuskSkinTheme(StudioSkinFixture.Spacious, false) {
            Probe("before", values)
            UiStudioTheme(skin, config, Modifier.size(390.dp, 760.dp)) { Probe("preview", values) }
            Probe("after", values)
        } }
        compose.waitForIdle(); assertEquals(values["before"], values["after"])
        fun assertSnapshot() {
            val snapshot = DuskThemeExport.snapshot(skin, config.dark, config.highContrast, config.reducedMotion, config.glassEnabled)
            val hex = JSONObject(DuskThemeExport.toJson(snapshot)).getJSONObject("tokens").getJSONObject("dusk.color.primary").getString("value")
            val color = values.getValue("preview")[0] as androidx.compose.ui.graphics.Color
            val argb = color.toArgb()
            val expected = "#%02X%02X%02X%02X".format(argb ushr 16 and 255, argb ushr 8 and 255, argb and 255, argb ushr 24 and 255)
            assertEquals(hex, expected); assertSame(skin.tokens, values.getValue("preview")[1])
            assertEquals(config.reducedMotion, values.getValue("preview")[2])
            assertEquals(config.fontScale, values.getValue("preview")[3]); assertEquals(if (config.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, values.getValue("preview")[4])
        }
        assertSnapshot()
        compose.runOnIdle { skin = StudioSkinFixture.Spacious; config = config.copy(dark = true, highContrast = true, reducedMotion = false, glassEnabled = true, rtl = true, fontScale = 1.6f) }
        compose.waitForIdle(); assertSnapshot(); assertEquals(values["before"], values["after"])
        compose.runOnIdle { config = DuskThemePreviewConfig() }; compose.waitForIdle(); assertSnapshot()
    }
    @Test fun invalidConfigIsReportedThenCorrectionRendersAndExports() {
        val state = StudioFixtureState(); var candidate by mutableFloatStateOf(Float.NaN)
        compose.setContent {
            val config = runCatching { DuskThemePreviewConfig(fontScale = candidate) }
            if (config.isFailure) com.lzq.dusk.ui.component.display.DuskSectionHeader("Invalid font scale")
            else UiStudioFixture(config = config.getOrThrow(), state = state)
        }
        compose.onNodeWithText("Invalid font scale").assertExists()
        compose.runOnIdle { candidate = 1f }
        compose.onNodeWithContentDescription("Export generic JSON").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("JSON: studio-compact/light").assertExists()
        compose.onNodeWithContentDescription("Export Tokens Studio").performClick()
        compose.onNodeWithText("Native: studio-compact").assertExists()
        for (value in listOf(0f, -1f, Float.POSITIVE_INFINITY)) assertThrows(IllegalArgumentException::class.java) { DuskThemePreviewConfig(fontScale = value) }
    }
    @Test fun dynamicUnavailableFallbackAndExplicitPaletteAreVisibleAndImmediate() {
        val english = compose.activity.resources
        val chinese = compose.activity.createConfigurationContext(
            Configuration().apply { setLocale(Locale.SIMPLIFIED_CHINESE) },
        ).resources
        var resources by mutableStateOf(english)
        var scheme by mutableStateOf<androidx.compose.material3.ColorScheme?>(null)
        var observed = androidx.compose.ui.graphics.Color.Unspecified
        compose.setContent {
            CompositionLocalProvider(LocalResources provides resources) {
                UiStudioTheme(StudioSkinFixture.Compact, DuskThemePreviewConfig(dynamicColor = true), Modifier.size(390.dp, 760.dp), scheme) {
                    val primary = MaterialTheme.colorScheme.primary
                    SideEffect { observed = primary }
                }
            }
        }
        fun verifyFallback(fallback: String, notice: String) {
            compose.onNodeWithText(notice).assertExists()
            compose.onNodeWithText(fallback).assertExists()
            compose.runOnIdle { scheme = StudioSkinFixture.Spacious.light }
            compose.waitForIdle()
            assertEquals(StudioSkinFixture.Spacious.light.primary, observed)
            compose.onNodeWithText(fallback).assertDoesNotExist()
        }
        verifyFallback("Dynamic color is unavailable; using the skin fallback", "Static glass preview; live background sampling is disabled")
        compose.runOnIdle { resources = chinese; scheme = null }
        verifyFallback("动态色不可用，已回退皮肤", "静态玻璃预览，实时背景采样已关闭")
    }
    @Composable private fun Probe(key: String, values: MutableMap<String, List<Any>>) {
        val sample = listOf(MaterialTheme.colorScheme.primary, duskThemeTokens(), duskReducedMotion(), LocalDensity.current.fontScale, LocalLayoutDirection.current)
        SideEffect { values[key] = sample }
    }
}

