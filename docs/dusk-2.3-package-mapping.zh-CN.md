# DuskMVX 2.3.0 包结构映射（2.2 → 2.3）

> 2.3.0 把 `navigation` / `auth` / `media` / `work` / `camera` 五个平铺能力包按功能拆成子包，
> 包根只保留入口 facade。**只移动、不改类名、不改成员签名**，但 FQCN 变化属于源码级不兼容：
> 升级时按本表批量替换 import 即可，二进制兼容基线（`duskApiCheck`）只增不减。

公开类型 FQCN 变化 **119** 条，顶层函数 **6** 条（由 `dusk/api/dusk.api` 前后两版自动比对生成）。

## 包结构总览

| 能力包 | 包根 facade | 功能子包 |
|---|---|---|
| `navigation` | `DuskNavigation` | `route` `controller` `deeplink` `guard` `host` `h5` `config` `payload` `plugin` |
| `auth` | `DuskAuth` | `credential` `biometric` `model` `plugin` |
| `media` | `DuskMedia` | `player` `audio` `config` `session` `ui` `plugin` |
| `work` | `DuskWork` | `download` `operation` `notification` `runtime` `plugin` |
| `camera` | `DuskCamera`（`DuskCameraProvider` 同留包根） | `preview` `capture` `analyzer` `config` `plugin` |

