# DuskMVX 2.3 媒体播放与相机能力

> **适用版本**：2.3（`2.3.2`，已发布）。当前公开稳定坐标为 `com.github.asasa868:DuskMVX:2.3.2`，命名空间 `com.lzq.dusk`。升级与包重排对照见[从 2.2 升级到 2.3](dusk-2.3-upgrade-from-2.2.zh-CN.md)与[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)。
>
> 本文所有 Kotlin 代码块都同源绑定到可编译的[外部消费夹具](../scripts/fixtures/consumer-2.3/)，由 `python3 scripts/doc_snippets.py --check` 在持续集成中校验；手动修改文档代码块会直接失败。

## 1. 媒体播放（`com.lzq.dusk.media`）

`com.lzq.dusk.media` 基于 Jetpack Media3 封装不可变状态机播放器、边播边缓、音频焦点、后台媒体会话与 Compose 播放画面。**公开 API 不暴露 `ExoPlayer` / `Player` 或 Media3 异常类型**（仅后台基类 `DuskMediaSessionService` 继承 `MediaSessionService`），能力包严格与 `camera` 隔离、互不依赖。

### 1.1 插件装配与配置冻结

`MediaPlugin`（`BuiltInPluginIds.MEDIA = "dusk.media"`）已加入默认内置插件集合，阶段为 `InitStage.STARTUP`。安装期只校验并冻结配置，**不创建 `ExoPlayer`、不初始化 `SimpleCache`、不注册广播接收器**；不需要媒体能力时可显式 `disable(BuiltInPluginIds.MEDIA)`。

<!-- snippet:begin id=media.plugin-config source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/Consumer23Application.kt -->
```kotlin
install(MediaPlugin) {
    // 默认缓存目录为 cacheDir/dusk-media、256 MB、复用网络插件 OkHttpClient；此处按需收窄容量。
    cacheBytes = 128L * 1024L * 1024L
    handleAudioFocus = true
    pauseOnHeadsetUnplug = true
    pauseOnBackground = true
}
```
<!-- snippet:end id=media.plugin-config -->

| 配置项 (`DuskMediaConfig`) | 默认值 | 说明 |
| --- | --- | --- |
| `cacheDir` | `application.cacheDir/dusk-media` | 边播边缓目录 |
| `cacheBytes` | `256 MB` (`256L * 1024 * 1024`) | `SimpleCache` 上限，必须大于 0 |
| `okHttpClient` | `null`（复用 `DuskNetworkRuntime` 单例） | 指定时覆盖默认客户端，否则复用宿主网络插件配置 |
| `handleAudioFocus` | `true` | `play()` 时申请音频焦点，失焦自动暂停，`pause()`/`stop()` 时放弃 |
| `pauseOnHeadsetUnplug` | `true` | 监听 `ACTION_AUDIO_BECOMING_NOISY`，拔耳机或断开蓝牙自动暂停 |
| `pauseOnBackground` | `true` | 监听 `ProcessLifecycleOwner` 前后台切换，退后台暂停、回前台恢复 |

> 说明：`ACTION_AUDIO_BECOMING_NOISY` 为 Android 系统受保护广播，非 root 设备与标准 CI 模拟器均无法由测试进程自发该广播；拔耳机或断开蓝牙自动暂停逻辑由 `:dusk` 模块的 Robolectric 单元测试 `DuskAudioFocusControllerTest.becomingNoisyBroadcastInterruptsPlayback` 覆盖，示例应用设备回归不再保留必跳过的自发广播用例，以保证各模拟器测试套件零跳过。

### 1.2 播放器状态机、控制与释放

通过 `Dusk.media().createPlayer()` 创建 `DuskPlayer`。每个实例独占播放内核，可反复调用 `prepare(item)` 切换 MP4、HLS（`.m3u8`）或 DASH（`.mpd`）；调用 `release()` 后实例不可再复用（再次调用任意控制方法会抛出 `IllegalStateException`）。

- `snapshot: StateFlow<DuskPlaybackSnapshot>` 持续发布不可变状态：`state`（`Idle` / `Buffering` / `Ready` / `Ended` / `Error`）、`isPlaying`、`positionMs`、`durationMs`、`bufferedMs`、`speed`。
- `setSpeed(speed)` 将非有限值回退到 `1.0f`，其余夹取到 `0.5f..3.0f`；`seekTo(positionMs)` 自动夹取到 `0..durationMs`。
- 进入 `DuskPlaybackState.Error` 后，内核后续的 `IDLE` / `BUFFERING` 回调不会覆盖错误态，直到下一次 `prepare` 或 `stop`。
- 开启 `pauseOnBackground` 时：播放中或缓冲中（尚未出声）退后台都会暂停，回前台仅在仍有播放意图时恢复；后台期间显式调用 `play()` / `pause()` / `stop()` 会覆盖后台暂停状态，回前台后不会被再次改写。

