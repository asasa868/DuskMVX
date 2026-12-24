# DuskMVX 2.2 导航、H5、后端路由与认证

> **适用版本**：2.2（`2.2.0`，已发布）。制品与坐标不变，仍是唯一坐标 `com.github.asasa868:DuskMVX`，命名空间 `com.lzq.dusk`。升级步骤见[从 2.1 升级到 2.2](dusk-2.2-upgrade-from-2.1.zh-CN.md)。
>
> 本文所有 Kotlin 代码块都同源绑定到可编译的[外部消费夹具](../scripts/fixtures/consumer-2.2/)，由 `python3 scripts/doc_snippets.py --check` 在持续集成中校验；手动修改文档代码块会直接失败。

## 1. 路由与返回栈

2.2 引入 `com.lzq.dusk.navigation`，基于 Jetpack Navigation 3 的强类型返回栈。路由是普通 Kotlin 类型，页面内容仍是 Composable，Activity 之间继续使用 `DuskActivityContract`。

### 1.1 声明路由

路由实现 `DuskRoute`（即 `NavKey`）并标注 `@Serializable`；字段类型必须本身可序列化，否则进程重建后返回栈无法恢复：

<!-- snippet:begin id=navigation.routes source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 首页路由：无字段的数据对象同样可序列化。 */
@Serializable
data object HomeRoute : DuskRoute

/** 文章详情路由：字段必须可序列化，进程重建后返回栈才能恢复。 */
@Serializable
data class ArticleRoute(val id: String) : DuskRoute

/** 设置页路由。 */
@Serializable
data object SettingsRoute : DuskRoute
```
<!-- snippet:end id=navigation.routes -->

### 1.2 承载与分栏

`DuskNavHost` 把控制器接到 Navigation 3 的 `NavDisplay`，默认附加 `ListDetailSceneStrategy`：同一场景键的列表页与详情页在宽屏并排、窄屏互相覆盖。宿主通过 `sceneStrategies` 追加的策略排在默认策略之前。控制器用 `rememberDuskNavController(初始路由)` 创建，返回栈跨配置变更与进程重建由框架恢复。

分栏场景策略来自 `androidx.compose.material3.adaptive:adaptive-navigation3`。框架把它作为内部实现依赖，**使用分栏的宿主需要自行声明该依赖**（坐标与版本见[升级指南第 2 节](dusk-2.2-upgrade-from-2.1.zh-CN.md#2-新增依赖)）。

<!-- snippet:begin id=navigation.host source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/**
 * 最小导航装配：列表页与详情页共用同一个场景键，宽屏自动并排，窄屏保持单栏。
 * `DuskNavHost` 默认已附加列表-详情策略，这里显式传入键名便于两页配对。
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun ConsumerNavHost(controller: DuskNavController) {
    DuskNavHost(controller = controller) {
        entry<HomeRoute>(metadata = ListDetailSceneStrategy.listPane(sceneKey = "reader")) {
            Text("文章列表")
        }
        entry<ArticleRoute>(metadata = ListDetailSceneStrategy.detailPane(sceneKey = "reader")) { route ->
            Text("文章 ${route.id}")
        }
        entry<SettingsRoute> {
            Text("设置")
        }
        entry<DuskH5Route> { route ->
            // H5 页与原生页同为返回栈条目：白名单、域外策略与 JSBridge 都由容器统一处理。
            DuskH5Destination(route = route, controller = controller)
        }
    }
}
```
<!-- snippet:end id=navigation.host -->

### 1.3 栈操作与结果回传

`DuskNavController` 暴露 `navigate` / `replace` / `pop` / `popTo` / `reset` / `finish` 与只读的 `current`、`stack`。`finish` 弹出当前页并向前一个目的地写入结果；结果存在 Navigation 3 条目的 `SavedStateHandle` 里，进程重建后仍可读。`results(serializer)` 只在当前目的地存活期间收集，载荷为空的信号不会发射，类型解析完全由调用方传入的序列化器完成，框架不做反射。

