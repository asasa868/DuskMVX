/**
 * @projectName com.example.duskmvx.wanandroid.ui.visual
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:47
 * @version 2.10.0
 * @description: 通用组件与阅读业务场景的截图门禁
 *
 * 固定系统版本、语言、密度、尺寸和时间。亮暗、镜像、大字号分别生成独立基线。
 */
package com.example.duskmvx.wanandroid.ui.visual

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.ui.component.action.*
import com.lzq.dusk.ui.component.feedback.*
import com.lzq.dusk.ui.component.list.*
import com.lzq.dusk.ui.component.media.*
import com.lzq.dusk.ui.component.picker.*
import com.lzq.dusk.ui.form.*
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.page.*
import com.example.duskmvx.wanandroid.ui.modules.ModuleScene
import com.example.duskmvx.wanandroid.ui.modules.moduleScenes
import java.io.File
import java.util.Locale
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w420dp-h900dp-normal-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuskVisualTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun light() = capture("light")
    @Test fun dark() = capture("dark")
    @Test fun rtl() = capture("rtl")
    @Test fun large() = capture("large")

    @Test
    fun scanAndPlayerUseEnglishInTheDefaultTestLocale() {
        var scene by mutableStateOf("scan")
        compose.setContent { MaterialTheme { Render(scene) } }
        compose.onNodeWithText("Camera permission is required. You can also choose an image from the gallery.").assertExists()
        compose.onNodeWithText("Allow camera access").assertExists()
        compose.onNodeWithText("Pick from gallery").assertExists()

        compose.runOnIdle { scene = "player" }
        for (label in listOf("Pause", "Mute", "Fullscreen", "Playback failed", "Retry", "Unmute")) {
            compose.onNodeWithText(label).assertExists()
        }
    }

    private fun capture(mode: String) {
        var scene by mutableStateOf("")
        val record = java.lang.Boolean.getBoolean("roborazzi.test.record")
        val folder = File(if (record) "build/outputs/dusk-screenshots" else "src/test/screenshots")
        // 原生文字栅格化在 Linux 与 Windows 上有少量色阶差异，逐图保留严格比对。
        val linux = System.getProperty("os.name") == "Linux"
        // 扫码和播放控件的基线使用简体中文，其他场景沿用原有语言和排版环境。
        val chinese = compose.activity.createConfigurationContext(
            Configuration().apply { setLocale(Locale.SIMPLIFIED_CHINESE) },
        ).resources
        compose.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (mode == "rtl") LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(1f, if (mode == "large") 1.6f else 1f),
                LocalDuskReducedMotion provides true,
            ) {
                DuskGlassTheme {
                    WanVisualTwilightTheme(Color(0xFF146C63), mode == "dark") {
                        Surface(Modifier.size(390.dp, 760.dp).testTag("frame")) {
                            key(scene) {
                                if (scene == "scan" || scene == "player") {
                                    CompositionLocalProvider(LocalResources provides chinese) { Render(scene) }
                                } else {
                                    Render(scene)
                                }
                            }
                        }
                    }
                }
            }
        }
        // 一次运行保留所有场景的差异图，任一比对失败仍使该配置失败。
        val failures = mutableListOf<AssertionError>()
        for (name in listOf("widget", "scan", "player", "gallery", "adaptive", "controls", "pickers", "media", "list", "detail", "form", "settings", "search", "login", "about") + moduleScenes) {
            compose.runOnIdle { scene = name }
            compose.waitForIdle()
            val shared = File(folder, "$name-$mode.png")
            val linuxImage = File(folder, "linux/${shared.name}")
            val target = if (linux && (record || linuxImage.isFile)) linuxImage else shared
            if (!record) check(target.isFile) { "缺少截图 $target" }
            try {
                compose.onNodeWithTag("frame").captureRoboImage(target.absolutePath)
            } catch (failure: AssertionError) {
                failures.add(failure)
            }
            check(target.length() > 0) { "截图为空 $target" }
        }
        if (failures.isNotEmpty()) {
            failures.drop(1).forEach { failures.first().addSuppressed(it) }
            throw failures.first()
        }
    }

    @Composable
    private fun Render(name: String) {
        val actions = listOf(DuskAction("Save") {}, DuskAction("Cancel") {})
        when (name) {
            in moduleScenes -> ModuleScene(name)
            "widget" -> WidgetScene()
            "scan" -> com.lzq.dusk.camera.scan.DuskScanContent(
                com.lzq.dusk.camera.scan.DuskScanStatus.PERMISSION, {}, {},
            )
            "player" -> PlayerScene()
            "adaptive" -> AdaptiveScene()
            "gallery" -> GalleryScene()
            "controls" -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DuskBanner("Your changes are saved")
                DuskStepper(listOf("Start", "Edit", "Finish"), 1, {})
                DuskRating(3, {}, { "$it stars" })
                DuskAccordion("Details", true, {}) { Text("Reading notes") }
                DuskTooltip("Help", "More information")
                DuskDropdownMenu("Options", actions)
                DuskBottomActionBar(actions)
            }
            "pickers" -> Column(Modifier.padding(16.dp)) {
                DuskDatePicker(LocalDate.of(2026, 12, 14), {}, "Day", "OK", "Cancel")
                DuskTimePicker(LocalTime.of(9, 30), {}, "Time", "OK", "Cancel")
                DuskCascadePicker(listOf(DuskChoice("1", "Books", listOf(DuskChoice("2", "History")))), listOf("1", "2"), {}, "Choose")
                DuskButton("Continue", {})
                DuskSkeleton()
            }
            "media" -> Column(Modifier.padding(16.dp)) {
                DuskUpload(null, "Upload", {}, {})
                DuskImageGrid((1..9).toList()) { index ->
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer)) { Text("$index") }
                }
            }
            "list" -> DuskListPageScaffold("Reading") {
                LazyColumn {
                    duskGroupedItems(listOf("One", "Two"), { it }, { "Today" }, { it }, { DuskSectionHeader(it) }) { title ->
                        DuskActionRow(if (title == "One") 0 else 1, 2, {}, "Up", "Down", "Archive", {}) { DuskListItem(title) }
                    }
                }
            }
            "form" -> DuskFormPageScaffold("New note", "Submit", {}) {
                val form = remember { DuskFormController().apply { register("name", "Draft") } }
                DuskFormField(form, "name", "Title")
            }
            "detail" -> DuskDetailPageScaffold("Details", bottomBar = { DuskBottomActionBar(actions) }) { Text("Chapter one") }
            "settings" -> DuskSettingsPageScaffold("Settings") { DuskListItem("Display", trailingText = "Auto") }
            "search" -> DuskSearchPageScaffold("Find", "note", {}, {}) { Text("Results") }
            "login" -> DuskLoginPageScaffold("Welcome", "Sign in", {}) { DuskTextField("", {}, label = "Name") }
            "about" -> DuskAboutPageScaffold("About", "Dusk", "2.6.0")
        }
    }
}

@Composable
private fun AdaptiveScene() {
    // region snippet:adaptive.page
    DuskListDetailPageScaffold(
        title = "Reading", showDetail = false,
        window = com.lzq.dusk.compose.adaptive.DuskWindow(
            com.lzq.dusk.compose.activity.DuskWindowWidthClass.COMPACT,
            com.lzq.dusk.compose.adaptive.DuskWindowHeightClass.MEDIUM,
            tabletop = true,
            hinges = listOf(com.lzq.dusk.compose.adaptive.DuskHinge(
                androidx.compose.ui.geometry.Rect(0f, 370f, 390f, 390f), false,
            )),
        ),
        list = { DuskListItem("First chapter") },
        detail = { Text("Chapter notes", Modifier.padding(16.dp)) },
    )
    // endregion snippet:adaptive.page
}