<!-- snippet:begin id=media.player-control source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/MediaSample.kt -->
```kotlin
/** 创建播放器并装载带认证请求头的媒体；支持 MP4、HLS（.m3u8）与 DASH（.mpd）。 */
fun prepareAuthorizedPlayer(url: String, token: String): DuskPlayer {
    val player = Dusk.media().createPlayer()
    val item = DuskMediaItem(
        uri = url,
        title = "示例视频",
        headers = mapOf("Authorization" to "Bearer $token"),
    )
    player.prepare(item)
    player.setSpeed(1.25f)
    player.play()
    return player
}

/** 控制播放进度并安全释放；release 后实例不可再复用。 */
fun seekAndRelease(player: DuskPlayer, targetMs: Long) {
    player.seekTo(targetMs)
    player.pause()
    player.stop()
    player.release()
}

/** 消费播放快照：只处理框架自有状态，不依赖 Media3 常量。 */
fun describePlaybackState(snapshot: DuskPlaybackSnapshot): String = when (val state = snapshot.state) {
    DuskPlaybackState.Idle -> "空闲"
    DuskPlaybackState.Buffering -> "缓冲中 ${snapshot.bufferedMs}ms"
    DuskPlaybackState.Ready -> "就绪 ${snapshot.positionMs}/${snapshot.durationMs}ms（${snapshot.speed}x）"
    DuskPlaybackState.Ended -> "播放结束"
    is DuskPlaybackState.Error -> mediaErrorMessage(state.error)
}
```
<!-- snippet:end id=media.player-control -->

### 1.3 边播边缓与 OkHttp 请求头透传

`ExoDuskPlayerEngine` 固定使用 `OkHttpDataSource.Factory`，默认复用宿主在 `NetworkPlugin` 中装配的 `OkHttpClient`（或 `DuskMediaConfig.okHttpClient`）；调用 `prepare(DuskMediaItem)` 时，框架将 `item.headers` 透传到数据源请求头（例如 `Authorization`）。

缓存由进程级单例 `SimpleCache` 提供：安装插件后、首次调用 `createPlayer()` 前创建数为 0；首次创建播放器时按冻结目录与容量初始化一次并在进程内复用，后续播放器共享同一缓存实例。

### 1.4 统一错误映射

播放失败不向业务抛出 Media3 异常，而是统一收敛为 `DuskPlaybackState.Error(error: DuskMediaError, cause: Throwable?)`：

| 错误分类 (`DuskMediaError`) | 典型触发场景 |
| --- | --- |
| `NETWORK` | 连接失败、超时、HTTP 状态码异常、明文受限或内容类型非法 |
| `DECODER` | 解码器初始化失败、编码格式不支持或音轨写入异常 |
| `DRM` | DRM 方案不支持、设备证书或授权许可异常 |
| `SOURCE` | 文件不存在、无权限、容器或 HLS/DASH 清单损坏 |
| `UNKNOWN` | 其余未归类播放内核错误 |

<!-- snippet:begin id=media.error-mapping source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/MediaSample.kt -->
```kotlin
/** 统一错误映射：Media3 异常已被框架分类，cause 仅用于诊断日志。 */
fun mediaErrorMessage(error: DuskMediaError): String = when (error) {
    DuskMediaError.NETWORK -> "网络连接异常，请检查网络后重试"
    DuskMediaError.DECODER -> "当前设备不支持该媒体格式"
    DuskMediaError.DRM -> "版权授权失败"
    DuskMediaError.SOURCE -> "媒体资源不可用或清单损坏"
    DuskMediaError.UNKNOWN -> "播放发生未知错误"
}
```
<!-- snippet:end id=media.error-mapping -->

### 1.5 Compose 播放画面

`com.lzq.dusk.media.ui.DuskPlayerSurface` 用 `AndroidView` 封装 `PlayerView`，只接收 `DuskPlayer`、`modifier` 与 `showControls`（默认 `false`）。画面组件不负责创建或释放播放器；宿主销毁页面时应通过 `DisposableEffect` 卸载并调用 `player.release()`。

<!-- snippet:begin id=media.player-surface source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/MediaSample.kt -->
```kotlin
/** Compose 播放画面：页面销毁前先卸载组件再释放播放器。 */
@Composable
fun ConsumerPlayerPanel(item: DuskMediaItem, modifier: Modifier = Modifier) {
    val player = remember { Dusk.media().createPlayer() }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    val snapshot by player.snapshot.collectAsState()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = describePlaybackState(snapshot))
        DuskPlayerSurface(
            player = player,
            modifier = Modifier.fillMaxWidth().height(200.dp),
            showControls = false,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { player.prepare(item); player.play() }) { Text("播放") }
            Button(onClick = { player.pause() }) { Text("暂停") }
            Button(onClick = { player.seekTo(snapshot.positionMs + 5_000L) }) { Text("快进 5 秒") }
            Button(onClick = { player.setSpeed(1.5f) }) { Text("1.5x") }
        }
    }
}
```
<!-- snippet:end id=media.player-surface -->

