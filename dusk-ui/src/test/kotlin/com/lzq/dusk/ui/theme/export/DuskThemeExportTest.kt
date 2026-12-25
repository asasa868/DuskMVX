/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 10:15"
 * @version 2.11.0
 * @description 设计令牌快照与双格式契约测试
 *
 * 固定设计契约并独立验证运行解析、序列化与预览作用域。
 */
package com.lzq.dusk.ui.theme.export

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskDesignToken.*
import com.lzq.dusk.ui.token.*
import java.util.Locale
import java.util.TimeZone
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskThemeExportTest {
    @Test fun genericSchemaHasEveryIndependentRequiredIdAndOriginalColor() {
        val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, false)
        val json = JSONObject(DuskThemeExport.toJson(snapshot))
        assertEquals(setOf("schema", "schemaVersion", "skinId", "mode", "profile", "tokens"), json.keys().asSequence().toSet())
        assertEquals("dusk.design-tokens", json.getString("schema"))
        assertEquals(1, json.getInt("schemaVersion"))
        assertEquals("neutral", snapshot.skinId)
        val tokens = json.getJSONObject("tokens")
        assertEquals(requiredIds(), tokens.keys().asSequence().toSet())
        assertEquals(158, tokens.length())
        assertEquals("#0B6FD2FF", tokens.getJSONObject("dusk.color.primary").getString("value"))
        assertEquals("#643E2DFF", tokens.getJSONObject("dusk.color.onTertiaryFixedVariant").getString("value"))
        assertEquals(24, tokens.getJSONObject("dusk.shape.large").getJSONObject("value").getInt("amount"))
        assertEquals("dp", tokens.getJSONObject("dusk.shape.large").getJSONObject("value").getString("unit"))
        assertEquals(30, tokens.keys().asSequence().toSet().count { it.startsWith("dusk.typography.") })
        assertTrue(tokens.getJSONObject("dusk.typography.titleMedium").has("extensions"))
    }

    @Test fun customValuesFontsAndNativeProjectionRemainStructuredAndEscaped() {
        val family = "中文;族=\"演示\"\n\\family"
        val font = DuskFontToken.Named("registered", family, FontFamily.Monospace)
        val skin = DuskSkin("custom", DuskLightColorScheme, DuskDarkColorScheme, DuskTokenSet(
            shapes = DuskShapeTokens(large = 0.dp),
            typography = DuskTypographyTokens(titleMedium = DuskTextToken(21.sp, 31.sp, 570, (-0.625).sp, font)),
            motion = DuskMotionTokens(press = DuskSpringToken(0.71234567f, 456.25f)),
            glass = DuskGlassTokens(clear = DuskGlassMaterialTokens(DuskGlassBase.PRIMARY, 0.8f, 0.9f, 7.dp)),
        ))
        val snapshot = DuskThemeExport.snapshot(skin, false)
        val genericText = DuskThemeExport.toJson(snapshot)
        val generic = JSONObject(genericText).getJSONObject("tokens")
        val studioText = DuskThemeExport.toTokensStudioJson(snapshot)
        val studio = JSONObject(studioText).getJSONObject("dusk")
        assertFalse(genericText.contains(FontFamily.Monospace.toString()))
        assertFalse(studioText.contains("\u0024type"))
        assertEquals(family, generic.getJSONObject("dusk.font.registered").getJSONObject("value").getString("designFamily"))
        val title = studio.getJSONObject("typography").getJSONObject("titleMedium").getJSONObject("value")
        assertEquals(family, title.getString("fontFamily"))
        assertEquals("-0.625px", title.getString("letterSpacing"))
        assertEquals("570", title.getString("fontWeight"))
        assertEquals("0px", studio.getJSONObject("shape").getJSONObject("large").getString("value"))
        assertEquals("dampingRatio=0.712346;stiffness=456.25", studio.getJSONObject("extension").getJSONObject("motion").getJSONObject("press").getString("value"))
        assertEquals("7px", studio.getJSONObject("glass").getJSONObject("material").getJSONObject("clear").getJSONObject("elevation").getString("value"))
        assertEquals("id=" + designQuote("registered") + ";designFamily=" + designQuote(family),
            studio.getJSONObject("extension").getJSONObject("font").getJSONObject("registered").getString("value"))
        assertTrue(studio.getJSONObject("typography").getJSONObject("bodyLarge").getString("description").contains("system-default"))
    }

    @Test fun snapshotAndRuntimeShareDynamicContrastMotionAndGlassResolution() {
        val skin = DuskSkins.brand("brand", Color.Red)
        val dynamic = DuskBrandPalette(Color.Blue).dark
        for (dark in listOf(false, true)) for (high in listOf(false, true)) for (requested in listOf(false, true)) for (available in listOf(false, true)) {
            val scheme = if (available) dynamic else null
            val snapshot = DuskThemeExport.snapshot(skin, dark, high, true, true, requested, scheme)
            val runtime = resolveDuskTheme(skin, dark, DuskThemeOptions(requested, high), explicitReducedMotion = true, dynamicScheme = scheme)
            assertEquals(runtime.dynamicColorApplied, snapshot.dynamicColorApplied)
            assertEquals(requested, snapshot.dynamicColorRequested)
            assertEquals(high, snapshot.highContrast)
            assertTrue(snapshot.reducedMotion)
            assertTrue(snapshot.glassEnabled)
            val nodes = snapshot.nodes
            assertEquals(Rgba(designColor(runtime.colors.primary)), nodes.getValue("dusk.color.primary"))
            val glass = resolveDuskGlassColors(DuskGlassMaterial.CLEAR, runtime.colors, high, skin.tokens.glass)
            assertEquals(Rgba(designColor(glass.fill)), nodes.getValue("dusk.glass.resolved.clear.fill"))
            assertEquals(Policy(false), nodes.getValue("dusk.policy.effectsEnabled"))
        }
    }

    @Test fun canonicalBytesIgnoreLocaleTimeZoneAndInputOrderAndEscapeStrings() {
        val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, true)
        val initial = DuskThemeExport.toJson(snapshot)
        val initialStudio = DuskThemeExport.toTokensStudioJson(snapshot)
        val locale = Locale.getDefault()
        val zone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"))
            assertEquals(initial, DuskThemeExport.toJson(snapshot))
            assertEquals(initialStudio, DuskThemeExport.toTokensStudioJson(snapshot))
            assertEquals(initial, DuskThemeExport.toJson(snapshot))
            val first = canonicalDesignJson(linkedMapOf("z" to -0.0, "中文" to "引号\"反斜\\换行\n", "a" to 1.2345675))
            val second = canonicalDesignJson(linkedMapOf("a" to 1.2345675, "中文" to "引号\"反斜\\换行\n", "z" to 0))
            assertEquals(first, second)
            assertEquals("引号\"反斜\\换行\n", JSONObject(first).getString("中文"))
            assertEquals(1.234568, JSONObject(first).getDouble("a"), 0.0)
            assertTrue(initial.endsWith("\n") && !initial.endsWith("\n\n") && !initial.contains('\r'))
        } finally {
            Locale.setDefault(locale)
            TimeZone.setDefault(zone)
        }
    }

    @Test fun invalidNodesReferencesDuplicatesAndNonFiniteValuesAreRejected() {
        val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, false)
        val nodes = snapshot.nodes.toList()
        assertThrows(IllegalArgumentException::class.java) { validateDesignNodes(nodes + nodes.first()) }
        assertThrows(IllegalArgumentException::class.java) { validateDesignNodes(nodes.drop(1)) }
        assertThrows(IllegalArgumentException::class.java) { validateDesignNodes(nodes + ("dusk.unknown" to Ratio(1f))) }
        assertThrows(IllegalArgumentException::class.java) { canonicalDesignJson(mapOf("value" to Double.NaN)) }
        assertThrows(IllegalArgumentException::class.java) { canonicalDesignJson(mapOf("value" to Float.POSITIVE_INFINITY)) }
        assertThrows(IllegalArgumentException::class.java) { designColor(Color.Unspecified) }
        val missing = DuskFontToken.Named("missing", "Missing", FontFamily.Monospace)
        val bad = nodes.map { (id, node) ->
            id to if (id == "dusk.typography.bodyLarge") Typography(DuskTextToken(14.sp, 20.sp, fontFamily = missing)) else node
        }
        assertThrows(IllegalArgumentException::class.java) { validateDesignNodes(bad) }
    }

    private fun requiredIds(): Set<String> {
        val ids = mutableSetOf<String>()
        val colors = "primary onPrimary primaryContainer onPrimaryContainer inversePrimary secondary onSecondary secondaryContainer onSecondaryContainer tertiary onTertiary tertiaryContainer onTertiaryContainer background onBackground surface onSurface surfaceVariant onSurfaceVariant inverseSurface inverseOnSurface error onError errorContainer onErrorContainer outline outlineVariant scrim surfaceBright surfaceContainerLowest surfaceContainerLow surfaceContainer surfaceContainerHigh surfaceContainerHighest surfaceDim surfaceTint primaryFixed primaryFixedDim onPrimaryFixed onPrimaryFixedVariant secondaryFixed secondaryFixedDim onSecondaryFixed onSecondaryFixedVariant tertiaryFixed tertiaryFixedDim onTertiaryFixed onTertiaryFixedVariant"
        fun add(group: String, names: String) { names.split(" ").forEach { ids += "dusk.$group.$it" } }
        add("color", colors)
        add("shape", "extraSmall small medium large extraLarge")
        add("spacing", "none xs sm md lg xl xxl xxxl")
        add("density", "compact regular touch row page panel")
        val roles = "displayLarge displayMedium displaySmall headlineLarge headlineMedium headlineSmall titleLarge titleMedium titleSmall bodyLarge bodyMedium bodySmall labelLarge labelMedium labelSmall"
        add("typography", roles)
        add("typography", roles.split(" ").joinToString(" ") { it + "Emphasized" })
        add("font", "system-default")
        add("motion", "short medium long press travel grow settle standard emphasized")
        for (material in listOf("clear", "frosted", "tinted", "thick")) {
            add("glass.material.$material", "base lightAlpha darkAlpha elevation")
            add("glass.resolved.$material", "fill content rim shade elevation")
        }
        add("glass.config", "rimLightAlpha rimDarkAlpha rimHighContrastAlpha shadeLightAlpha shadeDarkAlpha highlightWhiteAlpha highlightBlackAlpha blurRadius edgeWidth pressScale")
        add("policy", "effectsEnabled scrolling highContrast reducedMotion glassEnabled")
        return ids
    }
}

