/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:05
 * @version 2.3.0
 * @description: Compose 取景画面
 *
 * 用 `AndroidView` 包住 CameraX 的 `PreviewView`，把取景渲染细节留在包内；
 * 公开签名只出现 [DuskCamera] 与 Compose 类型，宿主界面不感知 CameraX。
 */
package com.lzq.dusk.camera.preview

import androidx.camera.view.PreviewView
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lzq.dusk.camera.DuskCamera

/**
 * 相机取景画面。
 *
 * 画面只负责把取景控件交给 [camera]，不负责启动或释放相机；
 * 离开组合时会通知相机解绑取景控件，宿主应在页面销毁前调用 [DuskCamera.release]。
 *
 * @param camera 目标相机。
 * @param modifier 画面修饰符，尺寸由调用方约束。
 */
@UiThread
@Composable
fun DuskCameraPreview(camera: DuskCamera, modifier: Modifier = Modifier) {
    val currentCamera by rememberUpdatedState(camera)
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    DisposableEffect(camera) {
        onDispose { previewView?.let { camera.detachPreview(it) } }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                previewView = this
                camera.attachPreview(this)
            }
        },
        update = { view ->
            previewView = view
            currentCamera.attachPreview(view)
        },
    )
}
