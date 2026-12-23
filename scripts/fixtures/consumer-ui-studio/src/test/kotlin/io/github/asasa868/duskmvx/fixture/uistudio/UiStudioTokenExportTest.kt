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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskThemeExport
import com.lzq.dusk.ui.token.*
import java.io.File
import java.security.MessageDigest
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
class UiStudioTokenExportTest {
    private fun resource(name: String) = requireNotNull(javaClass.classLoader!!.getResourceAsStream(name)).bufferedReader().readText()
    @Test fun fullIndependentGoldensMatchEveryPathAndProduceEvidence() {
        val snapshot = DuskThemeExport.snapshot(StudioSkinFixture.Compact, false)
        val generic = DuskThemeExport.toJson(snapshot); val native = DuskThemeExport.toTokensStudioJson(snapshot)
        val expected = genericDocument(resource("skin-generic.json")); val ids = expected["tokens"].objectValue().keys
        assertEquals(expected, genericDocument(generic, ids))
        assertEquals(nativeDocument(resource("skin-tokens-studio.json")), nativeDocument(native))
        assertEquals(158, ids.size)
        val folder = File("build/outputs/ui-studio-tokens").apply { mkdirs() }
        File(folder, "skin-generic.json").writeText(generic); File(folder, "skin-tokens-studio.json").writeText(native)
        fun sha(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        val report = JSONObject().put("schemaVersion", 1).put("skinId", snapshot.skinId).put("mode", "light").put("independentGolden", true)
            .put("genericFormat", "dusk.design-tokens-v1").put("nativeFormat", "tokens-studio-legacy")
            .put("genericPaths", org.json.JSONArray(ids.sorted())).put("nativePaths", org.json.JSONArray(nativeDocument(native).keys.sorted()))
            .put("genericSha256", sha(generic)).put("nativeSha256", sha(native)).put("result", "passed")
        File("build/reports/consumer-ui-studio-token-export.json").apply { parentFile!!.mkdirs(); writeText(report.toString(2) + "\n") }
    }
    @Test fun bothSkinsBothModesRetainEveryCategoryAndRuntimeValue() {
        for (skin in listOf(StudioSkinFixture.Compact, StudioSkinFixture.Spacious)) for (dark in listOf(false, true)) {
            val snapshot = DuskThemeExport.snapshot(skin, dark)
            val document = genericDocument(DuskThemeExport.toJson(snapshot)); val nodes = document["tokens"].objectValue()
            assertEquals(skin.id, document["skinId"]); assertEquals(if (dark) "dark" else "light", document["mode"])
            assertEquals(48, nodes.keys.count { it.startsWith("dusk.color.") }); assertEquals(30, nodes.keys.count { it.startsWith("dusk.typography.") })
            assertEquals(158, nativeDocument(DuskThemeExport.toTokensStudioJson(snapshot)).size)
            assertEquals(skin.tokens.shapes.large.value.toDouble(), (nodes.getValue("dusk.shape.large").objectValue()["value"].objectValue()["amount"] as Number).toDouble(), 0.000001)
            assertEquals(skin.tokens.motion.mediumMillis, (nodes.getValue("dusk.motion.medium").objectValue()["value"].objectValue()["amount"] as Number).toInt())
        }
        assertNotEquals(DuskThemeExport.toJson(DuskThemeExport.snapshot(StudioSkinFixture.Compact, false)), DuskThemeExport.toJson(DuskThemeExport.snapshot(StudioSkinFixture.Compact, true)))
    }
    @Test fun repeatLocaleAndTimeZoneKeepIdenticalCanonicalBytes() {
        val snapshot = DuskThemeExport.snapshot(StudioSkinFixture.Compact, false)
        val first = listOf(DuskThemeExport.toJson(snapshot), DuskThemeExport.toTokensStudioJson(snapshot))
        val locale = Locale.getDefault(); val zone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE); TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"))
            assertEquals(first, listOf(DuskThemeExport.toJson(snapshot), DuskThemeExport.toTokensStudioJson(snapshot)))
            first.forEach { assertTrue(it.endsWith("\n") && !it.endsWith("\n\n") && !it.contains('\r')) }
        } finally { Locale.setDefault(locale); TimeZone.setDefault(zone) }
    }
    @Test fun parsersRejectWrongVersionDuplicateMissingUnknownAndInvalidReferences() {
        val text = resource("skin-generic.json"); val ids = genericDocument(text)["tokens"].objectValue().keys
        val corrupt = listOf(text.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"), text.replace("dusk.design-tokens", "unknown"),
            text.replace("\"tokens\": {", "\"tokens\": {\"dusk.color.primary\": {},"),
            text.replace("\"fontFamily\": \"studio-sans\"", "\"fontFamily\": \"missing\""),
            text.replace("\"amount\": 24", "\"amount\": NaN"), text.replace("dusk.shape.large", "dusk.shape.unknown"))
        corrupt.forEach { invalid -> assertThrows(IllegalArgumentException::class.java) { genericDocument(invalid, ids) } }
        assertThrows(IllegalArgumentException::class.java) { nativeDocument(text) }
        assertThrows(IllegalArgumentException::class.java) { genericDocument(resource("skin-tokens-studio.json")) }
    }
    @Test fun zerosAlphaEscapingAndFractionalPrecisionStayExplicit() {
        val family = "中文;族=\"演示\"\n\\family"; val font = DuskFontToken.Named("escaped", family, FontFamily.Serif)
        val skin = DuskSkin("edge", StudioSkinFixture.Light.copy(scrim = Color(0x80804020)), StudioSkinFixture.Dark,
            StudioSkinFixture.Compact.tokens.copy(typography = StudioSkinFixture.Compact.tokens.typography.copy(bodyLarge = DuskTextToken(17.sp, 23.sp, 575, (-0.625).sp, font)),
                motion = StudioSkinFixture.Compact.tokens.motion.copy(press = DuskSpringToken(0.71234567f, 456.25f))))
        val snapshot = DuskThemeExport.snapshot(skin, false); val text = DuskThemeExport.toJson(snapshot)
        val nodes = genericDocument(text)["tokens"].objectValue()
        assertEquals("#80402080", nodes.getValue("dusk.color.scrim").objectValue()["value"])
        assertEquals(family, nodes.getValue("dusk.font.escaped").objectValue()["value"].objectValue()["designFamily"])
        assertTrue(text.contains("0.712346")); assertFalse(text.contains(FontFamily.Serif.toString()))
        val native = nativeDocument(DuskThemeExport.toTokensStudioJson(snapshot))
        assertEquals("-0.625px", native.getValue("dusk.typography.bodyLarge").objectValue()["value"].objectValue()["letterSpacing"])
        assertEquals("0ms", native.getValue("dusk.extension.motion.short").objectValue()["value"])
        assertEquals("0px", native.getValue("dusk.spacing.none").objectValue()["value"])
    }
    @Test fun invalidPublicInputsFailExplicitly() {
        assertThrows(IllegalArgumentException::class.java) { DuskSkin("Bad.Id", StudioSkinFixture.Light, StudioSkinFixture.Dark) }
        assertThrows(IllegalArgumentException::class.java) { DuskShapeTokens(large = (-1).dp) }
        assertThrows(IllegalArgumentException::class.java) { DuskSpacingTokens(md = Float.NaN.dp) }
        assertThrows(IllegalArgumentException::class.java) { DuskSpringToken(1f, Float.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { DuskBezierToken(-0.1f, 0f, 1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { DuskThemeExport.snapshot(StudioSkinFixture.Compact, false, highContrast = true, dynamicColor = true, dynamicColorScheme = StudioSkinFixture.Light.copy(onSurface = Color.Unspecified)) }
    }
}
