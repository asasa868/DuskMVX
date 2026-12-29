/**
 * @projectName com.lzq.dusk.ui.preview
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 固定预览环境与画廊绘制测试
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.preview

import android.content.ContentResolver
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskThemeExport
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h1000dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskThemePreviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun previewMatchesSnapshotAndDoesNotReadSystemOrInheritHostPolicies() {
        val skin = DuskSkins.Neutral
        val samples = mutableMapOf<String, List<Any>>()
        compose.setContent {
            val context = LocalContext.current
            val isolated = remember { object : ContextWrapper(context) {
                override fun getContentResolver(): ContentResolver = throw AssertionError("固定预览不得读取系统解析器")
            } }
            CompositionLocalProvider(LocalDuskThemeOptions provides DuskThemeOptions(true, true), LocalDuskReducedMotion provides true,
                LocalDuskGlassPolicy provides DuskGlassPolicy(true, true, true), LocalDensity provides Density(2f, 3f), LocalLayoutDirection provides LayoutDirection.Rtl) {
                Capture("before", samples)
                CompositionLocalProvider(LocalContext provides isolated) {
                    DuskThemePreview(skin, DuskThemePreviewConfig(fontScale = 1.6f), modifier = Modifier.size(200.dp)) { Capture("preview", samples) }
                }
                Capture("after", samples)
            }
        }
        compose.waitForIdle()
        assertEquals(samples.getValue("before"), samples.getValue("after"))
        val preview = samples.getValue("preview")
        assertEquals(listOf(false, true, false, false, 1.6f, LayoutDirection.Ltr, 2f), preview.take(7))
        val snapshot = DuskThemeExport.snapshot(skin, false, reducedMotion = true)
        assertEquals(snapshot.resolved.colors.primary, preview[7])
        assertSame(skin.tokens, preview[8])
    }

    @Test fun dynamicRequestFallbackAndInjectedPaletteFollowSameSnapshot() {
        var config by mutableStateOf(DuskThemePreviewConfig(dynamicColor = true))
        var injected by mutableStateOf<androidx.compose.material3.ColorScheme?>(null)
        var observed: DuskResolvedTheme? = null
        val dynamic = DuskBrandPalette(androidx.compose.ui.graphics.Color.Red).dark
        compose.setContent {
            DuskThemePreview(DuskSkins.Neutral, config, injected, Modifier.size(390.dp, 760.dp)) {
                val current = LocalDuskResolvedTheme.current
                SideEffect { observed = current }
                Box(Modifier.size(30.dp).testTag("custom-content"))
            }
        }
        val fallback = compose.activity.getString(R.string.dusk_ui_text_preview_dynamic_color_fallback)
        compose.onNodeWithText(fallback).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.dusk_ui_text_preview_static_glass_notice)).assertExists()
        assertFalse(requireNotNull(observed).dynamicColorApplied)
        compose.runOnIdle { injected = dynamic }
        compose.waitForIdle()
        assertEquals(dynamic.primary, requireNotNull(observed).colors.primary)
        assertTrue(requireNotNull(observed).dynamicColorApplied)
        compose.runOnIdle { config = config.copy(dynamicColor = false, dark = true, highContrast = true, reducedMotion = false, glassEnabled = true, rtl = true, fontScale = 2f) }
        compose.waitForIdle()
        val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, true, true, false, true, false, dynamic)
        val actual = requireNotNull(observed)
        assertEquals(duskColorRoles(snapshot.resolved.colors), duskColorRoles(actual.colors))
        assertEquals(snapshot.resolved.copy(colors = actual.colors), actual)
        compose.onNodeWithText(fallback).assertDoesNotExist()
    }

    @Test fun defaultGalleryPagesRenderAllGroupsAndLargeTextTemplates() {
        var config by mutableStateOf(DuskThemePreviewConfig())
        compose.setContent { DuskThemePreview(DuskSkins.Neutral, config, modifier = Modifier.size(390.dp, 760.dp)) }
        compose.onNodeWithTag("gallery-colors").assertExists()
        compose.onNodeWithTag("gallery-colors").performScrollToNode(hasTestTag("color-tertiaryFixedDim"))
        compose.onNodeWithTag("color-tertiaryFixedDim").assertExists()
        val pages = listOf(
            R.string.dusk_ui_text_preview_gallery_typography to "gallery-typography",
            R.string.dusk_ui_text_preview_gallery_dimensions to "gallery-dimensions",
            R.string.dusk_ui_text_preview_gallery_motion to "gallery-motion",
            R.string.dusk_ui_text_preview_gallery_glass to "gallery-glass",
            R.string.dusk_ui_text_preview_gallery_components to "gallery-components",
            R.string.dusk_ui_text_preview_gallery_forms to "gallery-form",
            R.string.dusk_ui_text_preview_gallery_settings to "gallery-settings",
        )
        for ((title, tag) in pages) {
            val label = compose.activity.getString(title)
            compose.onNodeWithText(label, useUnmergedTree = true).performScrollTo().performClick()
            compose.onNodeWithTag(tag).assertExists()
        }
        compose.runOnIdle { config = config.copy(dark = true, highContrast = true, rtl = true, fontScale = 2f, glassEnabled = true) }
        compose.onNodeWithTag("gallery-settings").captureToImage().let { assertTrue(it.width > 0 && it.height > 0) }
    }

    @Test fun invalidFontScaleFailsAtConstructionAndCopy() {
        for (value in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { DuskThemePreviewConfig(fontScale = value) }
            assertThrows(IllegalArgumentException::class.java) { DuskThemePreviewConfig().copy(fontScale = value) }
        }
    }

    @Test fun allGalleryPagesRenderAcrossExplicitConfigurationMatrix() {
        var config by mutableStateOf(DuskThemePreviewConfig())
        var density by mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 3f)) {
                DuskThemePreview(DuskSkins.Neutral, config, modifier = Modifier.size(390.dp, 760.dp))
            }
        }
        val pages = listOf(
            R.string.dusk_ui_text_preview_gallery_colors to "colors",
            R.string.dusk_ui_text_preview_gallery_typography to "typography",
            R.string.dusk_ui_text_preview_gallery_dimensions to "dimensions",
            R.string.dusk_ui_text_preview_gallery_motion to "motion",
            R.string.dusk_ui_text_preview_gallery_glass to "glass",
            R.string.dusk_ui_text_preview_gallery_components to "components",
            R.string.dusk_ui_text_preview_gallery_forms to "form",
            R.string.dusk_ui_text_preview_gallery_settings to "settings",
        )
        val profiles = listOf(DuskThemePreviewConfig(), DuskThemePreviewConfig(dark = true),
            DuskThemePreviewConfig(highContrast = true, rtl = true, fontScale = 1.6f),
            DuskThemePreviewConfig(dark = true, reducedMotion = false, glassEnabled = true),
            DuskThemePreviewConfig(dark = true, highContrast = true, glassEnabled = true, rtl = true, fontScale = 2f))
        for ((index, profile) in profiles.withIndex()) {
            compose.runOnIdle { config = profile; density = if (index % 2 == 0) 1f else 1.25f }
            for ((title, tag) in pages) {
                compose.onNodeWithText(compose.activity.getString(title), useUnmergedTree = true)
                    .performScrollTo()
                    .performClick()
                val bitmap = compose.onNodeWithTag("gallery-$tag").captureToImage()
                assertTrue("$profile $tag", bitmap.width > 0 && bitmap.height > 0)
            }
        }
    }

    @Test fun glassGalleryShowsLocalizedFallbackReason() {
        compose.setContent {
            DuskThemePreview(
                DuskSkins.Neutral,
                DuskThemePreviewConfig(glassEnabled = false),
                modifier = Modifier.size(390.dp, 760.dp),
            )
        }

        compose.onNodeWithText(
            compose.activity.getString(R.string.dusk_ui_text_preview_gallery_glass),
            useUnmergedTree = true,
        ).performScrollTo().performClick()

        val expected = compose.activity.getString(
            R.string.dusk_ui_text_preview_gallery_static_material_live_sampling_off,
            compose.activity.getString(R.string.dusk_ui_text_preview_gallery_glass_appearance_off),
        )
        compose.onNodeWithText(expected).assertExists()
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w420dp-h1000dp-normal-port-mdpi")
    fun previewUsesChineseResources() {
        compose.setContent {
            DuskThemePreview(
                DuskSkins.Neutral,
                DuskThemePreviewConfig(dynamicColor = true),
                modifier = Modifier.size(390.dp, 760.dp),
            )
        }

        compose.onNodeWithText("动态色不可用，已回退皮肤").assertExists()
        compose.onNodeWithText("静态玻璃预览，实时背景采样已关闭").assertExists()
        compose.onNodeWithText("排版", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithTag("gallery-typography").assertExists()
    }

    @Composable private fun Capture(key: String, samples: MutableMap<String, List<Any>>) {
        val policy = LocalDuskGlassPolicy.current
        val values = listOf(policy.highContrast, duskReducedMotion(), LocalDuskGlassThemeEnabled.current, policy.effectsEnabled,
            LocalDensity.current.fontScale, LocalLayoutDirection.current, LocalDensity.current.density,
            MaterialTheme.colorScheme.primary, duskThemeTokens())
        SideEffect { samples[key] = values }
    }
}

