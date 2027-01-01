# 接入路径与能力目录

DuskMVX 2.0 只发布一个制品：公开坐标 `com.github.asasa868:DuskMVX:2.0.0`（JitPack），命名空间 `com.lzq.dusk`。仓库级坐标与 1.x 相同，只变版本号；2.0 去掉了 `ksp` 分类器、子模块坐标与模块代理链。宿主只声明这一条依赖，不需要 KSP、`@AutoService` 服务文件或处理器。

Maven Central 的 `io.github.asasa868:Dusk:<版本>` 是配置目标，该渠道的上传、解析与产物字节均未核验，不能与 JitPack 证据互换。

## 三种接入路径

### 新项目

1. 在 `settings.gradle.kts` 保留 Google、Maven Central 与 JitPack 仓库。
2. 应用模块声明 `implementation("com.github.asasa868:DuskMVX:2.0.0")`，不添加 `ksp`。
3. 应用入口继承 `DuskApplication`；不写任何 `install` 即获得全部内置插件的安全默认值。
4. 页面继承 `DuskComposeActivity`，内容写在 `content()`；全局提示走 `Dusk.snackbar` / `dialog` / `showLoading`。

最小可编译入口与九条配方见[2.0 快速入门](dusk-2.0-quick-start.zh-CN.md)。

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

```kotlin
dependencies {
    implementation("com.github.asasa868:DuskMVX:2.0.0")
}
```

### 既有项目

保留现有页面、网络请求与仓库层，只替换入口与需要的能力：

| 场景 | 做法 |
| --- | --- |
| 已有 `Application` | 在 `onCreate` 调用 `DuskMVX.initialize(this)`，或在插件里按 App Startup 依赖图排序；入口幂等且线程安全 |
| 已有初始化框架 | 继承 `DuskApplication` 并只覆写 `configureDusk`，用 `install` 覆盖同标识默认配置、`replace` 整件接管、`disable` 摘除插件；`autoInstallDefaults = false` 进入全手动模式 |
| 只接入部分能力 | 直接使用对应包的公开类型（如 `DuskNetwork`、`KeyValueStore`、`DuskSafeWebView`），不要求改页面基类 |
| 需要推迟隐私敏感初始化 | 把插件声明为 `InitStage.DEFERRED`，由宿主在合规时机调用 `Dusk.activateDeferred()` |

[暮光阅读宿主 Application](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)演示了保留全部默认值、只增量覆盖核心调试开关、日志、崩溃与网络的写法；[首页 Activity](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/MainActivity.kt)演示 `DuskComposeActivity`、`DuskOverlayHost` 与 `DuskDI` 取用依赖。

### 从 1.x 升级

1.x 已封版于 1.7.0，与 2.0 不兼容且没有兼容壳。两者包名分别为 `com.lzq.dawn.*` 与 `com.lzq.dusk.*`，可以同一进程短时共存、逐项替换。逐项映射、硬砍清单与迁移后验证清单见[1.7 → 2.0 迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)，暂时回退见[回退指南](dusk-2.0-rollback-to-1.7.zh-CN.md)。

外部消费夹具 [`scripts/fixtures/consumer-2.0`](../scripts/fixtures/consumer-2.0)只声明一条 `com.github.asasa868:DuskMVX:<版本>` 依赖，可作为最小迁移样例。

### 升级至 2.12.0 时的德文资源

主库自 2.12.0 起随库提供默认中文和全量英文。原先随库提供的三条恢复文案 `dusk_recovery_message`、`dusk_recovery_report`、`dusk_recovery_skip` 和下载摘要复数 `dusk_download_summary` 保留原资源名，库内德文译文取消。

当应用语言仅设为德语且宿主未提供对应译文时，这四项使用默认中文。宿主已有的同名德文字符串和复数资源继续由 Android 按资源配置匹配。如需德文文案，可在宿主的 `res/values-de/` 中维护同名资源并保留格式参数。使用多语言列表时，匹配结果取决于列表顺序及宿主和依赖实际提供的资源。

### 在页面中解析 2.12.0 资源文案

