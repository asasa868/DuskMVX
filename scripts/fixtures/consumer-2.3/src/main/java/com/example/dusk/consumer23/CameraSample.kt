/**
 * @projectName com.example.dusk.consumer23
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.3.0
 * @description: 相机能力示例
 *
 * 覆盖 2.3 新增的取景预览、前后摄与闪光控制、缩放与点击对焦、拍照录像写 MediaStore、
 * 权限拒绝状态映射及零 SDK 帧分析 SPI；公开 API 不暴露 CameraX 类型。
 */
package com.example.dusk.consumer23

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import com.lzq.dusk.Dusk
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.capture.DuskCameraException
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.capture.DuskCapturedPhoto
import com.lzq.dusk.camera.capture.DuskCapturedVideo
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.preview.DuskCameraPreview
import com.lzq.dusk.core.system.PermissionRequester
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// region snippet:camera.preview-screen
/** Compose 取景与控制：通过 PermissionRequester 请求相机权限并绑定生命周期。 */
@Composable
fun ConsumerCameraPanel(
    lifecycleOwner: LifecycleOwner,
    permissionRequester: PermissionRequester,
    modifier: Modifier = Modifier,
) {
    val camera = remember { Dusk.camera().createCamera() }
    val scope = rememberCoroutineScope()
    DisposableEffect(camera) {
        onDispose { camera.release() }
    }
    LaunchedEffect(camera, lifecycleOwner) {
        camera.startWithPermission(
            requester = permissionRequester,
            lifecycleOwner = lifecycleOwner,
            lens = DuskLens.BACK,
        )
    }
    val state by camera.state.collectAsState()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = describeCameraState(state))
        DuskCameraPreview(
            camera = camera,
            modifier = Modifier.fillMaxWidth().height(240.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { camera.setLens(DuskLens.FRONT) }) { Text("前置") }
            Button(onClick = { camera.setFlash(DuskFlashMode.AUTO) }) { Text("自动闪光") }
            Button(onClick = { camera.setZoom(1.5f) }) { Text("1.5x") }
            Button(onClick = { camera.focus(0.5f, 0.5f) }) { Text("中心对焦") }
            Button(onClick = { scope.launch { runCatching { camera.takePhoto() } } }) { Text("拍照") }
        }
    }
}
// endregion

// region snippet:camera.capture-photo-video
/** 拍照保存到 MediaStore（Pictures/Dusk）并返回可读 content:// URI，同时补齐缺失 Exif 方向。 */
suspend fun capturePhotoSafely(camera: DuskCamera): Result<DuskCapturedPhoto> = try {
    Result.success(camera.takePhoto())
} catch (error: DuskCameraException) {
    Result.failure(error)
}

/** 录像保存到 MediaStore（Movies/Dusk）；需要相机与录音权限，录制期间可观测已录时长。 */
suspend fun recordShortVideo(camera: DuskCamera, durationMs: Long): DuskCapturedVideo {
    camera.startRecording()
    delay(durationMs)
    return camera.stopRecording()
}

/** 相机状态与错误分类：权限不足直接进入 Error(PERMISSION_DENIED)，不弹窗不抛异常。 */
fun describeCameraState(state: DuskCameraState): String = when (state) {
    DuskCameraState.Idle -> "未启动"
    DuskCameraState.Starting -> "启动中"
    is DuskCameraState.Ready -> "就绪：${state.lens.name} ${state.zoomRatio}x 闪光=${state.flash.name}"
    is DuskCameraState.Recording -> "录像中：${state.elapsedMs}ms"
    is DuskCameraState.Error -> cameraErrorMessage(state.error)
}

/** 相机错误文案映射。 */
fun cameraErrorMessage(error: DuskCameraError): String = when (error) {
    DuskCameraError.PERMISSION_DENIED -> "缺少相机或录音权限"
    DuskCameraError.UNAVAILABLE -> "设备相机不可用或被占用"
    DuskCameraError.CAPTURE_FAILED -> "拍照保存失败"
    DuskCameraError.RECORDING_FAILED -> "录像失败"
    DuskCameraError.UNKNOWN -> "相机发生未知错误"
}
// endregion

// region snippet:camera.frame-analyzer
/**
 * 零 SDK 帧分析 SPI：回调运行在框架分析线程，接收紧密排列的 YUV_420_888 字节数组，
 * 宿主可在此接入 ML Kit 或 ZXing；传 null 立即停用并释放分析用例。
 */
fun bindFrameAnalyzer(
    camera: DuskCamera,
    onFrameSummary: (width: Int, height: Int, rotationDegrees: Int, byteCount: Int) -> Unit,
): DuskFrameAnalyzer {
    val analyzer = DuskFrameAnalyzer { frame ->
        onFrameSummary(frame.width, frame.height, frame.rotationDegrees, frame.data.size)
    }
    camera.setFrameAnalyzer(analyzer)
    return analyzer
}

/** 停用帧分析并释放分析用例。 */
fun clearFrameAnalyzer(camera: DuskCamera) {
    camera.setFrameAnalyzer(null)
}
// endregion