## navigation（导航、深链、守卫、H5、路由配置与指令）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.navigation.DuskDeepLink` | `com.lzq.dusk.navigation.deeplink.DuskDeepLink` |
| `com.lzq.dusk.navigation.DuskDeepLinkRule` | `com.lzq.dusk.navigation.config.DuskDeepLinkRule` |
| `com.lzq.dusk.navigation.DuskDeepLinkRule$Companion` | `com.lzq.dusk.navigation.config.DuskDeepLinkRule$Companion` |
| `com.lzq.dusk.navigation.DuskFallback` | `com.lzq.dusk.navigation.config.DuskFallback` |
| `com.lzq.dusk.navigation.DuskFallback$Companion` | `com.lzq.dusk.navigation.config.DuskFallback$Companion` |
| `com.lzq.dusk.navigation.DuskFallback$H5` | `com.lzq.dusk.navigation.config.DuskFallback$H5` |
| `com.lzq.dusk.navigation.DuskFallback$H5$Companion` | `com.lzq.dusk.navigation.config.DuskFallback$H5$Companion` |
| `com.lzq.dusk.navigation.DuskFallback$Home` | `com.lzq.dusk.navigation.config.DuskFallback$Home` |
| `com.lzq.dusk.navigation.DuskFallback$Ignore` | `com.lzq.dusk.navigation.config.DuskFallback$Ignore` |
| `com.lzq.dusk.navigation.DuskH5ExternalPolicy` | `com.lzq.dusk.navigation.h5.DuskH5ExternalPolicy` |
| `com.lzq.dusk.navigation.DuskH5Route` | `com.lzq.dusk.navigation.h5.DuskH5Route` |
| `com.lzq.dusk.navigation.DuskH5Route$Companion` | `com.lzq.dusk.navigation.h5.DuskH5Route$Companion` |
| `com.lzq.dusk.navigation.DuskNavController` | `com.lzq.dusk.navigation.controller.DuskNavController` |
| `com.lzq.dusk.navigation.DuskNavEvent` | `com.lzq.dusk.navigation.controller.DuskNavEvent` |
| `com.lzq.dusk.navigation.DuskNavEvent$DeepLinkUnattached` | `com.lzq.dusk.navigation.controller.DuskNavEvent$DeepLinkUnattached` |
| `com.lzq.dusk.navigation.DuskNavEvent$GuardFailed` | `com.lzq.dusk.navigation.controller.DuskNavEvent$GuardFailed` |
| `com.lzq.dusk.navigation.DuskNavEvent$H5ExternalOpened` | `com.lzq.dusk.navigation.controller.DuskNavEvent$H5ExternalOpened` |
| `com.lzq.dusk.navigation.DuskNavEvent$H5MessageIgnored` | `com.lzq.dusk.navigation.controller.DuskNavEvent$H5MessageIgnored` |
| `com.lzq.dusk.navigation.DuskNavEvent$H5UrlRejected` | `com.lzq.dusk.navigation.controller.DuskNavEvent$H5UrlRejected` |
| `com.lzq.dusk.navigation.DuskNavEvent$RedirectLimitExceeded` | `com.lzq.dusk.navigation.controller.DuskNavEvent$RedirectLimitExceeded` |
| `com.lzq.dusk.navigation.DuskNavGuard` | `com.lzq.dusk.navigation.guard.DuskNavGuard` |
| `com.lzq.dusk.navigation.DuskNavGuardResult` | `com.lzq.dusk.navigation.guard.DuskNavGuardResult` |
| `com.lzq.dusk.navigation.DuskNavGuardResult$Cancel` | `com.lzq.dusk.navigation.guard.DuskNavGuardResult$Cancel` |
| `com.lzq.dusk.navigation.DuskNavGuardResult$Proceed` | `com.lzq.dusk.navigation.guard.DuskNavGuardResult$Proceed` |
| `com.lzq.dusk.navigation.DuskNavGuardResult$Redirect` | `com.lzq.dusk.navigation.guard.DuskNavGuardResult$Redirect` |
| `com.lzq.dusk.navigation.DuskNavigationConfig` | `com.lzq.dusk.navigation.config.DuskNavigationConfig` |
| `com.lzq.dusk.navigation.DuskRoute` | `com.lzq.dusk.navigation.route.DuskRoute` |
| `com.lzq.dusk.navigation.DuskRouteConfig` | `com.lzq.dusk.navigation.config.DuskRouteConfig` |
| `com.lzq.dusk.navigation.DuskRouteConfig$Companion` | `com.lzq.dusk.navigation.config.DuskRouteConfig$Companion` |
| `com.lzq.dusk.navigation.DuskRouteConfigOrigin` | `com.lzq.dusk.navigation.config.DuskRouteConfigOrigin` |
| `com.lzq.dusk.navigation.DuskRouteConfigSource` | `com.lzq.dusk.navigation.config.DuskRouteConfigSource` |
| `com.lzq.dusk.navigation.DuskRouteConfigState` | `com.lzq.dusk.navigation.config.DuskRouteConfigState` |
| `com.lzq.dusk.navigation.DuskRoutePayload` | `com.lzq.dusk.navigation.payload.DuskRoutePayload` |
| `com.lzq.dusk.navigation.DuskRoutePayload$Companion` | `com.lzq.dusk.navigation.payload.DuskRoutePayload$Companion` |
| `com.lzq.dusk.navigation.DuskRoutePayloadDecoder` | `com.lzq.dusk.navigation.payload.DuskRoutePayloadDecoder` |
| `com.lzq.dusk.navigation.DuskRouteRegistry` | `com.lzq.dusk.navigation.payload.DuskRouteRegistry` |
| `com.lzq.dusk.navigation.DuskRouteResolution` | `com.lzq.dusk.navigation.payload.DuskRouteResolution` |
| `com.lzq.dusk.navigation.DuskRouteResolution$Ignored` | `com.lzq.dusk.navigation.payload.DuskRouteResolution$Ignored` |
| `com.lzq.dusk.navigation.DuskRouteResolution$InvalidParams` | `com.lzq.dusk.navigation.payload.DuskRouteResolution$InvalidParams` |
| `com.lzq.dusk.navigation.DuskRouteResolution$Resolved` | `com.lzq.dusk.navigation.payload.DuskRouteResolution$Resolved` |
| `com.lzq.dusk.navigation.DuskRouteResolution$UnknownPage` | `com.lzq.dusk.navigation.payload.DuskRouteResolution$UnknownPage` |
| `com.lzq.dusk.navigation.DuskRouteResult` | `com.lzq.dusk.navigation.route.DuskRouteResult` |
| `com.lzq.dusk.navigation.DuskRouteResult$Companion` | `com.lzq.dusk.navigation.route.DuskRouteResult$Companion` |
| `com.lzq.dusk.navigation.DuskRouteRule` | `com.lzq.dusk.navigation.config.DuskRouteRule` |
| `com.lzq.dusk.navigation.DuskRouteRule$Companion` | `com.lzq.dusk.navigation.config.DuskRouteRule$Companion` |
| `com.lzq.dusk.navigation.JsonDuskRoutePayloadDecoder` | `com.lzq.dusk.navigation.payload.JsonDuskRoutePayloadDecoder` |
| `com.lzq.dusk.navigation.NavigationPlugin` | `com.lzq.dusk.navigation.plugin.NavigationPlugin` |

