# 从 DuskMVX 2.1 升级到 2.2

> **适用版本**：2.1.0 → 2.2（候选 `2.2.0-rc01`，验证中；2.1.0 仍是当前公开版本）。制品与坐标不变，仍是唯一制品 `com.github.asasa868:DuskMVX`，命名空间 `com.lzq.dusk`。
>
> 2.2 是**源码级兼容**的次版本：公开 API 只增不删，2.1 的公开类型零删除、零改名。新增 `com.lzq.dusk.navigation`、`com.lzq.dusk.auth` 两个能力包与 `com.lzq.dusk.compose.media` 选图配方；导航与认证插件随内置插件默认安装，安装期零副作用。用法见[2.2 导航、H5、后端路由与认证](dusk-2.2-navigation-auth.zh-CN.md)，本文 Kotlin 代码块同源绑定到[外部消费夹具](../scripts/fixtures/consumer-2.2/)。

## 1. 升级概览

| 项 | 2.1 | 2.2 |
| --- | --- | --- |
| 制品 | `com.github.asasa868:DuskMVX` | 不变 |
| ABI | 2.1 基线 | 2.1 公开 API 零删除、零改名；新增 2 个能力包与 390 条公开 API 记录（含成员与合成方法） |
| 新增包 | — | `com.lzq.dusk.navigation`、`com.lzq.dusk.auth`、`com.lzq.dusk.compose.media` |
| 新增 `api` 依赖 | — | `androidx.navigation3:navigation3-runtime:1.2.2`、`androidx.navigation3:navigation3-ui:1.2.2` |
| 新增内部实现依赖 | — | `lifecycle-viewmodel-navigation3:2.11.1`、`adaptive-navigation3:1.3.0`、`androidx.credentials:credentials:1.6.0`、`androidx.biometric:biometric:1.4.0`（POM 中为 `runtime` 作用域） |
| 最低系统 | API 26 | 不变 |
| 新权限 | — | 无；Photo Picker 不申请存储权限 |

升级步骤清单：

1. 升级依赖版本到 `2.2.0-rc01`（候选验证期；正式发布后改为对应公开版本）。
2. 全量编译。只使用 2.1 能力的宿主无需改任何代码。
3. 需要使用分栏导航时，在宿主模块声明 `androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0`（框架把它作为内部实现依赖）。
4. 需要自定义导航规则时，在 `configureDusk` 里 `install(NavigationPlugin) { ... }`；需要认证能力时按需覆盖 `AuthPlugin` 配置。
5. 深链入口把 `onCreate` / `onNewIntent` 的 URI 交给 `DuskNavigation.handleDeepLink`，并在宿主清单声明 intent-filter。
6. 全量跑宿主单测与设备回归；`duskApiCheck` 只约束框架自身，消费端以编译结果为准。

## 2. 新增依赖

| 坐标 | 版本 | 范围 | 说明 |
| --- | --- | --- | --- |
| `androidx.navigation3:navigation3-runtime` | `1.2.2` | `api` | `DuskRoute : NavKey` 与 `EntryProviderScope` 出现在公开签名中 |
| `androidx.navigation3:navigation3-ui` | `1.2.2` | `api` | `DuskNavHost` 的 `NavDisplay` 与 `SceneStrategy` 类型对消费端可见 |
| `androidx.lifecycle:lifecycle-viewmodel-navigation3` | `2.11.1` | `implementation` | 逐条目 `SavedStateHandle`，用于结果回传与进程恢复 |
| `androidx.compose.material3.adaptive:adaptive-navigation3` | `1.3.0` | `implementation` | 默认列表-详情场景策略；宿主用分栏时需自行声明 |
| `androidx.credentials:credentials` | `1.6.0` | `implementation` | 凭据登录网关，公开签名只出现自有模型 |
| `androidx.biometric:biometric` | `1.4.0` | `implementation` | 生物识别网关，公开签名只出现自有模型 |

`api` 依赖以 `compile` 作用域进入 POM，随依赖传递给消费端；`implementation` 依赖只以 `runtime` 作用域进入 POM——运行时需要，但不出现在消费端编译类路径，消费端不应直接引用它们。Compose 版本由框架已声明的 BOM 统一。

## 3. 新增包与公开 API 清单

### 3.1 `com.lzq.dusk.navigation`

| 类型 | 职责 |
| --- | --- |
| `DuskRoute`、`DuskRouteResult` | 强类型路由标记与结果回传载荷 |
| `DuskNavController` | 返回栈操作 `navigate` / `replace` / `pop` / `popTo` / `reset` / `finish` 与 `results` |
| `DuskNavHost`、`rememberDuskNavController`、`LocalDuskNavController` | Compose 承载与控制器创建 |
| `DuskNavGuard`、`DuskNavGuardResult` | 守卫链契约（`Proceed` / `Redirect` / `Cancel`） |
| `DuskDeepLink` | 零正则深链规则 |
| `DuskH5Route`、`DuskH5ExternalPolicy`、`DuskH5Destination` | H5 一等目的地与容器 |
| `DuskNavigation` | 深链解析/分发、页面指令解析/导航、配置刷新与状态观察 |
| `DuskNavigationConfig`、`NavigationPlugin`、`DuskNavEvent` | 插件配置与可观测事件 |
| `DuskRouteConfigSource`、`DuskRouteConfig`、`DuskRouteRule`、`DuskDeepLinkRule`、`DuskFallback`、`DuskRouteConfigOrigin`、`DuskRouteConfigState` | 后端路由配置与三级合并状态 |
| `DuskRoutePayload`、`DuskRoutePayloadDecoder`、`JsonDuskRoutePayloadDecoder`、`DuskRouteResolution`、`DuskRouteRegistry` | 「页面 + 参数」指令与页面注册表 |

