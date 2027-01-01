/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 设备扫码用例
 *
 * 合成二维码亮度平面，通过示例解码器验证识别结果和权限分支。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.zxing.*
import com.google.zxing.qrcode.QRCodeWriter
import com.lzq.dusk.R as DuskR
import com.lzq.dusk.camera.scan.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ScanMediaDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun albumWithoutCamera() {
        val code = QRCodeWriter().encode("Dusk280", BarcodeFormat.QR_CODE, 256, 256)
        val frame = ByteArray(256 * 256) { if (code[it % 256, it / 256]) 0 else -1 }
        val decoded = readQr(PlanarYUVLuminanceSource(frame, 256, 256, 0, 0, 256, 256, false))
        assertEquals("Dusk280", decoded)
        var result by mutableStateOf<String?>(null)
        compose.setContent { DuskScanPage(false, { null }, result, { result = it }, {}, { result = decoded }) }
        val allow = verifiedDuskText(DuskR.string.dusk_text_scan_allow_camera_access, "允许使用相机", "Allow camera access")
        val gallery = verifiedDuskText(DuskR.string.dusk_text_scan_pick_gallery, "从相册识别", "Pick from gallery")
        val recognition = verifiedDuskText(
            DuskR.string.dusk_text_scan_recognition_result, "识别结果：%1\$s", "Recognition result: %1\$s",
        )
        val again = verifiedDuskText(DuskR.string.dusk_text_scan_again, "重新扫码", "Scan again")
        compose.onNodeWithText(allow).assertHasClickAction()
        compose.onNodeWithText(gallery).performClick()
        compose.onNodeWithText(recognition.format("Dusk280")).assertIsDisplayed()
        compose.onNodeWithText(again).performClick()
        compose.onNodeWithText(allow).assertIsDisplayed()
    }
}
