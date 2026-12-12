/*
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: 相机验证页
 *
 * 用 DuskCameraPreview 展示虚拟相机画面，覆盖前后摄、闪光、点击对焦、缩放夹取、
 * 拍照 / 录像落 MediaStore、权限拒绝映射与零 SDK 的帧分析 SPI。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.config.DuskFlashMode
import com.lzq.dusk.camera.config.DuskLens
import com.lzq.dusk.camera.preview.DuskCameraPreview
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import kotlinx.coroutines.launch

/** 相机状态的中文标签，供页面与设备用例复用。 */
fun DuskCameraState.label(): String = when (this) {
    DuskCameraState.Idle -> "IDLE"
    DuskCameraState.Starting -> "STARTING"
    is DuskCameraState.Ready -> "READY"
    is DuskCameraState.Recording -> "RECORDING"
    is DuskCameraState.Error -> "ERROR:" + error.name
}

/** 相机实验室：取景、拍摄、权限与帧分析验证的统一界面。 */
@Composable
fun CameraLabScreen(modifier: Modifier = Modifier) {
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var camera by remember { mutableStateOf<DuskCamera?>(null) }
    var lens by remember { mutableStateOf(DuskLens.BACK) }
    var flash by remember { mutableStateOf(DuskFlashMode.OFF) }
    var zoom by remember { mutableStateOf(1f) }
    var photo by remember { mutableStateOf<String?>(null) }
    var video by remember { mutableStateOf<String?>(null) }
    var frames by remember { mutableIntStateOf(0) }
    var analyzer by remember { mutableStateOf<DuskFrameAnalyzer?>(null) }
    LaunchedEffect(Unit) {
        val created = Dusk.camera().createCamera()
        camera = created
        created.start(owner, lens)
    }
    DisposableEffect(Unit) { onDispose { camera?.release() } }
    val state = camera?.state?.collectAsStateWithLifecycle()?.value ?: DuskCameraState.Idle
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("相机实验室", style = MaterialTheme.typography.headlineSmall)
        Text("状态：" + state.label(), Modifier.testTag(WanTestTags.CAMERA_STATE))
        camera?.let { DuskCameraPreview(it, Modifier.fillMaxWidth().height(220.dp).testTag(WanTestTags.CAMERA_PREVIEW)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button({
                val next = if (lens == DuskLens.BACK) DuskLens.FRONT else DuskLens.BACK
                lens = next
                camera?.setLens(next)
            }, Modifier.testTag(WanTestTags.CAMERA_SWITCH)) { Text(if (lens == DuskLens.BACK) "切前置" else "切后置") }
            Button({
                val next = when (flash) {
                    DuskFlashMode.OFF -> DuskFlashMode.AUTO
                    DuskFlashMode.AUTO -> DuskFlashMode.ON
                    DuskFlashMode.ON -> DuskFlashMode.OFF
                }
                flash = next
                camera?.setFlash(next)
            }, Modifier.testTag(WanTestTags.CAMERA_FLASH)) { Text("闪光：" + flash.name) }
            Button({
                zoom = if (zoom >= 2f) 1f else zoom + 1f
                camera?.setZoom(zoom)
            }, Modifier.testTag(WanTestTags.CAMERA_ZOOM)) { Text("缩放 ×" + zoom) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button({ camera?.focus(0.5f, 0.5f) }, Modifier.testTag(WanTestTags.CAMERA_FOCUS)) { Text("点击对焦") }
            Button({
                val target = camera ?: return@Button
                scope.launch { photo = runCatching { target.takePhoto().uri.toString() }.getOrNull() }
            }, Modifier.testTag(WanTestTags.CAMERA_PHOTO)) { Text("拍照") }
            Button({
                val target = camera ?: return@Button
                scope.launch {
                    runCatching {
                        target.startRecording()
                        kotlinx.coroutines.delay(2000L)
                        video = target.stopRecording().uri.toString()
                    }
                }
            }, Modifier.testTag(WanTestTags.CAMERA_RECORD)) { Text("录 2 秒") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button({
                val target = camera ?: return@Button
                scope.launch {
                    target.stop()
                    target.startWithPermission(
                        requester = object : PermissionRequester {
                            override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) =
                                onResult(permissions.associateWith { PermissionStatus.DENIED })
                        },
                        lifecycleOwner = owner,
                        lens = lens,
                    )
                }
            }, Modifier.testTag(WanTestTags.CAMERA_DENY)) { Text("模拟拒绝权限") }
            Button({
                val target = camera ?: return@Button
                if (analyzer == null) {
                    val created = DuskFrameAnalyzer { frames += 1 }
                    analyzer = created
                    target.setFrameAnalyzer(created)
                } else {
                    analyzer = null
                    target.setFrameAnalyzer(null)
                }
            }, Modifier.testTag(WanTestTags.CAMERA_ANALYZER)) { Text(if (analyzer == null) "启用帧分析" else "停用帧分析") }
        }
        Text("已分析帧：" + frames, Modifier.testTag(WanTestTags.CAMERA_FRAMES))
        Text("照片：" + (photo ?: "无"), Modifier.testTag(WanTestTags.CAMERA_PHOTO_URI), style = MaterialTheme.typography.bodySmall)
        Text("录像：" + (video ?: "无"), Modifier.testTag(WanTestTags.CAMERA_VIDEO_URI), style = MaterialTheme.typography.bodySmall)
    }
}
