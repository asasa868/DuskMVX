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

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lzq.dusk.camera.analyzer.DuskFrame
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        var status by mutableStateOf(DuskScanStatus.NO_CAMERA)
        var torch by mutableStateOf(false)
        compose.setContent {
            DuskScanContent(status, {}, { status = DuskScanStatus.ERROR }, torch = torch, onTorch = { torch = it })
        }
        compose.onNodeWithText("没有可用相机").assertIsDisplayed()
        compose.onNodeWithText("重试").assertHasClickAction().performClick()
        compose.onNodeWithText("识别失败，请重试").assertIsDisplayed()
        compose.runOnIdle { status = DuskScanStatus.SCANNING }
        compose.onNodeWithText("打开手电筒").performClick()
        compose.onNodeWithText("关闭手电筒").assertHasClickAction()
        compose.onNodeWithText("从相册识别").assertHasClickAction()
    }
}