### 1.6 后台播放与 MediaSession 服务

需要锁屏控制或后台继续播放时，继承 `com.lzq.dusk.media.session.DuskMediaSessionService` 即可。基类默认在首次被控制器查询会话时懒创建 `DuskPlayer` 并绑定 `MediaSession`，在 `onDestroy` 时释放；宿主也可以覆盖 `protected open val player` 复用自建实例（此时释放由宿主自行负责）。

<!-- snippet:begin id=media.session-service source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/MediaSample.kt -->
```kotlin
/**
 * 后台播放服务：继承基类即获得 MediaSession 暴露与销毁回收能力；
 * 宿主已有播放器时可覆盖 [player] 复用，此时释放由宿主自行负责。
 */
class ConsumerPlaybackService : DuskMediaSessionService()
```
<!-- snippet:end id=media.session-service -->

框架库清单已统一声明 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_MEDIA_PLAYBACK` 普通权限；宿主只需在应用 `AndroidManifest.xml` 注册继承后的服务组件（XML 不参与同源校验）：

```xml
<service
    android:name=".ConsumerPlaybackService"
    android:exported="true"
    android:foregroundServiceType="mediaPlayback">
    <intent-filter>
        <action android:name="androidx.media3.session.MediaSessionService" />
    </intent-filter>
</service>
```

## 2. 相机能力（`com.lzq.dusk.camera`）

`com.lzq.dusk.camera` 基于 Jetpack CameraX 提供取景预览、前后摄/闪光/缩放/点击对焦、MediaStore 拍照录像与零 SDK 帧分析 SPI。公开签名不暴露 `ProcessCameraProvider`、`ImageProxy`、`Recorder` 等 CameraX 类型。

### 2.1 插件装配与配置

`CameraPlugin`（`BuiltInPluginIds.CAMERA = "dusk.camera"`）同样在 `InitStage.STARTUP` 懒登记：安装只校验 `photoQuality`（必须在 `1..100`，默认 `95`）并冻结配置，不绑定相机或申请权限；不需要相机能力时可 `disable(BuiltInPluginIds.CAMERA)`。

<!-- snippet:begin id=camera.plugin-config source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/Consumer23Application.kt -->
```kotlin
install(CameraPlugin) {
    photoQuality = 90
    videoQuality = DuskVideoQuality.HD
}
```
<!-- snippet:end id=camera.plugin-config -->

| 配置项 (`DuskCameraConfig`) | 默认值 | 说明 |
| --- | --- | --- |
| `photoQuality` | `95` | JPEG 压缩质量，范围 `1..100` |
| `videoQuality` | `DuskVideoQuality.HD` | 录像目标画质（`SD`/`HD`/`FHD`/`UHD`），不支持时自动降级 |
| `analyzerExecutor` | `null` | 帧分析线程；为空时由框架创建单线程执行器并在 `release()` 时关闭 |

### 2.2 取景预览、控制与权限联动

通过 `Dusk.camera().createCamera()` 创建 `DuskCamera`，在 Compose 中挂载 `com.lzq.dusk.camera.preview.DuskCameraPreview`。启动时可使用：

- `camera.start(lifecycleOwner, lens)`：未授予 `CAMERA` 权限时直接进入 `DuskCameraState.Error(DuskCameraError.PERMISSION_DENIED)`，**不抛异常、不弹系统对话框**。
- `camera.startWithPermission(requester, lifecycleOwner, lens)`：通过宿主的 `PermissionRequester`（如 `DuskComposeActivity` 提供的 `permissionRequester`）申请权限后再启动，拒绝时同样进入 `PERMISSION_DENIED`；不传 `lens` 时沿用最近一次 `setLens` 的选择，与 `start` 一致。
- 运行中支持 `setLens(DuskLens)`、`setFlash(DuskFlashMode)`、`setZoom(ratio)`（自动夹取到设备 `minZoomRatio..maxZoomRatio`）、`focus(x, y)`（`0f..1f` 归一化坐标，越界值夹取到 0..1，取景控件尚未布局时忽略本次对焦）与 `stop()` / `release()`。
- 启动前或停止后调用 `setZoom` 只记录期望倍率，下次启动拿到设备倍率范围后再夹取生效。
- 录像中调用 `setLens` 延后到录像结束后生效，`Ready.lens` 在录像结束时更新；录像失败则丢弃延后切换。
- **Error 是粘性态**：进入 `DuskCameraState.Error` 后，`setLens` / `setFlash` / `setZoom` 触发的刷新不会把状态改回 `Ready`，`error` 与 `cause` 保持最初那次；离开 Error 只有 `stop()`、`release()` 或重新调用 `start()` / `startWithPermission()`（先 `stop()` 更稳妥，会结束残留的录像等待）。Error 态下 `takePhoto()` 仍可能成功但状态保持 Error，`startRecording()` 抛出 `RECORDING_FAILED`。

<!-- snippet:begin id=camera.preview-screen source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/CameraSample.kt -->
```kotlin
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
```
<!-- snippet:end id=camera.preview-screen -->

### 2.3 拍照、录像、MediaStore 与 Exif 方向

- **写入路径与零旧存储权限**：API 29 及以上直接通过 `MediaStore` 写入 `Pictures/Dusk`（照片）与 `Movies/Dusk`（录像）；API 26–28 写入应用专属外部目录并经库内 FileProvider（`${applicationId}.dusk.media`）暴露可读 `content://` URI，**全程不申请 `READ_MEDIA_*` 或 `WRITE_EXTERNAL_STORAGE`**。
- **Exif 方向自动补齐**：`takePhoto()` 保存成功后仅在照片缺少 `TAG_ORIENTATION`（值为 `ORIENTATION_UNDEFINED`）时按传感器方向、目标旋转与前后摄镜像关系写入方向值，避免对已带方向的照片重复旋转。
- **权限说明**：库清单声明了 `CAMERA`、`RECORD_AUDIO` 与 `<uses-feature android:name="android.hardware.camera.any" android:required="false" />`。若宿主仅拍照不录像，可在宿主清单用 `tools:node="remove"` 移除 `RECORD_AUDIO`。`startRecording()` 在缺少 `CAMERA` 或 `RECORD_AUDIO` 时进入 `PERMISSION_DENIED` 并抛出 `DuskCameraException`。