<!-- snippet:begin id=navigation.result source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 接收上一页回传：载荷类型由调用方传入序列化器，框架不做反射。 */
@Composable
fun ObserveSearchResult(controller: DuskNavController, onKeyword: (String) -> Unit) {
    LaunchedEffect(controller) {
        controller.results(String.serializer()).collect { keyword -> onKeyword(keyword) }
    }
}

/** 结束当前页并回传一个字符串载荷。 */
fun finishWithKeyword(controller: DuskNavController, keyword: String) {
    val payload = Json.encodeToString(String.serializer(), keyword)
    controller.finish(DuskRouteResult(key = "search", payload = payload))
}
```
<!-- snippet:end id=navigation.result -->

### 1.4 守卫链

守卫按 `DuskNavigationConfig.guards` 的声明顺序串行执行，在导航真正入栈前运行，可以安全地做挂起 IO。`Redirect` 以新目标从链首重新执行，最多 8 次；超限或守卫抛异常时本次导航按取消处理，通过 `DuskNavigationConfig.onEvent` 上报 `DuskNavEvent.GuardFailed` / `RedirectLimitExceeded`，不会崩溃。配置了守卫时 `navigate` 在控制器内部协程中异步过链；没有守卫时同步入栈。

<!-- snippet:begin id=navigation.guard source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 登录守卫：挂起函数里可以做任意 IO，拒绝时按重定向或取消处理。 */
class LoginGuard(private val signedIn: () -> Boolean) : DuskNavGuard {
    override suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult =
        if (signedIn()) DuskNavGuardResult.Proceed else DuskNavGuardResult.Redirect(SettingsRoute)
}
```
<!-- snippet:end id=navigation.guard -->

## 2. 深链

`DuskDeepLink` 只支持「scheme + 可选 host + 命名路径段」三种条件，按字符拆分比较，不编译任何正则，外部 URI 没有注入匹配表达式的面。宿主在 `NavigationPlugin` 配置里声明规则，外部入口把 `onCreate` / `onNewIntent` 收到的 URI 交给 `DuskNavigation.handleDeepLink`：命中后经守卫链导航，未命中返回 `false`；当前没有已挂载的 `DuskNavHost` 时不会导航，只上报 `DuskNavEvent.DeepLinkUnattached`。

<!-- snippet:begin id=navigation.deep-link source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 声明 `dusk://article/{id}`：只按 scheme、host 与命名段匹配，不编译正则。 */
val articleDeepLink = DuskDeepLink(scheme = "dusk", host = "article", pathPattern = "/{id}") { params ->
    params["id"]?.let(::ArticleRoute)
}

/** 外部入口：Activity 的 `onCreate` / `onNewIntent` 把 URI 交给框架，命中后才经守卫链入栈。 */
fun dispatchDeepLink(uri: Uri): Boolean = DuskNavigation.handleDeepLink(uri)
```
<!-- snippet:end id=navigation.deep-link -->

外部入口还需要在宿主清单声明 intent-filter（XML 不参与同源校验）：

```xml
<activity android:name=".MainActivity" android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="dusk" android:host="article" />
    </intent-filter>