主库使用 `DuskErrorText.resolve`，可选界面库使用 `DuskUiErrorText.resolve`。显示文案时可以传入当前页面的 `Context`。应用语言覆盖也会作用于显式传入的上下文。

```kotlin
import android.content.Context
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.ui.DuskUiErrorText

fun duskLabels(context: Context): Pair<String, String> {
    val cancel = DuskErrorText.resolve(context, DuskErrorKey("dusk_text_action_cancel"))
    val description = DuskUiErrorText.resolve(context, DuskErrorKey("dusk_ui_error_gallery_provide_image_description"))
    return cancel to description
}
```

Java 可以把资源名直接传给静态入口。下面的 `context` 由当前页面提供。

```java
import android.content.Context;
import com.lzq.dusk.core.i18n.DuskErrorText;
import com.lzq.dusk.ui.DuskUiErrorText;

final class DuskLabels {
    static String cancel(Context context) {
        return DuskErrorText.resolve(context, "dusk_text_action_cancel");
    }

    static String description(Context context) {
        return DuskUiErrorText.resolve(context, "dusk_ui_error_gallery_provide_image_description");
    }
}
```

这两个示例在默认中文环境分别得到「取消」和「请提供图片描述」，在英文环境得到「Cancel」和「Provide an image description」。通过 `Dusk.setAppLocales(listOf("en"))` 切换应用语言后，重新调用解析方法以刷新非 Compose 文案。跟随系统语言时按 Android 的资源匹配结果显示。

传入 `null` 或在 Kotlin 省略上下文时，解析器会尝试使用框架已绑定的应用资源。应用尚未绑定（包括初次初始化配置校验及失败复位后）时，这种调用返回原键。未知键或传给另一库解析器的键也会原样返回。

初始化配置校验在应用尚未绑定时使用稳定的诊断键，并保留动态参数。例如，标识不匹配的替换操作会报告 `dusk_error_plugin_replace_id_mismatch: probe-target, probe-owner`，其中两个参数分别是目标标识和替换插件的实际标识。排查时同时查看键和参数，业务逻辑不要依赖完整异常文案。

## 已验证的工具链与系统范围

| 项 | 已验证值 | 说明 |
| --- | --- | --- |
| JDK | 21（Temurin） | 运行 Gradle 与 Robolectric 测试；产物字节码目标 JVM 17 |
| Gradle | 9.9.4 | Wrapper 启用 SHA-256 校验 |
| Android Gradle Plugin | 9.5.3 | 使用 AGP 内置 Kotlin 与公开 Variant API |
| Kotlin / Compose Compiler | 2.5.0 | Compose 编译器随 Kotlin 插件提供 |
| KSP | 2.3.15 | 仅宿主自用；DuskMVX 本身不需要 |
| 编译平台 | Android 37.2 / Build Tools 37.0.0 | 示例 `targetSdk 37` |
| 最低系统 | API 26 | 声明下限，见下方未验证边界 |
| 设备回归 | Android 17（API 37.2）模拟器 | 由发布工作流在持续集成上执行 |

这是仓库与示例的验证环境，不构成对所有历史宿主、所有工具链组合或所有厂商系统的兼容承诺。

## 能力目录

