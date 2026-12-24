/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 17:05
 * @version 2.8.0
 * @description 在标准模拟器验证窗口与无障碍布局
 *
 * 读取设备真实窗口，折叠形态只额外注入物理铰链，截图随设备报告输出。
 */
package com.lzq.dusk.compose.adaptive

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.lzq.dusk.compose.activity.DuskWindowWidthClass
import java.io.File
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.rules.TestRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DuskAdaptiveDeviceTest {
    @get:Rule(order = 0) val guard: TestRule = AdaptiveDeviceGuard()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private var page: ComponentActivity? = null

    @Before fun rememberPage() { page = compose.activity }

    @After fun finishPage() {
        page?.let { finishAdaptiveActivity(compose, it) }
    }

    @Test fun windowAndReadingOrder() {
        val args = InstrumentationRegistry.getArguments()
        val profile = args.getString("profile", "auto")
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val middle = device.displayWidth / 2f
        val fold = profile == "fold"
        var selected by mutableStateOf(false)
        lateinit var measured: DuskWindow
        var scale = 0f
        compose.setContent {
            val window = currentDuskWindow()
            val density = LocalDensity.current
            SideEffect { measured = window; scale = density.fontScale }
            val actual = if (fold) window.copy(hinges = listOf(
                DuskHinge(Rect(middle - 10f, 0f, middle + 10f, device.displayHeight.toFloat()), true),
            )) else window
            DuskListDetailScaffold(selected, Modifier.background(Color.White).safeDrawingPadding(), actual,
                list = {
                    DuskFontScaleLayout(Modifier.padding(12.dp)) { stacked ->
                        val text: @Composable () -> Unit = {
                            BasicText("阅读列表", Modifier.semantics { heading() })
                            BasicText("共三篇文章")
                        }
                        if (stacked) Column { text() } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { text() }
                    }
                },
                detail = { BasicText("文章详情", Modifier.padding(12.dp)) })
        }
        val title = compose.onNodeWithText("阅读列表").assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Heading))
            .fetchSemanticsNode().boundsInRoot
        val count = compose.onNodeWithText("共三篇文章").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertFalse(title.overlaps(count))
        when (profile) {
            "phone" -> assertEquals(DuskWindowWidthClass.COMPACT, measured.width)
            "fold" -> assertEquals(DuskWindowWidthClass.MEDIUM, measured.width)
            "tablet" -> assertEquals(DuskWindowWidthClass.EXPANDED, measured.width)
        }
        if (profile == "phone") {
            assertTrue(scale >= 1.9f)
            assertTrue(title.bottom <= count.top)
        }
        val detail = compose.onNodeWithText("文章详情")
        if (measured.width == DuskWindowWidthClass.EXPANDED || fold) {
            val bounds = detail.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(title.right <= bounds.left)
            if (fold) assertTrue(title.right <= middle - 10 && bounds.left >= middle + 10)
        } else {
            detail.assertDoesNotExist()
        }
        Log.i("DuskAdaptive", "$profile $measured 字号=$scale 标题=$title 数量=$count")
        args.getString("additionalTestOutputDir")?.let { path ->
            val dir = File(path).apply { mkdirs() }
            assertTrue(device.takeScreenshot(File(dir, "adaptive-$profile.png")))
        }
        compose.runOnIdle { selected = true }
        detail.assertIsDisplayed()
    }
}