</activity>
```

冷启动时 `onCreate` 拿到的 URI 与热启动的 `onNewIntent` 走同一个入口即可；宿主应先把 URI 暂存为待处理状态，等 `DuskNavHost` 挂载后再调用 `handleDeepLink`，避免控制器尚未就绪时被丢弃。

## 3. H5 一等目的地

`DuskH5Route` 是普通路由：H5 页参与返回栈、结果回传与守卫链。容器复用 `com.lzq.dusk.webview.core` 的安全策略与 `DuskJsBridge`，导航包不自行创建 WebView。

- **白名单交集**：实际允许的主机 = `DuskNavigationConfig.h5Whitelist` 与生效路由配置里各启用页面的 `h5Hosts` 合并后，再与 WebView 安全策略（协议、地址合法性）取交集。
- **域外策略**：`h5ExternalPolicy` 默认 `DENY`（停留在占位页「该页面不在允许的 H5 白名单内」）；设为 `OPEN_EXTERNAL` 时交给系统浏览器，并通过 `DuskNavEvent.H5ExternalOpened` 告知结果。
- **JSBridge 协议**：只对白名单来源开放。`dusk.navigate` 的 payload 是一条页面指令 JSON（`{"page":"article","params":{"id":"3"}}`），走与原生同一个解析器与守卫链；`dusk.finish` 的 payload 为 `{"key":"...","payload":...}`，容器转成 `DuskRouteResult` 后调用 `controller.finish`。无法处理的载荷回执 `{"ok":false}` 并上报 `DuskNavEvent.H5MessageIgnored`。
- **`dusk.finish` 载荷契约**：`payload` 必须是合法 JSON 文本，字符串载荷保留 JSON 引号（如 `"done"`），与 `results(String.serializer())` 对齐；对象、数组与数字原样保留。旧写法「`payload` 为 `JSON.stringify` 后的对象」会被当作字符串字面量，用对象序列化器接收会解码失败并上报。
- **结果解码失败**：`controller.results()` 收到无法解码的结果载荷时跳过该条并继续等待下一条，流不终止；同时以原始载荷调用 `DuskNavigationConfig.onDecodeError`（此时第一个入参是原始载荷而非页面名，返回值被忽略）。该上报复用页面参数解码的接管回调，不新增公开事件类型。

<!-- snippet:begin id=navigation.h5-route source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 原生 → H5：地址必须命中白名单主机，否则按域外策略拒绝或转系统浏览器。 */
fun openHelp(controller: DuskNavController, url: String) {
    controller.navigate(DuskH5Route(url = url, title = "帮助"))
}
```
<!-- snippet:end id=navigation.h5-route -->

## 4. 后端下发路由与深链规则

远端配置只描述页面开关、最低版本、深链与 H5 主机，不携带可执行内容。三级的采纳顺序是**远端 > 持久化缓存 > 内置默认值**：

| 级别 | 条件 | `DuskRouteConfigOrigin` |
| --- | --- | --- |
| 远端 | 解码与语义校验通过，且 `version` 不低于缓存版本 | `REMOTE` |
| 缓存 | 远端不可用、校验失败或版本更低，缓存校验通过 | `CACHE` |
| 默认 | 远端与缓存都不可用 | `DEFAULT` |

每级独立解码并做语义校验（路由 id 不重复、`minAppVersion` 为点分版本、host 格式合法、深链 path 以 `/` 开头、scheme 不在危险清单、兜底 H5 必须为 https）。任何一级失败都只记录原因并回退下一级，绝不向调用方抛出，不阻塞启动。规则里的 `enabled = false` 或 `minAppVersion` 高于 `DuskVersion.CURRENT` 时，该页面视同未知页面：深链与页面指令都走同一套门控。

<!-- snippet:begin id=navigation.route-config-json source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 远端下发的配置示例：一条启用规则、一条禁用规则，未知页面回首页。 */
val sampleRouteConfigJson: String = """
    {
      "version": 2,
      "routes": [
        {
          "id": "article",
          "enabled": true,
          "minAppVersion": "2.2.0",
          "deepLinks": [{ "scheme": "dusk", "host": "article", "path": "/{id}" }],
          "h5Hosts": ["help.example.com"]
        },
        { "id": "search", "enabled": false }
      ],
      "fallback": { "type": "home" }
    }
""".trimIndent()
```
<!-- snippet:end id=navigation.route-config-json -->

插件安装后会自动在后台拉取一次；宿主可调用 `DuskNavigation.refreshRouteConfig()` 主动刷新，用 `routeConfigState()` 观察来源、刷新时间与最近错误：

<!-- snippet:begin id=navigation.route-config source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 远端配置来源：失败返回空值或抛异常，框架自动回退持久化缓存与内置默认值。 */
fun remoteRouteConfigSource(load: suspend () -> String?): DuskRouteConfigSource =
    DuskRouteConfigSource { load() }

/** 当前生效配置来源：REMOTE / CACHE / DEFAULT，可在设置页做诊断展示。 */
fun routeConfigOrigin(): DuskRouteConfigOrigin = DuskNavigation.routeConfigState().value.origin
```
<!-- snippet:end id=navigation.route-config -->

