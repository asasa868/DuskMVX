@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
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
import com.lzq.dusk.compose.activity.rememberPermissionRequester
import com.lzq.dusk.core.system.PermissionRequester
import com.lzq.dusk.core.system.PermissionStatus
import com.lzq.dusk.core.system.requestAwait
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.token.DuskDensity
import kotlinx.coroutines.CancellationException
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
    val permissionRequester = rememberPermissionRequester()
    var camera by remember { mutableStateOf<DuskCamera?>(null) }
    var lens by remember { mutableStateOf(DuskLens.BACK) }
    var flash by remember { mutableStateOf(DuskFlashMode.OFF) }
    var zoom by remember { mutableStateOf(1f) }
    var photo by remember { mutableStateOf<String?>(null) }
    var video by remember { mutableStateOf<String?>(null) }
    var frames by remember { mutableIntStateOf(0) }
    var analyzer by remember { mutableStateOf<DuskFrameAnalyzer?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(owner, permissionRequester) {
        val created = Dusk.camera().createCamera()
        camera = created
        created.startWithPermission(permissionRequester, owner, lens)
        permissionMessage = if (created.state.value is DuskCameraState.Error) {
            "相机权限未获准，可重试授权后启动预览。"
        } else null
    }
    DisposableEffect(camera) {
        val ownedCamera = camera
        onDispose { ownedCamera?.release() }
    }
    val state = camera?.state?.collectAsStateWithLifecycle()?.value ?: DuskCameraState.Idle
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DuskDensity.page), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        WanPageHeading("相机实验室", "留住眼前的灵感，探索取景与拍摄。")
        Text("状态：" + state.label(), Modifier.testTag(WanTestTags.CAMERA_STATE))
        permissionMessage?.let { message ->
            Text(message, Modifier.testTag("camera-permission-message"))
            if (state is DuskCameraState.Error) {
                DuskButton("重试相机授权", {
                    val target = camera ?: return@DuskButton
                    scope.launch {
                        target.startWithPermission(permissionRequester, owner, lens)
                        permissionMessage = if (target.state.value is DuskCameraState.Error) "相机权限未获准，可重试授权后启动预览。" else null
                    }
                }, Modifier.testTag("camera-permission-retry"))
            }
        }
        camera?.let { DuskCameraPreview(it, Modifier.fillMaxWidth().aspectRatio(16f/10f).clip(MaterialTheme.shapes.large).testTag(WanTestTags.CAMERA_PREVIEW)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuskButton(if (lens == DuskLens.BACK) "切前置" else "切后置", {
                val next = if (lens == DuskLens.BACK) DuskLens.FRONT else DuskLens.BACK
                lens = next
                camera?.setLens(next)
            }, Modifier.testTag(WanTestTags.CAMERA_SWITCH))
            DuskButton("闪光：" + flash.name, {
                val next = when (flash) {
                    DuskFlashMode.OFF -> DuskFlashMode.AUTO
                    DuskFlashMode.AUTO -> DuskFlashMode.ON
                    DuskFlashMode.ON -> DuskFlashMode.OFF
                }
                flash = next
                camera?.setFlash(next)
            }, Modifier.testTag(WanTestTags.CAMERA_FLASH))
            DuskButton("缩放 ×" + zoom, {
                zoom = if (zoom >= 2f) 1f else zoom + 1f
                camera?.setZoom(zoom)
            }, Modifier.testTag(WanTestTags.CAMERA_ZOOM))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuskButton("点击对焦", { camera?.focus(0.5f, 0.5f) }, Modifier.testTag(WanTestTags.CAMERA_FOCUS))
            DuskButton("拍照", {
                val target = camera ?: return@DuskButton
                scope.launch { photo = runCatching { target.takePhoto().uri.toString() }.getOrNull() }
            }, Modifier.testTag(WanTestTags.CAMERA_PHOTO))
            DuskButton("录 2 秒", {
                val target = camera ?: return@DuskButton
                scope.launch {
                    if (target.state.value !is DuskCameraState.Ready) {
                        target.startWithPermission(permissionRequester, owner, lens)
                        if (target.state.value !is DuskCameraState.Ready) {
                            permissionMessage = "相机权限未获准，暂不能录像。"
                            return@launch
                        }
                    }
                    val audio = permissionRequester.requestAwait(listOf(Manifest.permission.RECORD_AUDIO))
                    if (audio[Manifest.permission.RECORD_AUDIO] != PermissionStatus.GRANTED) {
                        permissionMessage = "录音权限未获准，录像无法录制声音；可再次点击重试。"
                        return@launch
                    }
                    permissionMessage = null
                    runCatching {
                        target.startRecording()
                        kotlinx.coroutines.delay(2000L)
                        video = target.stopRecording().uri.toString()
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        permissionMessage = "录像未能完成，请确认相机仍处于可用状态后重试。"
                    }
                }
            }, Modifier.testTag(WanTestTags.CAMERA_RECORD))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DuskButton("模拟拒绝权限", {
                val target = camera ?: return@DuskButton
                scope.launch {
                    target.stop()
                    permissionMessage = null
                    target.startWithPermission(
                        requester = object : PermissionRequester {
                            override fun request(permissions: List<String>, onResult: (Map<String, PermissionStatus>) -> Unit) =
                                onResult(permissions.associateWith { PermissionStatus.DENIED })
                        },
                        lifecycleOwner = owner,
                        lens = lens,
                    )
                    permissionMessage = "已模拟拒绝相机权限，可点击重试授权。"
                }
            }, Modifier.testTag(WanTestTags.CAMERA_DENY))
            DuskButton(if (analyzer == null) "启用帧分析" else "停用帧分析", {
                val target = camera ?: return@DuskButton
                if (analyzer == null) {
                    val created = DuskFrameAnalyzer { frames += 1 }
                    analyzer = created
                    target.setFrameAnalyzer(created)
                } else {
                    analyzer = null
                    target.setFrameAnalyzer(null)
                }
            }, Modifier.testTag(WanTestTags.CAMERA_ANALYZER))
        }
        Text("已分析帧：" + frames, Modifier.testTag(WanTestTags.CAMERA_FRAMES))
        Text("照片：" + (photo ?: "无"), Modifier.testTag(WanTestTags.CAMERA_PHOTO_URI), style = MaterialTheme.typography.bodySmall)
        Text("录像：" + (video ?: "无"), Modifier.testTag(WanTestTags.CAMERA_VIDEO_URI), style = MaterialTheme.typography.bodySmall)
    }
}
