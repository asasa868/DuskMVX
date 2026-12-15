/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 相册与取景识别
 *
 * 识别仅展示文本，链接须由用户核实后处理。
 */
package com.example.duskmvx.wanandroid

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.lzq.dusk.camera.scan.*
import com.lzq.dusk.media.image.DuskImageRequest
import kotlinx.coroutines.*

internal fun readQr(source: LuminanceSource): String? = try {
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
} catch (_: ReaderException) {
    null
}

private fun readAlbum(bitmap: Bitmap): String? {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return readQr(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))
}

@Composable
internal fun ScanDemo() {
    val app = LocalContext.current.applicationContext
    val permission = Manifest.permission.CAMERA
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED) }
    var text by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try {
                val bitmap = coilGalleryLoader(app).load(DuskImageRequest(uri.toString(), 1600, 1600))
                text = withContext(Dispatchers.Default) { readAlbum(bitmap) } ?: "图片中未找到二维码"
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                text = "无法读取图片"
            } finally {
                reading = false
            }
        }
    }
    val decoder = remember { DuskScanDecoder { frame ->
        readQr(PlanarYUVLuminanceSource(frame.data, frame.width, frame.height, 0, 0, frame.width, frame.height, false))
    } }
    if (reading) androidx.compose.material3.Text("正在识别图片")
    else DuskScanPage(allowed, decoder, text, { text = it }, { request.launch(permission) }, { album.launch("image/*") })
}