## 5. 后端「页面 + 参数」指令

页面指令默认契约是 `{"page": "...", "params": {...}}`。解析顺序固定：解码器 → 页面注册表与配置门控 → 参数解码 → `onDecodeError` 接管 → `fallbackRoute` / 配置兜底 → 忽略。URL 深链与页面指令收敛到同一个解析器，两条入口的行为一致。

| 解析结论 | 触发条件 |
| --- | --- |
| `Resolved` | 页面已注册，且参数按注册的序列化器或手写函数解码成功 |
| `UnknownPage` | 页面未注册、被配置禁用，或低于 `minAppVersion`；`onUnknownPage` 返回空值且无兜底时最终落到 `Ignored` |
| `InvalidParams` | 参数缺失或类型不符，且 `onDecodeError` 与兜底都没有接管 |
| `Ignored` | 兜底策略为 `ignore` 或没有任何接管者 |

`DuskRouteRegistry.register(page, serializer)` 用序列化器解码参数；`register(page) { params -> ... }` 是自有参数结构的逃生口，二者后注册者覆盖先注册者：

<!-- snippet:begin id=navigation.payload source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 页面注册表：序列化器形态覆盖常规页面，手写函数形态留给自有参数结构。 */
fun registerPages(registry: DuskRouteRegistry) {
    registry.register("article", ArticleRoute.serializer())
    registry.register("help") { params ->
        DuskH5Route(url = params?.get("url")?.jsonPrimitive?.content.orEmpty())
    }
}

/** 有参、无参与未知页面都收敛到同一个解析入口，不在宿主侧分叉。 */
fun resolvePageCommand(raw: String): DuskRouteResolution = DuskNavigation.resolve(raw)
```
<!-- snippet:end id=navigation.payload -->

后端字段名与默认契约不同时，替换 `payloadDecoder` 即可，不需要改注册表：

<!-- snippet:begin id=navigation.payload-decoder source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/NavigationSample.kt -->
```kotlin
/** 自有协议逃生口：把任意字段结构收敛成 `{"page","params"}` 契约。 */
class InternalPayloadDecoder : DuskRoutePayloadDecoder {
    override fun decode(raw: String): DuskRoutePayload {
        val legacy = Json.parseToJsonElement(raw).jsonObject
        return DuskRoutePayload(
            page = legacy["target"]?.jsonPrimitive?.content.orEmpty(),
            params = legacy["args"] as? JsonObject,
        )
    }
}
```
<!-- snippet:end id=navigation.payload-decoder -->

## 6. 认证

`com.lzq.dusk.auth` 提供凭据登录与生物识别两个门面，公开契约只使用自有模型；`androidx.credentials` 与 `androidx.biometric` 是框架内部实现依赖，不会出现在消费端的公开签名里。安装阶段不创建系统客户端、不弹窗，只有调用 `signIn` / `authenticate` 才触碰系统服务。

### 6.1 插件配置

<!-- snippet:begin id=auth.plugin-config source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/Consumer22Application.kt -->
```kotlin
install(AuthPlugin) {
    preferImmediatelyAvailableCredentials = true
    allowedAuthenticators = setOf(
        DuskAuthenticator.BIOMETRIC_STRONG,
        DuskAuthenticator.DEVICE_CREDENTIAL,
    )
    biometricTitle = "验证身份以继续"
}
```
<!-- snippet:end id=auth.plugin-config -->

### 6.2 凭据登录

`DuskAuth.signIn` 返回 `Success` / `Canceled` / `NoCredential` / `Unavailable` / `Failed`。Passkey 登录必须携带服务端下发的 `requestJson`，缺失时直接返回 `Failed`，不触碰系统服务；没有凭据提供方的设备返回 `Unavailable`，宿主按普通状态处理即可，不会抛异常。凭据是不透明字符串，由宿主自行校验与保存，框架不落盘。

<!-- snippet:begin id=auth.sign-in source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/AuthSample.kt -->
```kotlin
/** 无密登录：Passkey 请求 JSON 由服务端下发，成功时只拿到不透明凭据。 */
suspend fun signInWithPasskey(requestJson: String): DuskAuthResult =
    Dusk.auth().signIn(
        DuskSignInRequest(kind = DuskCredentialKind.PASSKEY, requestJson = requestJson),
    )