### 3.2 `com.lzq.dusk.auth`

| 类型 | 职责 |
| --- | --- |
| `DuskAuth`、`DuskSignInRequest`、`DuskCredentialKind`、`DuskCredential` | 凭据登录门面 |
| `DuskAuthResult`、`DuskAuthError` | 登录结果与统一错误映射 |
| `DuskBiometric`、`DuskBiometricPrompt`、`DuskBiometricResult`、`DuskBiometricAvailability`、`DuskCryptoObject` | 生物识别门面 |
| `AuthPlugin`、`DuskAuthConfig`、`DuskAuthenticator` | 插件与配置 |

### 3.3 `com.lzq.dusk.compose.media` 与门面

| 类型 | 职责 |
| --- | --- |
| `DuskPhotoPicker`、`DuskPhotoPickerLauncher`、`DuskMediaType` | 系统 Photo Picker 配方 |
| `DuskEmbeddedPhotoPicker`、`DuskEmbeddedPhotoPickerSupport` | 嵌入选图接线点；稳定版依赖发布前回退系统选择器 |
| `Dusk.setAppLocales(tags)`、`Dusk.appLocales` | 逐应用语言列表 |

## 4. 行为变化

### 4.1 路由需要实现 `NavKey`

`DuskRoute` 继承 Navigation 3 的 `NavKey`，因此 `navigation3-runtime` 必须对消费端可见（`api`）。路由实现类必须是 `@Serializable`；字段不可序列化时编译不报错，但进程重建后返回栈恢复会失败。

### 4.2 导航/认证插件默认安装

`DuskBuiltInPlugins` 在 2.2 把 `NavigationPlugin` 与 `AuthPlugin` 加入默认集合。安装只冻结配置与宿主上下文：不创建返回栈、不构造控制器、不读磁盘、不发起请求。不需要导航或认证的宿主可以 `disable(BuiltInPluginIds.NAVIGATION)` / `disable(BuiltInPluginIds.AUTH)`，不会影响其他插件。

### 4.3 逐应用语言语义保持并扩展

`Dusk.setLocale(tag)` 行为与 2.1 一致（内部转调 `setAppLocales`）。新增 `Dusk.setAppLocales(tags)`：

- 第一个元素是界面主语言，空列表恢复跟随系统；
- API 33 及以上写入系统 `LocaleManager`；低版本只把第一个元素设为进程默认语言，其余语言由 `DuskAppTheme` 提供的本地化 `LocalResources` / `LocalConfiguration` 处理；
- 选择持久化在 `dusk.appearance` 偏好中，紧跟系统语言变化不会覆盖宿主显式设置。

2.2 同时修正了 `DuskAppTheme` 的本地化实现：不再替换 `LocalContext`，只提供本地化资源与配置。这样语言切换不会再破坏 `ActivityResultRegistryOwner`，选图、权限等 `rememberLauncherForActivityResult` 调用在切换语言后仍可正常工作。

### 4.4 H5 默认拒绝域外地址

`DuskNavigationConfig.h5Whitelist` 与生效配置里的 `h5Hosts` 合并后，还要与 WebView 安全策略取交集；域外地址默认 `DENY`，展示占位页并通过 `DuskNavEvent.H5UrlRejected` 上报。需要打开外部浏览器时显式设置 `h5ExternalPolicy = DuskH5ExternalPolicy.OPEN_EXTERNAL`。

### 4.5 选图不申请存储权限

`DuskPhotoPicker` 只使用系统 `PickVisualMedia` 契约，不申请 `READ_MEDIA_*` / `READ_EXTERNAL_STORAGE`。如果宿主清单里已有这些权限，可以按自身业务保留，但它们不再是选图前提。

## 5. 回退到 2.1.0

1. 依赖版本改回 `2.1.0`。
2. 删除对 `com.lzq.dusk.navigation`、`com.lzq.dusk.auth`、`com.lzq.dusk.compose.media` 的引用，以及 `install(NavigationPlugin)` / `install(AuthPlugin)` 配置块；`Dusk.setLocale` 可继续使用。
3. 删除宿主清单里的深链 intent-filter（不删除也不影响 2.1 运行，但 2.1 不会处理该 URI）。
4. 清空应用数据或忽略 `dusk.appearance` 中的语言偏好；2.1 的 `setLocale` 会重新写入单语言值。
5. 全量编译并回归；2.1 不认识 2.2 的 `dusk.navigation.route_config` 缓存键，该键会作为普通键值残留，不参与 2.1 逻辑。

## 6. 验收清单

- [ ] 宿主全量编译通过，未使用 2.1 已删除的类型（2.2 没有删除项）。
- [ ] 只使用 2.1 能力的页面行为不变；语言设置、主题与选图正常。
- [ ] 需要分栏的模块显式声明 `adaptive-navigation3`。
- [ ] 深链冷启动与热启动都能到达目标页，未命中时不影响启动。
- [ ] H5 白名单外地址被拒绝且不崩溃；JSBridge 互跳与结果回传符合预期。
- [ ] 远端配置不可用时自动回退缓存/默认值，`routeConfigState()` 能读到来源与错误。
- [ ] 认证在无凭据、无硬件、用户取消与锁定时都返回结果而不是抛异常。
- [ ] API 26 / 33+ 设备上语言切换都持久化并在重建后保持。
