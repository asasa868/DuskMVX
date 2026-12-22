/**
 * @projectName io.github.asasa868.duskmvx.fixture.uicore
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 14:20
 * @version 2.10.0
 * @description: 非阅读 UI 核心消费夹具截图回归
 *
 * 固定系统版本、语言、密度、尺寸和时区，覆盖中性默认、显式玻璃、亮暗、嵌套关闭与 RTL 大字号。
 */
package io.github.asasa868.duskmvx.fixture.uicore

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiCoreVisualTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun neutralLight() = capture("neutral-light", UiCoreScene.SHOWCASE)

    @Test
    fun neutralDark() = capture("neutral-dark", UiCoreScene.SHOWCASE, dark = true)

    @Test
    fun glassLight() = capture("glass-light", UiCoreScene.SHOWCASE, glass = true)

    @Test
    fun glassDark() = capture("glass-dark", UiCoreScene.SHOWCASE, dark = true, glass = true)

    @Test
    fun glassNestedOff() = capture("glass-nested-off", UiCoreScene.GLASS_TOGGLE, glass = true)

    @Test
    fun glassRtlLarge() = capture(
        "glass-rtl-large",
        UiCoreScene.SETTINGS,
        dark = true,
        glass = true,
        rtl = true,
        largeText = true,
    )

    @Test
    fun formNeutralLight() = capture("form-neutral-light", UiCoreScene.FORM)

    @Test
    fun settingsNeutralDark() = capture("settings-neutral-dark", UiCoreScene.SETTINGS, dark = true)

    private fun capture(
        name: String,
        scene: UiCoreScene,
        dark: Boolean = false,
        glass: Boolean = false,
        rtl: Boolean = false,
        largeText: Boolean = false,
    ) {
        val record = java.lang.Boolean.getBoolean("roborazzi.test.record")
        val folder = File(if (record) "build/outputs/ui-core-screenshots" else "src/test/screenshots")
        val linux = System.getProperty("os.name") == "Linux"
        val shared = File(folder, "$name.png")
        val linuxImage = File(folder, "linux/$name.png")
        val target = if (linux && (record || linuxImage.isFile)) linuxImage else shared
        if (!record) {
            check(target.isFile) { "缺少截图基线 $target" }
        }
        compose.setContent {
            Box(Modifier.size(390.dp, 760.dp)) {
                UiCoreFixture(
                    scene = scene,
                    dark = dark,
                    glass = glass,
                    rtl = rtl,
                    largeText = largeText,
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("ui-core-frame").captureRoboImage(target.absolutePath)
        check(target.length() > 0L) { "截图为空 $target" }
    }
}