## auth（凭据登录、生物识别与模型）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.auth.AuthPlugin` | `com.lzq.dusk.auth.plugin.AuthPlugin` |
| `com.lzq.dusk.auth.DuskAuthConfig` | `com.lzq.dusk.auth.credential.DuskAuthConfig` |
| `com.lzq.dusk.auth.DuskAuthError` | `com.lzq.dusk.auth.model.DuskAuthError` |
| `com.lzq.dusk.auth.DuskAuthResult` | `com.lzq.dusk.auth.model.DuskAuthResult` |
| `com.lzq.dusk.auth.DuskAuthResult$Canceled` | `com.lzq.dusk.auth.model.DuskAuthResult$Canceled` |
| `com.lzq.dusk.auth.DuskAuthResult$Failed` | `com.lzq.dusk.auth.model.DuskAuthResult$Failed` |
| `com.lzq.dusk.auth.DuskAuthResult$NoCredential` | `com.lzq.dusk.auth.model.DuskAuthResult$NoCredential` |
| `com.lzq.dusk.auth.DuskAuthResult$Success` | `com.lzq.dusk.auth.model.DuskAuthResult$Success` |
| `com.lzq.dusk.auth.DuskAuthResult$Unavailable` | `com.lzq.dusk.auth.model.DuskAuthResult$Unavailable` |
| `com.lzq.dusk.auth.DuskAuthRuntime` | `com.lzq.dusk.auth.credential.DuskAuthRuntime` |
| `com.lzq.dusk.auth.DuskAuthenticator` | `com.lzq.dusk.auth.credential.DuskAuthenticator` |
| `com.lzq.dusk.auth.DuskBiometric` | `com.lzq.dusk.auth.biometric.DuskBiometric` |
| `com.lzq.dusk.auth.DuskBiometricAvailability` | `com.lzq.dusk.auth.biometric.DuskBiometricAvailability` |
| `com.lzq.dusk.auth.DuskBiometricPrompt` | `com.lzq.dusk.auth.biometric.DuskBiometricPrompt` |
| `com.lzq.dusk.auth.DuskBiometricResult` | `com.lzq.dusk.auth.biometric.DuskBiometricResult` |
| `com.lzq.dusk.auth.DuskBiometricResult$Canceled` | `com.lzq.dusk.auth.biometric.DuskBiometricResult$Canceled` |
| `com.lzq.dusk.auth.DuskBiometricResult$Failed` | `com.lzq.dusk.auth.biometric.DuskBiometricResult$Failed` |
| `com.lzq.dusk.auth.DuskBiometricResult$Lockout` | `com.lzq.dusk.auth.biometric.DuskBiometricResult$Lockout` |
| `com.lzq.dusk.auth.DuskBiometricResult$Success` | `com.lzq.dusk.auth.biometric.DuskBiometricResult$Success` |
| `com.lzq.dusk.auth.DuskBiometricResult$Unavailable` | `com.lzq.dusk.auth.biometric.DuskBiometricResult$Unavailable` |
| `com.lzq.dusk.auth.DuskCredential` | `com.lzq.dusk.auth.model.DuskCredential` |
| `com.lzq.dusk.auth.DuskCredentialKind` | `com.lzq.dusk.auth.model.DuskCredentialKind` |
| `com.lzq.dusk.auth.DuskCryptoObject` | `com.lzq.dusk.auth.biometric.DuskCryptoObject` |
| `com.lzq.dusk.auth.DuskCryptoObject$Companion` | `com.lzq.dusk.auth.biometric.DuskCryptoObject$Companion` |
| `com.lzq.dusk.auth.DuskSignInRequest` | `com.lzq.dusk.auth.model.DuskSignInRequest` |