| 能力域 | 公开入口 | 关键行为 |
| --- | --- | --- |
| 初始化 | `DuskApplication`、`DuskMVX.initialize`、`DuskConfiguration.Builder`、`DuskPlugin` | 默认全装、宿主优先；`install` / `replace` / `disable`；`InitStage` 两阶段与 `ProcessPolicy`；`Dusk.snapshot()` 脱敏快照 |
| 依赖容器 | `Dusk.put` / `lazyPut` / `factory` / `find` / `findOrNull`、`DuskDI`、`DuskContainer` | 零反射、可整体替换，门面不持有视图或客户端 |
| 页面模型 | `DuskViewModel<S, E>`、`PageController`、`PageListController` | 不可变状态 + `StateFlow`、一次性效果零重放、`SavedStateHandle` 进程恢复（超过 64 KB 返回 `false`） |
| 多 Activity | `DuskActivityContract<I, O>`、`Dusk.to` / `offAll` / `back`、`DuskActivityTracker` | 强类型输入输出契约，结果回传不丢类型 |
| 全局 UI | `DuskComposeActivity`、`DuskOverlayHost`、`Dusk.snackbar` / `dialog` / `showLoading` / `dismissLoading` | 统一投递给当前页面浮层宿主，不持有 `View` 句柄；默认加载遮罩拦截全部触摸并提供无障碍描述，宿主整体替换 `loading` 槽时需自行阻断交互 |
| 外观 | `Dusk.themeMode` / `setThemeMode`、`Dusk.localeTag` / `setLocale`、`DuskAppTheme` | 主题模式与逐应用语言接官方 API；Compose 布局方向随语言自动切换，平台级 RTL 需宿主声明 `android:supportsRtl` |
| 网络 | `DuskNetwork` / `DuskNetwork.Builder`、`DuskNetworkRuntime`、`DuskEnvelopeFields`、`DuskHttpResult` | 组合优于继承；信封字段与成功码由宿主声明；失败分为 `ApiFailure` / `NetworkFailure` / `SerializationFailure` |
| 流式与传输 | `DuskSseClient`、`DuskWebSocketClient`、`DuskFileTransfer`、`DuskTokenAuthenticator` | `Flow` 冷流，取消即取消在途连接；401 并发单飞刷新 |
| 键值存储 | `KeyValueStore`、`DataStoreKeyValueStore`、`EncryptedKeyValueStore`、`DuskTink` | DataStore Preferences + Tink AEAD；密文与键名绑定，搬运后解密失败 |
| Room | `DuskStorageRuntime.roomBuilder` / `configureRoom` | Release 强制禁止主线程查询与破坏性迁移；实例懒创建 |
| WebView | `DuskSafeWebView`、`DuskWebViewPolicy`、`DuskWebViewSettings`、`DuskJsBridge`、`DuskCustomTabs` | 默认拒绝混合内容、SSL 错误取消、关闭本地文件访问；渲染进程崩溃恢复 |
| 权限与状态 | `PermissionRequester`、`NetworkMonitor`、`Dusk.isConnected`、`Dusk.isAppForeground`、`Dusk.memoryTrimEvents` | 协程契约；`NetworkCapabilities` 流 |
| 时钟与调度 | `DuskClock`、`SystemDuskClock`、`DuskDispatchers` | 时钟可注入，测试不需要 sleep |
| 测试 | `DuskTestHarness`、`FakeKeyValueStore`、`FakeNetworkMonitor`、`FakePermissionRequester`、`FakeDuskClock`、`DuskEventRecorder` | 按用例隔离全局状态，提示 / 弹窗 / 加载态可直接断言 |

## Retrofit 返回 `DuskHttpResult<T>`

从 2.11.3 起，默认 Retrofit 服务内置强类型结果适配器。[暮光阅读](../examples/wanandroid/)默认使用同版 JitPack 坐标。运行 `bash gradlew -p examples/wanandroid :core:testDebugUnitTest` 可测试示例核心模块，联调仓库源码时再加 `-PduskPublicCoordinate=`。

1. 在 `NetworkPlugin` 或 `DuskNetwork.builder()` 中设置基础地址、`envelopeFields` 和 `successCodes`。默认信封为 `code/message/data`，默认成功码为 0 或 200。玩安卓使用 `errorCode/errorMsg/data`，只接受 0。
2. 在 Kotlin 接口里声明 `@GET("banner/json") suspend fun banners(): DuskHttpResult<List<Banner>>`。用 `network.create(WanEndpoints::class)` 创建服务，调用 `api.banners()` 后按结果分支处理。参见[端点声明](../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/WanEndpoints.kt)和[错误映射](../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/WanGateway.kt)。无需手工构造请求或二次解码。
3. 对无回传的写操作，声明 `DuskHttpResult<Unit?>` 并启用 `allowNullData`。仅当两者同时满足时，成功信封内的数据为空或缺失才返回 `Success(null)`。未启用时或业务类型非空时按 `ApiFailure` 处理。完全没有信封的 204、205 仍是 `SerializationFailure`。

