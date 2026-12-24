/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:45
 * @version 2.11.0
 * @description: 取景画面生命周期测试
 *
 * 验证 DuskCameraPreview 离开组合时会通知相机解绑取景控件，
 * 避免相机长寿时继续持有旧 PreviewView 与 Activity 引用；
 * 首次组合与后续重组不会让相机内核重复设置取景 SurfaceProvider。
 */
package com.lzq.dusk.camera.preview

import androidx.camera.core.Preview
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.FakeDuskCameraEngine
import com.lzq.dusk.camera.capture.CameraXDuskCameraEngine
import com.lzq.dusk.camera.capture.PreviewNotifications
import com.lzq.dusk.camera.capture.boundPreview
import com.lzq.dusk.camera.capture.observe
import com.lzq.dusk.camera.config.DuskCameraOptions
import com.lzq.dusk.camera.config.DuskVideoQuality
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskCameraPreviewTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun leavingCompositionDetachesPreviewFromCamera() {
        val engine = FakeDuskCameraEngine()
        val camera = DuskCamera(engine) { false }
        var visible by mutableStateOf(true)

        compose.setContent {
            if (visible) {
                DuskCameraPreview(camera, Modifier.size(120.dp))
            }
        }
        compose.waitForIdle()

        assertTrue("挂载取景组件必须把 PreviewView 交给相机", engine.attachedPreviews.isNotEmpty())
        val view = engine.attachedPreviews.last()

        compose.runOnIdle { visible = false }
        compose.waitForIdle()

        assertTrue(
            "取景组件离开组合必须通知相机解绑取景控件",
            engine.detachedPreviews.any { it === view },
        )
    }

    @Test
    fun firstCompositionAndRecompositionHandPreviewOverOnlyOnce() {
        val engine = CameraXDuskCameraEngine(
            context = ApplicationProvider.getApplicationContext(),
            options = DuskCameraOptions(
                photoQuality = 95,
                videoQuality = DuskVideoQuality.HD,
                analyzerExecutor = Executor { it.run() },
            ),
        )
        // 相机已绑定、取景控件尚未交给内核：这是示例里“先启动再挂取景画面”的顺序。
        val notifications = PreviewNotifications()
        val previewUseCase = Preview.Builder().build()
        previewUseCase.observe(notifications)
        engine.boundPreview = previewUseCase
        val camera = DuskCamera(engine) { false }
        var size by mutableStateOf(120.dp)

        compose.setContent { DuskCameraPreview(camera, Modifier.size(size)) }
        compose.waitForIdle()
        compose.runOnIdle { size = 160.dp }
        compose.waitForIdle()

        assertEquals("首次组合与后续重组都只能设置一次 SurfaceProvider", 1, notifications.active)
    }
}
