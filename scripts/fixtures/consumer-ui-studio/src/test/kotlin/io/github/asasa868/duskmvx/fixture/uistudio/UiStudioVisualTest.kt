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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.lzq.dusk.ui.preview.DuskThemePreviewConfig
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiStudioVisualTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun neutralLight() = capture("preview-neutral-light", DuskSkins.Neutral, DuskThemePreviewConfig())
    @Test fun neutralDark() = capture("preview-neutral-dark", DuskSkins.Neutral, DuskThemePreviewConfig(dark = true))
    @Test fun customLight() = capture("preview-custom-light", StudioSkinFixture.Compact, DuskThemePreviewConfig())
    @Test fun customDark() = capture("preview-custom-dark", StudioSkinFixture.Compact, DuskThemePreviewConfig(dark = true))
    @Test fun customGlassLight() = capture("preview-custom-glass-light", StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = true))
    @Test fun customGlassDark() = capture("preview-custom-glass-dark", StudioSkinFixture.Compact, DuskThemePreviewConfig(dark = true, glassEnabled = true))
    @Test fun customNestedOff() = capture("preview-custom-nested-off", StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = true), nestedOff = true)
    @Test fun customRtlLarge() = capture("preview-custom-rtl-large", StudioSkinFixture.Compact, DuskThemePreviewConfig(dark = true, glassEnabled = true, rtl = true, fontScale = 1.6f))
    @Test fun customDensityCompact() = capture("preview-custom-density-compact", StudioSkinFixture.Compact, DuskThemePreviewConfig())
    @Test fun customDensityRegular() = capture("preview-custom-density-regular", StudioSkinFixture.Spacious, DuskThemePreviewConfig())
    @Test fun customMotionEnabled() = capture("preview-custom-motion-enabled", StudioSkinFixture.Compact, DuskThemePreviewConfig(reducedMotion = false), motion = true)
    @Test fun customMotionReduced() = capture("preview-custom-motion-reduced", StudioSkinFixture.Compact, DuskThemePreviewConfig(reducedMotion = true), motion = true)
    @Test fun customGlassEffectsOff() = capture("preview-custom-glass-effects-off", StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = true), reason = "effects-off")
    @Test fun customGlassNoBackdrop() = capture("preview-custom-glass-no-backdrop", StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = true), reason = "no-backdrop", backdrop = false)
    @Test fun customGlassScrolling() = capture("preview-custom-glass-scrolling", StudioSkinFixture.Compact, DuskThemePreviewConfig(glassEnabled = true), reason = "scrolling", scrolling = true)
    @Test fun customGlassHighContrast() = capture("preview-custom-glass-high-contrast", StudioSkinFixture.Compact, DuskThemePreviewConfig(highContrast = true, glassEnabled = true), reason = "high-contrast")
    private fun capture(name: String, skin: DuskSkin, config: DuskThemePreviewConfig, nestedOff: Boolean = false,
        motion: Boolean = false, reason: String = "static-preview", backdrop: Boolean = true, scrolling: Boolean = false) {
        check(System.getProperty("os.name")?.startsWith("Windows") == true) { "严格视觉基准仅接受 Windows" }
        val record = java.lang.Boolean.getBoolean("roborazzi.test.record")
        val target = File(if (record) "build/outputs/ui-studio-screenshots/$name.png" else "src/test/screenshots/$name.png")
        if (!record) check(target.isFile) { "缺少截图基线：$target" }
        val state = StudioFixtureState()
        // 基线中的玻璃预览提示使用简体中文，保留宿主语言、字体和排版方向。
        val chinese = compose.activity.createConfigurationContext(
            Configuration().apply { setLocale(Locale.SIMPLIFIED_CHINESE) },
        ).resources
        compose.setContent {
            CompositionLocalProvider(LocalResources provides chinese) {
                Box(Modifier.size(390.dp, 760.dp)) { UiStudioFixture(skin, config, state, nestedOff, scrolling) }
            }
        }
        compose.waitForIdle()
        if (motion) {
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag("studio-switch").performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(64)
            compose.waitForIdle()
            assertTrue(state.checked)
        }
        val policy = DuskGlassPolicy(effectsEnabled = false, scrolling = scrolling, highContrast = config.highContrast)
        val usesBackdrop = duskGlassUsesBackdrop(34, true, backdrop, config.reducedMotion, policy)
        assertFalse(usesBackdrop)
        compose.onNodeWithTag("ui-studio-frame").captureRoboImage(target.absolutePath)
        check(target.length() > 0L)
        val bitmap = compose.onNodeWithTag("ui-studio-frame").captureToImage()
        assertEquals(390, bitmap.width); assertEquals(760, bitmap.height)
        if (motion) {
            fun switchPixels(): List<Long> {
                val pixels = compose.onNodeWithTag("studio-switch").captureToImage().toPixelMap()
                return buildList { for (y in 0 until pixels.height) for (x in 0 until pixels.width) add(pixels[x, y].value.toLong()) }
            }
            val atFrame = switchPixels()
            compose.mainClock.advanceTimeBy(2000)
            val settled = switchPixels()
            if (config.reducedMotion) assertEquals("减少动效必须在首帧立即落定", atFrame, settled)
            else assertNotEquals("自定义弹簧在指定帧后仍应继续运动", atFrame, settled)
        }
        val report = JSONObject().put("name", name).put("test", "UiStudioVisualTest." + Throwable().stackTrace.first { it.className.endsWith("UiStudioVisualTest") && !it.methodName.startsWith("capture") }.methodName)
            .put("mode", if (record) "record" else "verify").put("platform", "Windows").put("api", 34).put("locale", "en-US").put("timezone", "UTC")
            .put("width", 390).put("height", 760).put("skinId", skin.id).put("dark", config.dark).put("highContrast", config.highContrast)
            .put("reducedMotion", config.reducedMotion).put("glassEnabled", config.glassEnabled).put("nestedOff", nestedOff)
            .put("effectsEnabled", false).put("scrolling", scrolling).put("hasBackdrop", backdrop).put("usesBackdrop", usesBackdrop)
            .put("reason", reason).put("samplingReason", "preview-forces-effects-off").put("motionFrameMillis", if (motion) 80 else 0)
            .put("baseline", "src/test/screenshots/$name.png").put("actualDirectory", "build/test-results/roborazzi")
            .put("result", "passed").put("baselineSha256", MessageDigest.getInstance("SHA-256").digest(target.readBytes()).joinToString("") { "%02x".format(it) })
        File("build/reports/ui-studio-visual/$name.json").apply { parentFile!!.mkdirs(); writeText(report.toString(2) + "\n") }
    }
}