## media（播放器、音频焦点、会话服务与界面）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.media.DuskMediaConfig` | `com.lzq.dusk.media.config.DuskMediaConfig` |
| `com.lzq.dusk.media.DuskMediaConfig$Companion` | `com.lzq.dusk.media.config.DuskMediaConfig$Companion` |
| `com.lzq.dusk.media.DuskMediaError` | `com.lzq.dusk.media.player.DuskMediaError` |
| `com.lzq.dusk.media.DuskMediaException` | `com.lzq.dusk.media.player.DuskMediaException` |
| `com.lzq.dusk.media.DuskMediaItem` | `com.lzq.dusk.media.player.DuskMediaItem` |
| `com.lzq.dusk.media.DuskMediaSessionService` | `com.lzq.dusk.media.session.DuskMediaSessionService` |
| `com.lzq.dusk.media.DuskPlaybackSnapshot` | `com.lzq.dusk.media.player.DuskPlaybackSnapshot` |
| `com.lzq.dusk.media.DuskPlaybackState` | `com.lzq.dusk.media.player.DuskPlaybackState` |
| `com.lzq.dusk.media.DuskPlaybackState$Buffering` | `com.lzq.dusk.media.player.DuskPlaybackState$Buffering` |
| `com.lzq.dusk.media.DuskPlaybackState$Ended` | `com.lzq.dusk.media.player.DuskPlaybackState$Ended` |
| `com.lzq.dusk.media.DuskPlaybackState$Error` | `com.lzq.dusk.media.player.DuskPlaybackState$Error` |
| `com.lzq.dusk.media.DuskPlaybackState$Idle` | `com.lzq.dusk.media.player.DuskPlaybackState$Idle` |
| `com.lzq.dusk.media.DuskPlaybackState$Ready` | `com.lzq.dusk.media.player.DuskPlaybackState$Ready` |
| `com.lzq.dusk.media.DuskPlayer` | `com.lzq.dusk.media.player.DuskPlayer` |
| `com.lzq.dusk.media.MediaPlugin` | `com.lzq.dusk.media.plugin.MediaPlugin` |

## work（下载、离线队列、通知与运行时）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.work.DuskDownloadRequest` | `com.lzq.dusk.work.download.DuskDownloadRequest` |
| `com.lzq.dusk.work.DuskDownloadWorker` | `com.lzq.dusk.work.download.DuskDownloadWorker` |
| `com.lzq.dusk.work.DuskDownloadWorker$Companion` | `com.lzq.dusk.work.download.DuskDownloadWorker$Companion` |
| `com.lzq.dusk.work.DuskForegroundServiceType` | `com.lzq.dusk.work.runtime.DuskForegroundServiceType` |
| `com.lzq.dusk.work.DuskOperationHandler` | `com.lzq.dusk.work.operation.DuskOperationHandler` |
| `com.lzq.dusk.work.DuskOperationRequest` | `com.lzq.dusk.work.operation.DuskOperationRequest` |
| `com.lzq.dusk.work.DuskOperationWorker` | `com.lzq.dusk.work.operation.DuskOperationWorker` |
| `com.lzq.dusk.work.DuskOperationWorker$Companion` | `com.lzq.dusk.work.operation.DuskOperationWorker$Companion` |
| `com.lzq.dusk.work.DuskPendingOperation` | `com.lzq.dusk.work.operation.DuskPendingOperation` |
| `com.lzq.dusk.work.DuskWorkException` | `com.lzq.dusk.work.runtime.DuskWorkException` |
| `com.lzq.dusk.work.DuskWorkRuntime` | `com.lzq.dusk.work.runtime.DuskWorkRuntime` |
| `com.lzq.dusk.work.DuskWorkState` | `com.lzq.dusk.work.operation.DuskWorkState` |
| `com.lzq.dusk.work.WorkConfig` | `com.lzq.dusk.work.runtime.WorkConfig` |
| `com.lzq.dusk.work.WorkPlugin` | `com.lzq.dusk.work.plugin.WorkPlugin` |

