/**
 * @projectName com.lzq.dusk.camera.scan
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 扫码页行为测试
 *
 * 混入空结果与重复帧，确认每轮仅交付一次。
 */
package com.lzq.dusk.camera.scan

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.R
import com.lzq.dusk.camera.analyzer.DuskFrame
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class DuskScanTest {
    @get:Rule val compose = createComposeRule()

    @Test fun singleDelivery() {
        val frame = DuskFrame(ByteArray(6), 35, 2, 2, 90)
        val values = mutableListOf<String>()
        var decoded = " "
        val analyzer = DuskScanAnalyzer({ decoded }) { values.add(it) }
        analyzer.analyze(frame)
        decoded = "书架"
        repeat(3) { analyzer.analyze(frame) }
        assertEquals(listOf("书架"), values)
    }

    @Test fun accessibleActions() {
        val context: Context = ApplicationProvider.getApplicationContext()
        var status by mutableStateOf(DuskScanStatus.NO_CAMERA)
        var torch by mutableStateOf(false)
        compose.setContent {
            DuskScanContent(status, {}, { status = DuskScanStatus.ERROR }, torch = torch, onTorch = { torch = it })
        }
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_no_camera_available)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.dusk_text_action_retry)).assertHasClickAction().performClick()
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_recognition_failed_please_try_again)).assertIsDisplayed()
        compose.runOnIdle { status = DuskScanStatus.SCANNING }
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_turn_flashlight)).performClick()
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_turn_flashlight_off)).assertHasClickAction()
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_pick_gallery)).assertHasClickAction()
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS")
    fun rendersEnglishStatusAndFormattedResult() {
        val context: Context = ApplicationProvider.getApplicationContext()
        var status by mutableStateOf(DuskScanStatus.RESULT)
        compose.setContent {
            DuskScanContent(status, {}, {}, result = "42")
        }

        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_recognition_result, "42"))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_again)).assertHasClickAction()
        compose.runOnIdle { status = DuskScanStatus.SCANNING }
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_place_qr_code_inside_frame))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.dusk_text_scan_pick_gallery)).assertHasClickAction()
    }
}