/** 结果分流：取消、无凭据、系统不可用都是正常状态，按普通分支处理即可。 */
fun describeAuthResult(result: DuskAuthResult): String = when (result) {
    is DuskAuthResult.Success -> "已取得 ${result.credential.type} 凭据"
    DuskAuthResult.Canceled -> "用户取消"
    DuskAuthResult.NoCredential -> "没有可用凭据"
    DuskAuthResult.Unavailable -> "系统暂不支持无密登录"
    is DuskAuthResult.Failed -> "登录失败：${result.reason.name}"
}
```
<!-- snippet:end id=auth.sign-in -->

`Failed.reason` 是统一的系统错误映射；`cause` 只用于宿主诊断，不建议直接展示：

<!-- snippet:begin id=auth.error-mapping source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/AuthSample.kt -->
```kotlin
/** 系统错误映射：宿主只需展示自有文案，原始异常只用于诊断。 */
fun authErrorMessage(error: DuskAuthError): String = when (error) {
    DuskAuthError.USER_CANCELED -> "已取消"
    DuskAuthError.NO_PROVIDER -> "设备没有可用的凭据提供方"
    DuskAuthError.INTERRUPTED -> "流程被系统中断，请重试"
    DuskAuthError.SECURITY_UPDATE_REQUIRED -> "请先安装系统安全更新"
    DuskAuthError.UNKNOWN -> "登录暂不可用"
}
```
<!-- snippet:end id=auth.error-mapping -->

### 6.3 生物识别

`canAuthenticate()` 只查询状态、不弹窗；只有 `AVAILABLE` 才建议展示入口。`authenticate` 使用容器里当前栈顶的 Activity 作为弹窗宿主，调用时应用必须处于前台；锁定、取消与不可用都作为结果返回，不抛异常。

<!-- snippet:begin id=auth.biometric source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/AuthSample.kt -->
```kotlin
/** 可用性检查不弹窗；只有 `AVAILABLE` 才建议展示生物识别入口。 */
fun biometricAvailability(): DuskBiometricAvailability = Dusk.biometric().canAuthenticate()

/** 发起一次认证；锁定、取消与不可用都作为结果返回，不抛异常。 */
suspend fun confirmIdentity(): DuskBiometricResult =
    Dusk.biometric().authenticate(DuskBiometricPrompt(title = "解锁离线阅读"))
```
<!-- snippet:end id=auth.biometric -->

## 7. 系统 Photo Picker

`DuskPhotoPicker.rememberLauncher` 基于 `ActivityResultContracts.PickVisualMedia`，**不申请** `READ_MEDIA_*` 或 `READ_EXTERNAL_STORAGE`。`maxItems = 1` 走单选契约，大于 1 走多选契约并把结果截断到上限；取消时回调空列表。返回的 `content://` 授权只在本次读取有效，需要长期访问时由宿主显式 `takePersistableUriPermission`，框架不代为持久化。`DuskEmbeddedPhotoPicker` 在当前版本回退到系统选择器，签名保持不变，稳定版嵌入实现发布后再接入。

