/**
 * @projectName com.lzq.dusk.camera.scan
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 16:40
 * @version 2.8.0
 * @description: 扫码取景和状态模板
 *
 * 解码器在分析线程同步读取帧，只有本轮第一个结果会回到主线程。
 */
package com.lzq.dusk.camera.scan

import android.content.pm.PackageManager
import androidx.annotation.UiThread
import androidx.annotation.WorkerThread
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lzq.dusk.R
import com.lzq.dusk.camera.DuskCamera
import com.lzq.dusk.camera.analyzer.DuskFrame
import com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer
import com.lzq.dusk.camera.capture.DuskCameraState
import com.lzq.dusk.camera.capture.DuskCameraError
import com.lzq.dusk.camera.preview.DuskCameraPreview
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch

/** 未找到条码返回空值，识别异常将切换至失败页。 */
fun interface DuskScanDecoder {
    fun decode(frame: DuskFrame): String?
}

/** 每次重新扫码创建新实例，防止连续相同帧重复跳转。 */
class DuskScanAnalyzer(private val decoder: DuskScanDecoder, private val onResult: (String) -> Unit) : DuskFrameAnalyzer {
    private val delivered = AtomicBoolean()
    @WorkerThread
    override fun analyze(frame: DuskFrame) {
        if (delivered.get()) return
        val result = decoder.decode(frame)?.takeIf { it.isNotBlank() } ?: return
        if (delivered.compareAndSet(false, true)) onResult(result)
    }
}

enum class DuskScanStatus { PERMISSION, STARTING, SCANNING, NO_CAMERA, ERROR, RESULT }

/** 宿主负责申请权限、相册选择和结果展示时长，重置结果即可重新开始。 */
@UiThread
@Composable
fun DuskScanPage(
    permissionGranted: Boolean,
    decoder: DuskScanDecoder,
    result: String?,
    onResult: (String?) -> Unit,
    requestPermission: () -> Unit,
    onAlbum: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var attempt by remember { mutableIntStateOf(0) }
    if (!result.isNullOrBlank() || !permissionGranted) {
        DuskScanContent(if (result.isNullOrBlank()) DuskScanStatus.PERMISSION else DuskScanStatus.RESULT,
            onAlbum, { if (result.isNullOrBlank()) requestPermission() else onResult(null) }, modifier, result)
        return
    }
    var failure by remember(attempt) { mutableStateOf<DuskScanStatus?>(null) }
    failure?.let {
        DuskScanContent(it, onAlbum, { if (it == DuskScanStatus.PERMISSION) requestPermission() else attempt++ }, modifier)
        return
    }
    val owner = LocalLifecycleOwner.current
    val app = LocalContext.current.applicationContext
    val latest by rememberUpdatedState(onResult)
    key(owner, attempt, decoder) {
        var torch by remember { mutableStateOf<Boolean?>(null) }
        val engine = remember { ScanCameraEngine(app, null) { torch = it } }
        val camera = remember {
            DuskCamera(engine) { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }
        }
        val scope = rememberCoroutineScope()
        DisposableEffect(camera) {
            camera.setFrameAnalyzer(DuskScanAnalyzer(decoder) { value -> scope.launch { latest(value) } })
            onDispose { camera.release() }
        }
        LaunchedEffect(camera) { camera.start(owner) }
        val state by camera.state.collectAsState()
        val status = when (val current = state) {
            is DuskCameraState.Ready -> DuskScanStatus.SCANNING
            is DuskCameraState.Error -> when {
                current.cause is NoScanCamera -> DuskScanStatus.NO_CAMERA
                current.error == DuskCameraError.PERMISSION_DENIED -> DuskScanStatus.PERMISSION
                else -> DuskScanStatus.ERROR
            }
            else -> DuskScanStatus.STARTING
        }
        // 相机错误时退出取景组合，立即解绑并停止分析，重试重新建立会话。
        if (state is DuskCameraState.Error) SideEffect { failure = status }
        DuskScanContent(status, onAlbum, { attempt++ },
            modifier, torch = torch, onTorch = engine::setTorch) {
            DuskCameraPreview(camera, Modifier.fillMaxSize())
        }
    }
}

/** 独立展示层可接入宿主自己的取景器和帧源。 */
@UiThread
@Composable
fun DuskScanContent(
    status: DuskScanStatus,
    onAlbum: () -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    result: String? = null,
    torch: Boolean? = null,
    onTorch: (Boolean) -> Unit = {},
    preview: @Composable () -> Unit = {},
) {
    val message = when (status) {
        DuskScanStatus.PERMISSION -> stringResource(R.string.dusk_text_scan_camera_permission_required_you_can_also_choose)
        DuskScanStatus.NO_CAMERA -> stringResource(R.string.dusk_text_scan_no_camera_available)
        DuskScanStatus.ERROR -> stringResource(R.string.dusk_text_scan_recognition_failed_please_try_again)
        DuskScanStatus.STARTING -> stringResource(R.string.dusk_text_scan_starting_camera)
        DuskScanStatus.SCANNING -> stringResource(R.string.dusk_text_scan_place_qr_code_inside_frame)
        DuskScanStatus.RESULT -> stringResource(R.string.dusk_text_scan_recognition_result, result.orEmpty())
    }
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (status == DuskScanStatus.SCANNING || status == DuskScanStatus.STARTING) {
            Box(Modifier.weight(1f).fillMaxWidth()) { preview() }
        }
        Text(message, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 5)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            val action = when (status) {
                DuskScanStatus.PERMISSION -> stringResource(R.string.dusk_text_scan_allow_camera_access)
                DuskScanStatus.RESULT -> stringResource(R.string.dusk_text_scan_again)
                DuskScanStatus.ERROR, DuskScanStatus.NO_CAMERA -> stringResource(R.string.dusk_text_action_retry)
                else -> null
            }
            if (action != null) Button(onAction) { Text(action) }
            if (torch != null && status == DuskScanStatus.SCANNING) {
                TextButton({ onTorch(!torch) }) {
                    Text(if (torch) stringResource(R.string.dusk_text_scan_turn_flashlight_off) else stringResource(R.string.dusk_text_scan_turn_flashlight))
                }
            }
            TextButton(onAlbum) { Text(stringResource(R.string.dusk_text_scan_pick_gallery)) }
        }
    }
}
