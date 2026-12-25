/**
 * @projectName com.lzq.dusk.ui.theme.export
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 11:40"
 * @version 2.11.0
 * @description 不依赖产物基线的完整字段验收
 *
 * 锁定独立颜色清单，逐路径核对原生投影、解析语义与异常输入。
 */
package com.lzq.dusk.ui.theme.export

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskDesignToken.*
import com.lzq.dusk.ui.token.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskDesignSemanticTest {
    @Test fun all48ColorsMatchIndependentLockedRgbaTables() {
        val names = "primary onPrimary primaryContainer onPrimaryContainer inversePrimary secondary onSecondary secondaryContainer onSecondaryContainer tertiary onTertiary tertiaryContainer onTertiaryContainer background onBackground surface onSurface surfaceVariant onSurfaceVariant inverseSurface inverseOnSurface error onError errorContainer onErrorContainer outline outlineVariant scrim surfaceBright surfaceContainerLowest surfaceContainerLow surfaceContainer surfaceContainerHigh surfaceContainerHighest surfaceDim surfaceTint primaryFixed primaryFixedDim onPrimaryFixed onPrimaryFixedVariant secondaryFixed secondaryFixedDim onSecondaryFixed onSecondaryFixedVariant tertiaryFixed tertiaryFixedDim onTertiaryFixed onTertiaryFixedVariant".split(" ")
        val light = "0B6FD2 FFFFFF DCEBFF 082D55 86BFFF 5B6675 FFFFFF E8EBF0 20252C 8A5A44 FFFFFF FFE6DB 382014 F2F2F7 1C1C1E FFFFFF 1C1C1E E5E5EA 636366 2C2C2E F2F2F7 D92D20 FFFFFF FFE1DE 520A04 7C7C82 D1D1D6 000000 FFFFFF FFFFFF F8F8FA F2F2F7 E9E9EE DEDEE3 D8D8DD 0B6FD2 DCEBFF 9CCBFF 082D55 1D4E82 E8EBF0 C4CCD8 20252C 404955 FFE6DB EAB8A2 382014 643E2D"
        val dark = "7CC0FF 003258 0B3E66 DCEBFF 0B6FD2 BCC5D2 27313D 37414D E8EBF0 F1B69A 4E2413 653823 FFE6DB 000000 F2F2F7 1C1C1E F2F2F7 3A3A3C C7C7CC F2F2F7 1C1C1E FF7A70 5A1109 8E1B14 FFDAD6 8E8E93 48484A 000000 3A3A3C 0B0B0C 141416 1C1C1E 2C2C2E 3A3A3C 000000 7CC0FF DCEBFF 9CCBFF 082D55 1D4E82 E8EBF0 C4CCD8 20252C 404955 FFE6DB EAB8A2 382014 643E2D"
        for ((isDark, text) in listOf(false to light, true to dark)) {
            val values = text.split(" ")
            assertEquals(48, names.size); assertEquals(48, values.size)
            val nodes = DuskThemeExport.snapshot(DuskSkins.Neutral, isDark).nodes
            names.zip(values).forEach { (role, hex) -> assertEquals(role, Rgba("#$hex" + "FF"), nodes.getValue("dusk.color.$role")) }
        }
        assertEquals("#80402080", designColor(Color(0x80804020)))
    }

    @Test fun everyNativeLeafMatchesItsDefinedProjection() {
        for (dark in listOf(false, true)) for (high in listOf(false, true)) {
            val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, dark, high)
            val generic = JSONObject(DuskThemeExport.toJson(snapshot)).getJSONObject("tokens")
            val studio = JSONObject(DuskThemeExport.toTokensStudioJson(snapshot))
            fun countLeaves(obj: JSONObject): Int = obj.keys().asSequence().sumOf { key ->
                val child = obj.getJSONObject(key)
                if (child.has("type")) 1 else countLeaves(child)
            }
            assertEquals(setOf("dusk"), studio.keys().asSequence().toSet())
            assertEquals(158, countLeaves(studio))
            generic.keys().asSequence().forEach { id ->
                val leaf = generic.getJSONObject(id)
                val type = leaf.getString("type")
                val direct = type in setOf("color", "dimension", "typography")
                val path = if (direct) id else id.replaceFirst("dusk.", "dusk.extension.")
                val native = path.split('.').fold(studio) { parent, key -> parent.getJSONObject(key) }
                assertEquals(setOf("type", "value", "description"), native.keys().asSequence().toSet())
                assertTrue(native.getString("description").isNotBlank())
                fun n(value: Any): String = canonicalDesignNumber(value as Number)
                fun px(value: JSONObject): String = n(value.get("amount")) + "px"
                val expectedType = when (type) {
                    "color", "typography" -> type
                    "dimension" -> when { id.startsWith("dusk.shape.") -> "borderRadius"; id.startsWith("dusk.spacing.") -> "spacing"; id.startsWith("dusk.density.") -> "sizing"; else -> "dimension" }
                    else -> "other"
                }
                assertEquals(id, expectedType, native.getString("type"))
                when (type) {
                    "color" -> assertEquals(id, leaf.getString("value"), native.getString("value"))
                    "dimension" -> assertEquals(id, px(leaf.getJSONObject("value")), native.getString("value"))
                    "typography" -> {
                        val value = leaf.getJSONObject("value"); val projected = native.getJSONObject("value")
                        assertEquals(setOf("fontSize", "lineHeight", "letterSpacing", "fontWeight", "fontFamily"), projected.keys().asSequence().toSet())
                        for (field in listOf("fontSize", "lineHeight", "letterSpacing")) assertEquals(id, px(value.getJSONObject(field)), projected.getString(field))
                        assertEquals(n(value.get("fontWeight")), projected.getString("fontWeight"))
                        val font = generic.getJSONObject("dusk.font." + value.getString("fontFamily")).getJSONObject("value")
                        assertEquals(font.getString("designFamily"), projected.getString("fontFamily"))
                    }
                    else -> {
                        val value = leaf.get("value")
                        val expected = when (type) {
                            "number" -> n(value)
                            "boolean" -> if (value as Boolean) "true" else "false"
                            "string" -> (value as String).lowercase(java.util.Locale.ROOT)
                            "duration" -> n((value as JSONObject).get("amount")) + "ms"
                            "spring" -> (value as JSONObject).let { "dampingRatio=${n(it.get("dampingRatio"))};stiffness=${n(it.get("stiffness"))}" }
                            "cubicBezier" -> listOf("x1", "y1", "x2", "y2").joinToString(";") { "$it=${n((value as JSONObject).get(it))}" }
                            "font" -> "kind=system-default;designFamily=Roboto"
                            else -> error(type)
                        }
                        assertEquals(id, expected, native.getString("value"))
                    }
                }
            }
        }
    }

    @Test fun allResolvedTypographyAndGlassFieldsReadBackWithinCanonicalPrecision() {
        for (dark in listOf(false, true)) for (high in listOf(false, true)) {
            val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, dark, high, true, true)
            val parsed = JSONObject(DuskThemeExport.toJson(snapshot)).getJSONObject("tokens")
            snapshot.resolved.tokens.typography.roles.forEach { (role, token) ->
                val value = parsed.getJSONObject("dusk.typography.$role").getJSONObject("value")
                for ((field, amount) in listOf("fontSize" to token.fontSize.value, "lineHeight" to token.lineHeight.value, "letterSpacing" to token.letterSpacing.value)) {
                    assertEquals(amount.toDouble(), value.getJSONObject(field).getDouble("amount"), 0.00000051)
                    assertEquals("sp", value.getJSONObject(field).getString("unit"))
                }
                assertEquals(token.fontWeight, value.getInt("fontWeight"))
                assertEquals("system-default", value.getString("fontFamily"))
            }
            for (material in DuskGlassMaterial.entries) {
                val colors = resolveDuskGlassColors(material, snapshot.resolved.colors, high, snapshot.resolved.tokens.glass)
                val id = "dusk.glass.resolved.${material.name.lowercase(java.util.Locale.ROOT)}"
                for ((field, value) in listOf("fill" to colors.fill, "content" to colors.content, "rim" to colors.rim, "shade" to colors.shade)) assertEquals(designColor(value), parsed.getJSONObject("$id.$field").getString("value"))
                assertEquals(colors.elevation.value.toDouble(), parsed.getJSONObject("$id.elevation").getJSONObject("value").getDouble("amount"), 0.00000051)
            }
        }
    }

    @Test fun dynamicInputIsValidatedBeforeContrastAndIgnoredWhenNotRequested() {
        val incomplete = DuskLightColorScheme.copy(onSurface = Color.Unspecified)
        assertThrows(IllegalArgumentException::class.java) { DuskThemeExport.snapshot(DuskSkins.Neutral, false, highContrast = true, dynamicColor = true, dynamicColorScheme = incomplete) }
        val ignored = DuskThemeExport.snapshot(DuskSkins.Neutral, false, dynamicColorScheme = incomplete)
        assertFalse(ignored.dynamicColorRequested); assertFalse(ignored.dynamicColorApplied)
        assertEquals(DuskThemeExport.toJson(DuskThemeExport.snapshot(DuskSkins.Neutral, false)), DuskThemeExport.toJson(ignored))
    }

    @Test fun malformedStructuresAndIllegalModelValuesFailExplicitly() {
        val snapshot = DuskThemeExport.snapshot(DuskSkins.Neutral, false)
        fun reject(id: String, value: DuskDesignToken) {
            assertThrows(id, IllegalArgumentException::class.java) {
                validateDesignNodes(snapshot.nodes.map { (key, node) -> key to if (key == id) value else node })
            }
        }
        reject("dusk.shape.large", Dimension((-1).dp))
        reject("dusk.shape.large", Dimension(Float.NaN.dp))
        reject("dusk.color.primary", Rgba("#ffffff"))
        reject("dusk.motion.short", Duration(-1))
        reject("dusk.motion.short", Dimension(0.dp))
        reject("dusk.glass.config.pressScale", Ratio(Float.POSITIVE_INFINITY))
        reject("dusk.glass.config.pressScale", Ratio(0.999f))
        reject("dusk.glass.config.highlightBlackAlpha", Ratio(1.001f))
        reject("dusk.font.system-default", Font(DuskFontToken.Named("unknown", "Roboto", FontFamily.Serif)))
        assertThrows(IllegalArgumentException::class.java) { Bezier(DuskBezierToken(1.1f, 0f, 0f, 1f)) }
        assertThrows(IllegalArgumentException::class.java) { Spring(DuskSpringToken(1f, Float.POSITIVE_INFINITY)) }
        assertThrows(IllegalArgumentException::class.java) { DuskFontToken.Named("system-default", "Roboto", FontFamily.Serif) }
        assertThrows(IllegalArgumentException::class.java) { DuskSkin("", DuskLightColorScheme, DuskDarkColorScheme) }
        assertThrows(IllegalArgumentException::class.java) { DuskSkin("Bad.Id", DuskLightColorScheme, DuskDarkColorScheme) }
        assertThrows(IllegalArgumentException::class.java) { DuskTextToken(androidx.compose.ui.unit.TextUnit.Unspecified, 10.sp) }
        assertThrows(IllegalArgumentException::class.java) { DuskTextToken.inherited("bodyLarge", TextStyle(fontFamily = FontFamily.Monospace), TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp)) }
        val first = DuskFontToken.Named("same", "First", FontFamily.Serif)
        val second = DuskFontToken.Named("same", "Second", FontFamily.Monospace)
        assertThrows(IllegalArgumentException::class.java) { DuskTypographyTokens(bodyLarge = DuskTextToken(14.sp, 20.sp, fontFamily = first), bodyMedium = DuskTextToken(14.sp, 20.sp, fontFamily = second)) }
        assertThrows(IllegalArgumentException::class.java) { DuskShapeTokens(large = (-1).dp) }
    }

    @Test fun snapshotCollectionsAreDeeplyFrozenAndInputOrderIsCanonical() {
        val original = DuskThemeExport.snapshot(DuskSkins.Neutral, false)
        val reversed = DuskThemeSnapshot(original.resolved, false, original.nodes.toList().reversed())
        assertEquals(DuskThemeExport.toJson(original), DuskThemeExport.toJson(reversed))
        assertEquals(DuskThemeExport.toTokensStudioJson(original), DuskThemeExport.toTokensStudioJson(reversed))
        val nodes = original.nodes as MutableMap<String, DuskDesignToken>
        assertThrows(UnsupportedOperationException::class.java) { nodes["dusk.shape.large"] = Dimension(1.dp) }
        val nested = (nodes.getValue("dusk.typography.bodyLarge") as Typography).text.inheritedFields as MutableList<String>
        assertThrows(UnsupportedOperationException::class.java) { nested.add("fontSize") }
        assertEquals(DuskThemeExport.toJson(reversed), DuskThemeExport.toJson(original))
    }

    @Test fun zeroAndMaximumDurationsAndBoundaryRatiosKeepUnitsAndValues() {
        val source = DuskThemeExport.snapshot(DuskSkins.Neutral, false)
        val replacements = mapOf(
            "dusk.motion.short" to Duration(0), "dusk.motion.long" to Duration(Int.MAX_VALUE),
            "dusk.glass.config.pressScale" to Ratio(1f), "dusk.glass.config.rimLightAlpha" to Ratio(-0f),
            "dusk.glass.config.rimDarkAlpha" to Ratio(1f),
        )
        val snapshot = DuskThemeSnapshot(source.resolved, false, (source.nodes + replacements).toList())
        val generic = JSONObject(DuskThemeExport.toJson(snapshot)).getJSONObject("tokens")
        val extension = JSONObject(DuskThemeExport.toTokensStudioJson(snapshot)).getJSONObject("dusk").getJSONObject("extension")
        val motion = extension.getJSONObject("motion")
        val glass = extension.getJSONObject("glass").getJSONObject("config")
        assertEquals("ms", generic.getJSONObject("dusk.motion.short").getJSONObject("value").getString("unit"))
        assertEquals(Int.MAX_VALUE, generic.getJSONObject("dusk.motion.long").getJSONObject("value").getInt("amount"))
        assertEquals("0ms", motion.getJSONObject("short").getString("value"))
        assertEquals("2147483647ms", motion.getJSONObject("long").getString("value"))
        assertEquals("1", glass.getJSONObject("pressScale").getString("value"))
        assertEquals("0", glass.getJSONObject("rimLightAlpha").getString("value"))
        assertEquals("1", glass.getJSONObject("rimDarkAlpha").getString("value"))
    }
}