| 情况 | 处理方式 |
| --- | --- |
| 2xx、业务码成功且数据可解码 | `Success.value` 为声明的业务类型，使用与 `DuskNetwork.execute` 相同的默认序列化配置，忽略未知字段。 |
| 业务码失败 | `ApiFailure` 保留业务码、提示和实际状态，错误载荷不会按成功类型解码。 |
| 非 2xx | `ApiFailure` 优先读取信封中的码和提示，缺少时分别回退到状态码和默认提示。 |
| 2xx 信封损坏、缺业务码或必填模型字段、类型错误 | `SerializationFailure` 的 `rawBody` 最多保留 512 个字符。此限制只针对诊断片段，普通响应仍会整体读取。 |
| 连接或读写异常 | `NetworkFailure` 带原始 `IOException`。协程取消会取消底层调用并继续传播，不交给业务失败处理器。 |

默认 Retrofit 复用同一请求工厂、熔断状态、调试地址覆盖与客户端配置。两种入口共用状态码和信封分类。若业务码失败且错误载荷与成功模型不兼容，声明式接口优先保留业务错误，原有手工执行与解析入口仍会校验载荷并返回序列化失败。失败由 `NetworkConfig.errorHandler` 统一观察。挂起方法通过 Retrofit 异步执行，解码在回调线程完成。手工 `execute(request, serializer)` 使用配置的阻塞调度器，仍适合需显式指定序列化器的场合。

普通方法也可声明 `Call<DuskHttpResult<T>>`。`execute()` 或 `enqueue` 的外层响应以成功方式交付分类结果，HTTP 失败查看内层 `ApiFailure.statusCode`，回调直接在底层回调线程执行。原有 `Call<T>` 和直接返回 `T` 的挂起方法继续使用原转换器。自定义 `retrofitFactory` 由宿主完全控制，不会自动注册此适配器。

业务类型应有可解析的序列化器，例如 `@Serializable` 模型、`List<Banner>`、`PageBean<Article>` 和 `JsonElement`。适配器通过 Retrofit 的泛型签名确定运行时类型。JVM 泛型签名无法区分可空元素，因此引入运行时依赖 `kotlin-metadata-jvm`，按方法名和 JVM 描述符读取每层可空标记。每个服务接口解析一次元数据，每个方法缓存序列化器。请保留接口、泛型签名、Kotlin 元数据及模型序列化器的混淆规则。使用具体类型，避免星投影、未绑定类型参数、对象数组或缺少序列化器的模型。无法解析的声明会在调用时抛出异常。启用裁剪的宿主还需用实际安装包回归接口调用。

## 已验证与未验证的边界

已验证：

- 2.0.0 已于 2026-12-11 发布并经 JitPack 外部消费验证：单元测试、Debug 组装、R8 Release、单坐标、消费者混淆规则与 R8 裁剪校验全部通过，解析到的 AAR 与渠道字节一致。渠道与版本记录见[发布执行手册](release.md#六渠道记录)。
- 2.1 开发期示例通过 `includeBuild` 消费仓库内 `:dusk`，持续集成的 examples 任务按这一模式执行依赖身份校验、`:core` 单测与 Debug / Release 组装；发布 2.1.0 后填回公开坐标即切回公开制品。
- 外部消费夹具的 R8 Release 实测：`com.lzq.dusk.testing` 在 `mapping.txt` 中 0 条，未引用的 `DuskSseClient` / `DuskWebSocketClient` / `DuskCustomTabs` 被裁剪，保留的 `com.lzq.dusk.` 框架类 63 个；`Dusk` 门面被 R8 内联后移除，不作为保留对照。
- POM 声明 27 条直接依赖，另在 `dependencyManagement` 导入 Compose BOM。
- Android 17（API 37.2）设备回归由发布工作流在持续集成上执行。

未验证：

- Maven Central 渠道的上传、解析与产物字节。
- API 26～API 36 的完整设备回归：API 26 是最低声明版本，仓库内只有单元测试与 Robolectric 覆盖，不代表已在各系统版本的真机或模拟器上跑过完整链路。
- 各厂商 ROM、真实网络环境、IDE 自动附加源码。
- 二进制接口检查覆盖 BCV 原生 Kotlin/JVM 公开契约，`internal` 构造器等 Java 可见项不会全部保护，不能替代行为测试。
