# 从 DuskMVX 2.2 升级到 2.3

> **适用版本**：2.2.0 → 2.3（`2.3.0`，已发布；`2.3.1` 处于发布流程中，公开坐标仍为 `2.3.0`；当前公开稳定坐标为 `com.github.asasa868:DuskMVX:2.3.0`）。制品与坐标不变，仍是唯一制品 `com.github.asasa868:DuskMVX`，命名空间 `com.lzq.dusk`。
>
> 2.3 是**源码级不兼容**的次版本：`navigation`、`auth`、`media`、`work`、`camera` 五个平铺能力包按功能拆成子包（共 119 条公开类型、6 条顶层函数 FQCN 变化），**只移动包路径、不改类名、不改成员签名**；二进制接口基线（`duskApiCheck`）对既有成员签名保持稳定并只增不减。完整 FQCN 对照见[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)，新能力用法见[2.3 媒体播放与相机能力](dusk-2.3-media-camera.zh-CN.md)，本文 Kotlin 代码块同源绑定到[外部消费夹具](../scripts/fixtures/consumer-2.3/)。

## 1. 升级概览

| 项 | 2.2.0 | 2.3（`2.3.0` 已发布） |
| --- | --- | --- |
| 制品 | `com.github.asasa868:DuskMVX` | 不变 |
| 包结构与源码兼容 | `navigation`/`auth`/`work` 位于包根 | **源码级不兼容**：5 个能力包按功能分子包（119 类型 + 6 顶层函数移动，见[包映射表](dusk-2.3-package-mapping.zh-CN.md)） |
| 新增能力包 | — | `com.lzq.dusk.media`、`com.lzq.dusk.camera` |
| 新增内置插件 | `NavigationPlugin`、`AuthPlugin` | `MediaPlugin`、`CameraPlugin`（均 `STARTUP` 懒登记） |
| 新增 `api` 依赖 | `navigation3-runtime`、`navigation3-ui` | `androidx.media3:media3-session:1.11.1`（`DuskMediaSessionService` 基类签名需要） |
| 新增 `implementation` 依赖 | 认证与 Nav3 实现依赖 | Media3（exoplayer/hls/dash/okhttp/ui）、CameraX（core/camera2/lifecycle/video/view/compose）、`lifecycle-process`、`exifinterface`（共 13 条，POM 中为 `runtime` 作用域） |
| 最低系统 | API 26 | 不变 |
| 清单权限与组件 | 无存储权限 | 新增 `FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`CAMERA`、`RECORD_AUDIO`、非必须相机特性与 `${applicationId}.dusk.media` FileProvider |

声明单坐标依赖与版本号（外部消费夹具以 `-PduskVersion` 指定候选或发布版本）：

<!-- snippet:begin id=consumer23.coordinate source=scripts/fixtures/consumer-2.3/build.gradle.kts -->
```kotlin
val duskCoordinate = "com.github.asasa868:DuskMVX:${providers.gradleProperty("duskVersion").get()}"
```
<!-- snippet:end id=consumer23.coordinate -->

<!-- snippet:begin id=consumer23.dependency source=scripts/fixtures/consumer-2.3/build.gradle.kts -->
```kotlin
dependencies {
    implementation(duskCoordinate)
}
```
<!-- snippet:end id=consumer23.dependency -->

升级步骤清单：

1. 将唯一坐标版本升级到 `2.3.0`。
2. 按[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)批量替换 `com.lzq.dusk.navigation.*`、`com.lzq.dusk.auth.*` 与 `com.lzq.dusk.work.*` 的 `import` 语句；`Dusk` 门面与包根 facade（`DuskNavigation`、`DuskAuth`、`DuskWork`）无需修改。
3. 全量编译既有模块，确认所有页面、导航配置、Worker 与单元测试全部通过。
4. 按需在 `configureDusk` 中配置 `MediaPlugin` / `CameraPlugin`（不配置时保持安全默认值且安装期零开销）；不需要音视频或相机能力时可显式 `disable`。
5. 若应用只拍照不录像，在宿主 `AndroidManifest.xml` 中移除合并注入的 `RECORD_AUDIO` 权限；若启用后台播放，声明继承 `DuskMediaSessionService` 的服务组件。
6. 运行宿主单测与真机/模拟器回归，确认 R8 Release 打包无需额外手写框架混淆规则。

## 2. 源码级不兼容说明（包结构重排）

2.3.0 为后续拆包保留清晰边界，将五个平铺能力包按职责拆成功能子包，包根只保留入口 facade：

| 能力包 | 包根保留（FQCN 不变） | 功能子包 |
| --- | --- | --- |
| `navigation` | `DuskNavigation` | `route`、`controller`、`deeplink`、`guard`、`host`、`h5`、`config`、`payload`、`plugin` |
| `auth` | `DuskAuth` | `credential`、`biometric`、`model`、`plugin` |
| `work` | `DuskWork` | `download`、`operation`、`notification`、`runtime`、`plugin` |
| `media` | `DuskMedia` | `player`、`audio`、`config`、`session`、`ui`、`plugin` |
| `camera` | `DuskCamera`、`DuskCameraProvider` | `preview`、`capture`、`analyzer`、`config`、`plugin` |

**兼容口径说明**：
- 2.2 既有能力的类型名、方法签名、参数默认值与运行期语义均未变更；所有调整仅为包名移动。
- 包根 facade 及 `Dusk.navigation()` / `Dusk.auth()` / `Dusk.work()` / `Dusk.media()` / `Dusk.camera()` 入口不需要修改。
- 全部 119 条公开类型与 6 条顶层函数（如 `DuskNavHost`、`DuskH5Destination`、`rememberDuskNavController` 等）的精确新旧路径见[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)。

## 3. 新增依赖与 POM 作用域

| 坐标 | 版本 | 范围 | 说明 |
| --- | --- | --- | --- |
| `androidx.media3:media3-session` | `1.11.1` | `api` | `DuskMediaSessionService` 直接继承 `MediaSessionService`，消费端编译可见 |
| `androidx.media3:media3-exoplayer` | `1.11.1` | `implementation` | ExoPlayer 播放内核与 `SimpleCache` 缓存实现 |
| `androidx.media3:media3-exoplayer-hls` | `1.11.1` | `implementation` | HLS（`.m3u8`）自适应流支持 |
| `androidx.media3:media3-exoplayer-dash` | `1.11.1` | `implementation` | DASH（`.mpd`）自适应流支持 |
| `androidx.media3:media3-datasource-okhttp` | `1.11.1` | `implementation` | 复用宿主 `OkHttpClient` 构造媒体数据源 |
| `androidx.media3:media3-ui` | `1.11.1` | `implementation` | `DuskPlayerSurface` 内部承载的 `PlayerView` |
| `androidx.lifecycle:lifecycle-process` | `2.11.1` | `implementation` | 进程级前后台观察，驱动 `pauseOnBackground` |
| `androidx.camera:camera-core` | `1.7.0` | `implementation` | CameraX 核心抽象与用例编排 |
| `androidx.camera:camera-camera2` | `1.7.0` | `implementation` | Camera2 相机后端实现 |
| `androidx.camera:camera-lifecycle` | `1.7.0` | `implementation` | `ProcessCameraProvider` 生命周期绑定 |
| `androidx.camera:camera-video` | `1.7.0` | `implementation` | `Recorder` 与 `VideoCapture` 录像支持 |
| `androidx.camera:camera-view` | `1.7.0` | `implementation` | `PreviewView` 渲染与点击对焦坐标换算 |
| `androidx.camera:camera-compose` | `1.7.0` | `implementation` | CameraX Compose 适配支持 |
| `androidx.exifinterface:exifinterface` | `1.4.2` | `implementation` | 拍照后仅在 EXIF 方向缺失时补齐，避免重复旋转 |

- `implementation` 依赖在 POM 中均为 `runtime` 作用域，不会进入消费端编译类路径；消费端不应直接引用 Media3 播放器内核或 CameraX 类。
- 框架**明确不引入** FFmpeg、`media3-transformer`、Cast、Cronet、声网/即构通话 SDK 以及 ML Kit / ZXing 原生 `.so`。

## 4. 新增包、插件与行为变化

### 4.1 `com.lzq.dusk.media` 与 `MediaPlugin`

| 子包 | 主要公开类型 |
| --- | --- |
| `com.lzq.dusk.media` | `DuskMedia`（经 `Dusk.media()` 访问） |
| `com.lzq.dusk.media.player` | `DuskPlayer`、`DuskMediaItem`、`DuskPlaybackSnapshot`、`DuskPlaybackState`、`DuskMediaError`、`DuskMediaException` |
| `com.lzq.dusk.media.config` | `DuskMediaConfig` |
| `com.lzq.dusk.media.session` | `DuskMediaSessionService` |
| `com.lzq.dusk.media.ui` | `DuskPlayerSurface` |
| `com.lzq.dusk.media.plugin` | `MediaPlugin`（`BuiltInPluginIds.MEDIA = "dusk.media"`） |

增量配置示例：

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

### 4.2 `com.lzq.dusk.camera` 与 `CameraPlugin`

| 子包 | 主要公开类型 |
| --- | --- |
| `com.lzq.dusk.camera` | `DuskCamera`、`DuskCameraProvider`（经 `Dusk.camera()` 访问） |
| `com.lzq.dusk.camera.preview` | `DuskCameraPreview` |
| `com.lzq.dusk.camera.capture` | `DuskCameraState`、`DuskCameraError`、`DuskCameraException`、`DuskCapturedPhoto`、`DuskCapturedVideo` |
| `com.lzq.dusk.camera.analyzer` | `DuskFrame`、`DuskFrameAnalyzer`（零 SDK 帧分析 SPI） |
| `com.lzq.dusk.camera.config` | `DuskCameraConfig`、`DuskLens`、`DuskFlashMode`、`DuskVideoQuality` |
| `com.lzq.dusk.camera.plugin` | `CameraPlugin`（`BuiltInPluginIds.CAMERA = "dusk.camera"`） |

增量配置示例：

<!-- snippet:begin id=camera.plugin-config source=scripts/fixtures/consumer-2.3/src/main/java/com/example/dusk/consumer23/Consumer23Application.kt -->
```kotlin
install(CameraPlugin) {
    photoQuality = 90
    videoQuality = DuskVideoQuality.HD
}
```
<!-- snippet:end id=camera.plugin-config -->

### 4.3 默认插件集合与清单合并变化

- `DuskBuiltInPlugins` 默认集合新增 `MediaPlugin` 与 `CameraPlugin`（`InitStage.STARTUP`）。安装期只冻结配置与上下文，不构造 `ExoPlayer`、`SimpleCache`、`ProcessCameraProvider` 或分析线程，首次调用 `createPlayer()` / `createCamera()` 才按需初始化。
- 库清单新增合并项：`FOREGROUND_SERVICE_MEDIA_PLAYBACK`（普通权限）、`CAMERA`、`RECORD_AUDIO`、`<uses-feature android:name="android.hardware.camera.any" android:required="false" />`，以及仅暴露应用专属媒体目录的 FileProvider（`${applicationId}.dusk.media`，供 API 26–28 落盘使用）。
- **无相机设备与精简权限**：无摄像头的设备仍可正常安装与运行（启动时进入 `DuskCameraError.UNAVAILABLE`）；只拍照不录像的宿主可在应用清单中显式移除 `RECORD_AUDIO`（XML 不参与同源校验）：

```xml
<uses-permission android:name="android.permission.RECORD_AUDIO" tools:node="remove" />
```

## 5. 回退到 2.2.0

1. 将依赖坐标版本从 `2.3.*` 改回 `2.2.0`。
2. 对照[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)把 `navigation`、`auth`、`work` 下的子包 `import` 反向还原为 2.2 的平铺包路径。
3. 移除对 `com.lzq.dusk.media.*`、`com.lzq.dusk.camera.*` 的代码引用，以及 `install(MediaPlugin)` / `install(CameraPlugin)` 配置块。
4. 移除宿主清单里继承 `DuskMediaSessionService` 的服务声明与为移除 `RECORD_AUDIO` 添加的覆盖项；2.3 默认不申请旧存储权限，无需清理系统权限数据。
5. 可选在应用升级清理逻辑中删除遗留的 `cacheDir/dusk-media` 边播边缓目录（不清理也不影响 2.2.0 运行）。
6. 执行全量编译、单测与 Release R8 打包回归确认。

## 6. 验收清单

- [ ] 2.2 既有代码已按[包映射表](dusk-2.3-package-mapping.zh-CN.md)完成子包 `import` 替换并编译通过。
- [ ] 未使用媒体/相机时冷启动未创建 `SimpleCache` 或相机实例；R8 Release 无需额外添加混淆规则。
- [ ] `DuskPlayer` 播放、认证头透传、进度跳转、倍速调节、断网错误映射、音频焦点/拔耳机暂停与 `DuskPlayerSurface` 销毁释放行为符合预期。
- [ ] `DuskCamera` 权限联动、前后摄/闪光/缩放/对焦、拍照录像写入 `Pictures/Dusk` 与 `Movies/Dusk`（含 Exif 方向）、`setFrameAnalyzer(null)` 停止回调均验证通过。
- [ ] 消费端仅通过单坐标 `com.github.asasa868:DuskMVX` 解析，未混入测试库或未期望的编译期传递依赖。