## camera（取景、拍照录像、帧分析与配置）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.camera.CameraPlugin` | `com.lzq.dusk.camera.plugin.CameraPlugin` |
| `com.lzq.dusk.camera.DuskCameraConfig` | `com.lzq.dusk.camera.config.DuskCameraConfig` |
| `com.lzq.dusk.camera.DuskCameraConfig$Companion` | `com.lzq.dusk.camera.config.DuskCameraConfig$Companion` |
| `com.lzq.dusk.camera.DuskCameraError` | `com.lzq.dusk.camera.capture.DuskCameraError` |
| `com.lzq.dusk.camera.DuskCameraException` | `com.lzq.dusk.camera.capture.DuskCameraException` |
| `com.lzq.dusk.camera.DuskCameraState` | `com.lzq.dusk.camera.capture.DuskCameraState` |
| `com.lzq.dusk.camera.DuskCameraState$Error` | `com.lzq.dusk.camera.capture.DuskCameraState$Error` |
| `com.lzq.dusk.camera.DuskCameraState$Idle` | `com.lzq.dusk.camera.capture.DuskCameraState$Idle` |
| `com.lzq.dusk.camera.DuskCameraState$Ready` | `com.lzq.dusk.camera.capture.DuskCameraState$Ready` |
| `com.lzq.dusk.camera.DuskCameraState$Recording` | `com.lzq.dusk.camera.capture.DuskCameraState$Recording` |
| `com.lzq.dusk.camera.DuskCameraState$Starting` | `com.lzq.dusk.camera.capture.DuskCameraState$Starting` |
| `com.lzq.dusk.camera.DuskCapturedPhoto` | `com.lzq.dusk.camera.capture.DuskCapturedPhoto` |
| `com.lzq.dusk.camera.DuskCapturedVideo` | `com.lzq.dusk.camera.capture.DuskCapturedVideo` |
| `com.lzq.dusk.camera.DuskFlashMode` | `com.lzq.dusk.camera.config.DuskFlashMode` |
| `com.lzq.dusk.camera.DuskFrame` | `com.lzq.dusk.camera.analyzer.DuskFrame` |
| `com.lzq.dusk.camera.DuskFrameAnalyzer` | `com.lzq.dusk.camera.analyzer.DuskFrameAnalyzer` |
| `com.lzq.dusk.camera.DuskLens` | `com.lzq.dusk.camera.config.DuskLens` |
| `com.lzq.dusk.camera.DuskVideoQuality` | `com.lzq.dusk.camera.config.DuskVideoQuality` |

## 顶层函数（Compose 入口与工具函数）

| 旧 FQCN（2.2） | 新 FQCN（2.3） |
|---|---|
| `com.lzq.dusk.camera.DuskCameraPreview` | `com.lzq.dusk.camera.preview.DuskCameraPreview` |
| `com.lzq.dusk.media.DuskPlayerSurface` | `com.lzq.dusk.media.ui.DuskPlayerSurface` |
| `com.lzq.dusk.navigation.DuskH5Destination` | `com.lzq.dusk.navigation.h5.DuskH5Destination` |
| `com.lzq.dusk.navigation.DuskNavHost` | `com.lzq.dusk.navigation.host.DuskNavHost` |
| `com.lzq.dusk.navigation.LocalDuskNavController` | `com.lzq.dusk.navigation.host.LocalDuskNavController` |
| `com.lzq.dusk.navigation.rememberDuskNavController` | `com.lzq.dusk.navigation.host.rememberDuskNavController` |

## 升级替换建议

```bash
# 逐条按上表替换；IDE 可用 Structural Search 或全局 Replace 批量处理
grep -rl 'com\.lzq\.dusk\.navigation\.' --include='*.kt' . | xargs sed -i '' \
  -e 's/com\.lzq\.dusk\.navigation\.DuskRoute\b/com.lzq.dusk.navigation.route.DuskRoute/g'
```

包根 facade（`DuskNavigation` / `DuskAuth` / `DuskMedia` / `DuskWork` / `DuskCamera` / `DuskCameraProvider`）
的 FQCN **不变**，`Dusk.navigation()` / `Dusk.auth()` / `Dusk.media()` / `Dusk.work()` / `Dusk.camera()` 入口也不需要调整。