<!-- snippet:begin id=media.photo-picker source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/PlatformSample.kt -->
```kotlin
/** 单选封面：系统 Photo Picker，不申请 READ_MEDIA_* 或 READ_EXTERNAL_STORAGE。 */
@Composable
fun rememberCoverPicker(onPicked: (List<Uri>) -> Unit): DuskPhotoPickerLauncher =
    DuskPhotoPicker.rememberLauncher(maxItems = 1, mediaType = DuskMediaType.Image, onResult = onPicked)

/** 多选配图：数量上限交给系统选择器，结果已在框架侧截断到 maxItems。 */
@Composable
fun rememberGalleryPicker(onPicked: (List<Uri>) -> Unit): DuskPhotoPickerLauncher =
    DuskPhotoPicker.rememberLauncher(
        maxItems = 9,
        mediaType = DuskMediaType.ImageAndVideo,
        onResult = onPicked,
    )
```
<!-- snippet:end id=media.photo-picker -->

## 8. 逐应用语言

`Dusk.setLocale(tag)` 保持 2.1 语义；2.2 新增 `Dusk.setAppLocales(tags)` 与 `Dusk.appLocales`。第一个元素是界面主语言，空列表恢复跟随系统。API 33 及以上把整个列表写入系统 `LocaleManager`；低版本只把第一个元素设为进程默认语言，其余语言由 `DuskAppTheme` 提供的本地化 `LocalResources` 处理。选择会持久化，进程重建与冷启动后仍生效。

`DuskAppTheme` 会随 `appLocales` 同时切换 Compose 布局方向：主语言为 `ar`、`he`、`fa`、`ur` 等 RTL 语言时，`LocalLayoutDirection` 变为 RTL，`Row`、`padding(start/end)` 等按语言镜像；未显式设置语言时保持系统默认方向。宿主如需平台级（非 Compose 组件、系统弹窗）也跟随 RTL，需在应用清单的 `<application>` 上声明 `android:supportsRtl="true"`；库清单不声明，避免与宿主清单合并冲突。

<!-- snippet:begin id=locale.app-locales source=scripts/fixtures/consumer-2.2/src/main/java/com/example/dusk/consumer22/PlatformSample.kt -->
```kotlin
/** 设置逐应用语言：第一个元素是界面主语言。 */
fun switchToChinese() = Dusk.setAppLocales(listOf("zh-CN", "en"))

/** 传空列表恢复跟随系统。 */
fun followSystemLocale() = Dusk.setAppLocales(emptyList())

/** 当前生效语言列表，可直接绑定到设置页。 */
val currentAppLocales: StateFlow<List<String>>
    get() = Dusk.appLocales
```
<!-- snippet:end id=locale.app-locales -->

## 9. 依赖与兼容性

| 项 | 说明 |
| --- | --- |
| 制品 | `com.github.asasa868:DuskMVX`（单坐标，不变） |
| `api` 新增依赖 | `androidx.navigation3:navigation3-runtime`、`androidx.navigation3:navigation3-ui`（`NavKey` / `SceneStrategy` 出现在公开签名中） |
| 宿主要不要额外声明 | 只使用路由、深链、H5、后端配置与认证时不需要；**使用分栏 `ListDetailSceneStrategy` 时需自行声明 `androidx.compose.material3.adaptive:adaptive-navigation3`** |
| 内部实现依赖 | `lifecycle-viewmodel-navigation3`、`adaptive-navigation3`、`androidx.credentials`、`androidx.biometric`；POM 中为 `runtime` 作用域，不进入消费端编译类路径 |
| 最低系统 | 不变，API 26 |
| 权限 | 无新增存储权限；Photo Picker 不需要 `READ_MEDIA_*` / `READ_EXTERNAL_STORAGE` |

导航与认证插件随内置插件默认安装，安装期只冻结配置，不创建返回栈、不读磁盘、不发起请求；远端配置刷新在后台协程执行，冷启动保持零阻塞。