<!-- snippet:begin id=camera.capture-photo-video source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/CameraSample.kt -->
```kotlin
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
```
<!-- snippet:end id=camera.capture-photo-video -->

### 2.4 零 SDK 帧分析 SPI（扫码 / OCR 外接配方）

`DuskFrameAnalyzer` 与 `DuskFrame` 是纯 Kotlin SPI，框架只把 CameraX `ImageAnalysis`（固定单帧背压 `STRATEGY_KEEP_ONLY_LATEST`、输出 `YUV_420_888`）打包为紧凑排列的平面 `ByteArray` 并附带 `width`、`height`、`rotationDegrees`，**不打包 ML Kit、ZXing 或任何原生 `.so` 库**。

- 回调运行在框架分析线程，返回后底层帧缓冲即回收；请勿阻塞分析线程，或及时拷贝所需数据。
- 调用 `camera.setFrameAnalyzer(null)` 会立即清空分析器并停止帧回调；非录像时同时解绑分析用例，录像中只原地清空，解绑延后到录像结束后补做。录像中更换分析器同样只原地切换，需要重绑的变更延后到录像结束后生效。
- 分析器抛异常不进入错误态：框架记录一条警告日志（同一分析器实例只记一次）并停止向该分析器投递帧，重新注册即可恢复；录像中失败不影响录像状态。
- 宿主外接扫码/识别时，只需在自身模块引入 ML Kit 或 ZXing，在 `DuskFrameAnalyzer.analyze(frame)` 中按 `frame.width`、`frame.height`、`frame.rotationDegrees` 构造扫描库输入对象即可。

<!-- snippet:begin id=camera.frame-analyzer source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/CameraSample.kt -->
```kotlin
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
```
<!-- snippet:end id=camera.frame-analyzer -->

## 3. 包重排对照、依赖边界与兼容性

- **功能子包重排（2.2 → 2.3）**：2.3.0 将 `navigation` / `auth` / `media` / `work` / `camera` 五个能力包拆为功能子包，包根只保留入口 facade（如 `DuskMedia`、`DuskCamera`、`DuskCameraProvider`）。完整 119 条类型与 6 条顶层函数变化见[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)。
- **依赖边界**：`media` 仅依赖 `core`、Compose、`okhttp3` 与 `network` 默认客户端；`camera` 仅依赖 `core` 与 Compose，与 `media` / `network` / `storage` 零依赖；`verifyPackageBoundaries` 强制拦截任何反向依赖。
- **POM 作用域**：`androidx.media3:media3-session` 为 `api`（`compile` 作用域）；其余 Media3 / CameraX / `lifecycle-process` / `exifinterface` 均为 `implementation`（`runtime` 作用域），不进入宿主编译类路径。`media3-transformer`、Cast、Cronet、ML Kit 与 ZXing 均未进默认依赖。
- **系统要求**：最低系统仍为 API 26；无存储权限申请。
