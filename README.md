# <p align="center"> DuskMVX</p>

> **DuskMVX** 是一个Android框架，使用了：
> **组件化、Kotlin、MVVM、Jetpack、MVI、Kotlin-Coroutine**，
> 项目中的工具类是使用了[AndroidUtilCode](https://github.com/Blankj/AndroidUtilCode)的工具类，
> 选择了平时项目常用的，其他没用到的就没有引入，目前只是搭建了基本的框架，还在不断完善当中。
> 
> 如果有发现框架中的错误点，可以在 **GitHub** 上提 **Issues**，
> 欢迎大家来Star和Issues。🎆🎆🎆
>
> 项目地址：[DuskMVX](https://github.com/asasa868/DuskMVX)
> [![](https://jitpack.io/v/asasa868/DuskMVX.svg)](https://jitpack.io/#asasa868/DuskMVX)



## 按项目阶段选择接入路径

- **真实阅读应用与 2.0 配方：** 查看 [暮光阅读独立示例](examples/wanandroid/)：单层 `DuskApplication`、`DuskComposeActivity` 与 Compose 自适应布局，五个一级页面接入玩安卓全部 53 个开放接口，覆盖登录、服务端收藏、待办、消息、搜索与 WebView 原文阅读；会话走 Tink 加密存储，列表与设置在进程重启后恢复。零配置启动、App Startup 协作、Coil 3 复用宿主客户端、单飞刷新与进程恢复、JUnit 4/5 测试规则等可编译配方见 [2.0 快速入门](docs/dusk-2.0-quick-start.zh-CN.md)。
- **新建 Android 项目：** 2.0 只需一个 `DuskApplication` 子类即可获得全部内置插件的安全默认值，页面从 `DuskComposeActivity` 起步；最小可编译入口见 [零配置启动配方](docs/dusk-2.0-quick-start.zh-CN.md#1-零配置最小启动)。
- **既有项目：** 可参考[暮光阅读的宿主 Application](examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)，在保留全部默认插件的前提下只增量覆盖日志、崩溃与网络；1.x 到 2.0 的迁移映射见 [2.0 快速入门](docs/dusk-2.0-quick-start.zh-CN.md#6-从-1x-迁移对照)。
- **查询完整公开面与中文用法：** 查看 [接入路径与能力目录](docs/integration.md)、[文件工具中文用法](docs/api/usage/file-remaining.zh-CN.md) 与 [加密/时间中文用法](docs/api/usage/public-encrypt-time.zh-CN.md) 与 [DawnBridge 余量 API 中文用法](docs/api/usage/bridge-extras.zh-CN.md) 与 [中文用法指南索引](docs/api/usage/README.md)；机器清单与历史审计资料仅保留在本地维护环境，不随仓库交付。
- **查看仓库示例：** 2.0 只保留唯一消费者工程 `examples/wanandroid`（`app` + `core` 两个模块），它同时作为迁移与配方的事实来源。

## 2.0.0 迁移与回退

- **从 1.7 升级：** [1.7 → 2.0 逐项迁移对照表](docs/dusk-2.0-migration-from-1.7.zh-CN.md) 按核心、网络、存储、Compose、WebView、工具类、插件初始化与测试逐项列出 1.x 用法、2.0 用法与差异原因，代码块全部绑定仓库内可编译源码。
- **迁移示例：** 外部消费夹具 [`scripts/fixtures/consumer-2.0`](scripts/fixtures/consumer-2.0) 只声明 `com.github.asasa868:DuskMVX:2.0.0-rc01` 一条依赖，覆盖 `DuskApplication`、`DuskComposeActivity`、`DuskOverlayHost`、`Dusk.*` / `DuskDI`、`DuskNetwork` + `kotlinx.serialization`、DataStore + Tink、Coil 3 复用宿主客户端、`DuskSafeWebView` 与 `DuskTestHarness`。
- **暂时回退：** [从 2.0 回退到 1.7.0 指南](docs/dusk-2.0-rollback-to-1.7.zh-CN.md) 给出坐标切换、依赖与 API 回退、2.0 残留清理与回退后验证；`release/1.x` 为冻结维护分支，只接受严重缺陷修复。
- **2.0 配方：** [2.0 快速入门](docs/dusk-2.0-quick-start.zh-CN.md) 保留零配置启动、App Startup 协作、Coil 3、单飞刷新、进程恢复、DuskDI 与 JUnit 4/5 测试基座。

在仓库根目录运行暮光阅读的公开坐标与摘要校验、单元测试，以及调试与发布两种组装：

    bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate :core:testDebugUnitTest :app:assembleDebug :app:assembleRelease --no-daemon --stacktrace

暮光阅读固定校验公开坐标与 AAR 摘要，不接受本地候选参数。2.0 的单坐标候选由外部消费夹具 `scripts/fixtures/consumer-2.0` 验证：它只声明 `com.github.asasa868:DuskMVX:<版本>` 一条 Dusk 依赖，从本地演练仓库解析并记录归档 SHA-256、POM 依赖树与 R8 裁剪结果。

## Kotlin 插件初始化（公开 1.5.0）

1.1.0 基于 1.0.1 兼容新增 Kotlin 入口，通过显式 install 配置核心和可选日志，先冻结配置再安装；未安装日志不会隐式准备日志。详见[中文用法](docs/api/usage/plugin-initialization.zh-CN.md)、[暮光阅读宿主初始化](examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)及其用法条目 init.snapshot、init.repeat、init.ksp。暮光阅读是唯一保留的独立消费者，固定校验公开坐标与归档摘要。

## 1.7.0 文档与示例覆盖面版

1.7.0 不新增公开 API，交付 [6 篇中文模块用法指南](docs/api/usage/README.md)与可执行示例扩容：能力域条目从 58 增至 63，服务器事件流与双向消息改为默认启动只绑定 127.0.0.1 的内置回环 TLS 服务，覆盖正常结束、断线续传、错误响应、握手失败重连、服务端关闭与协议错误；自备地址仍可改连加密服务端。

同时新增公开 API 分级与覆盖率统计脚本（`scripts/coverage_report.py`）与文档片段同源校验脚本（`scripts/doc_snippets.py --check`），持续集成把文档漂移检查作为硬门禁；当前示例覆盖 605/1476（41.0%）、L1 常用级 439/444，未覆盖的 5 项为客户端内部监听器回调（由 WebSocketClient 私有创建，宿主不可直接引用，其行为已由双向消息条目在设备上覆盖）。

## 1.6.0 分页与权限版

1.6.0 新增分页列表控制器与权限请求薄封装（见[中文用法指南索引](docs/api/usage/README.md)）：`PageListController` 以同一份状态机支持页码与游标分页，内置刷新去重、追加失败重试、过期结果隔离与关闭释放；`PermissionRequester` 预注册系统权限契约，统一处理前台阈值、进行中忽略与永久拒绝，`PermissionSettings` 提供设置入口。暮光阅读用法模块新增三条可点击条目并完成设备验收。

## 1.5.2 发布体验修复版

1.5.2 修复 JitPack 模块元数据的源码变体指向不存在文件的问题（仅在 JitPack 构建中关闭 Gradle Module Metadata，并让 JitPack 构建中的候选校验不再要求 `.module`，保留 POM 与 `-sources.jar` classifier），并为暮光阅读示例补充启动主题，修复 API 26 上的启动崩溃。Dawn 运行库与处理器产物、公开接口均无变化。1.5.1 因同一修复在 JitPack 构建中未通过候选校验而未发布，由 1.5.2 取代。

公开 1.5.2 已发布并通过暮光阅读消费者验证：隔离目录用公开坐标完成依赖解析、实际 AAR 摘要校验与 core 单测，示例默认依赖与公开接入摘要已切至 1.5.2。

## 1.5.0 暮光阅读版

1.5.0 交付暮光阅读独立示例及其可点击用法模块（1.x 用法模块已在 2.0 迁移中移除），并移除四个独立消费者工程，examples 只保留模块示例与暮光阅读。Dawn 框架源码与公开接口相对 1.4.0 零改动，没有新增框架 API。

1.5.0 已于 2026-12-08 发布。暮光阅读在构建机隔离目录用公开坐标完成单测与 Debug、R8 构建，调试包在 API 34 模拟器上的 73 项受控设备测试完整重跑通过（第一次运行有一项挂起，经过见接入说明的 1.5.0 验证记录），默认依赖与固定摘要已切至 1.5.0。

## 1.4.0 历史发布

1.4.0 交付 Compose 列表页面、ViewBinding 对照页面、共享业务模型、渐进接入配方及独立对照消费者（该工程其后已移除）。Dawn 框架源码与公开接口相对 1.3.0 零改动，没有新增框架 API；页面复用现有状态、一次性效果与任务接口。用法见[Compose 渐进接入配方](docs/compose-progressive-integration.zh-CN.md)。

1.4.0 已于 2026-12-07 发布。四条独立消费者在构建机隔离目录完成公开坐标验证，默认依赖与固定摘要已切至 1.4.0；调试与压缩包均通过 API 34 模拟器冒烟，原四个独立消费者工程已移除。

## 1.3.0 历史发布

1.3.0 于 2026-12-04 发布，包含 1.2 开发周期完成的宿主 OkHttp 客户端复用能力，以及页面状态、一次性效果与按键任务控制器；另附缓存刷新与旧状态模型对照示例。当时三个独立示例默认依赖 JitPack 1.3.0，并固定校验公开产物摘要。

## 引入与渠道身份

JitPack 已发布 `com.github.asasa868:DuskMVX:1.5.0`，运行库与处理器分别使用同一坐标的 AAR 和 `ksp` classifier。Maven Central 的 `io.github.asasa868:Dusk:<候选版本>` 仍是发布配置目标；未核验该渠道上传、解析及产物字节，不能与 JitPack 或本地候选证据互换。

**1.5.0 已于 2026-12-08 发布**。公开 AAR SHA-256 为 `b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666`，KSP 分类器为 `dc7c791ac5989341b4e1137e828c1a03751b4313d5e1512e68e497aa46d5d9f7`；两者均与 GitHub Release 对应资产逐字节一致。当前版本的消费者与设备验证范围见[接入说明](docs/integration.md#已验证组合与已知限制)，变更见 [Changelog](CHANGELOG.md)。

使用公开 1.5.0 时保留 JitPack 仓库：

```kotlin
repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    implementation("com.github.asasa868:DuskMVX:1.5.0")
}
```

需要模块自动注册时，在声明模块实现的模块应用与宿主工具链相匹配的 KSP 插件，再添加：

```kotlin
dependencies {
    ksp("com.github.asasa868:DuskMVX:1.5.0:ksp")
}
```

不存在供使用者单独声明的 `auto-service-ksp` Maven 坐标。`@AutoService(BaseApplicationLifecycle::class)` 在编译期生成 `META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle`；注解由运行库传递依赖提供，处理器只放入 `ksp` 配置。只添加注解不会执行处理器。具体接入方式与已验证组合见[接入说明](docs/integration.md)。

### 维护者验证本地候选

本地 Maven 候选使用 `io.github.asasa868:Dusk:<候选版本>`，版本以根 `gradle.properties` 的 `PUBLISH_VERSION` 为准，当前源码配置为 1.7.0；同版本源码构建仍不代表已核验的 JitPack 字节。候选只在显式指定的隔离仓库验证，不能标作公开产物，也不能覆盖旧标签或公开产物。

开发机运行 `bash gradlew :dawn:verifyCandidate`，通过 Windows 构建机生成候选并回传到本次命令打印的报告目录，其中仓库相对路径为 `dawn/build/candidate-repository`；持续集成使用 `CI=true bash gradlew :dawn:verifyCandidate` 时直接生成在当前工程的同一路径。独立消费项目可把 `DUSKMVX_CANDIDATE_REPO` 指向实际候选仓库，仅使用候选坐标验证：

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri(System.getenv('DUSKMVX_CANDIDATE_REPO')) }
    }
}
```

```groovy
implementation 'io.github.asasa868:Dusk:1.7.0'
```

需要让模块通过 `@AutoService` 自动注册 `BaseApplicationLifecycle` 时，再为同一坐标添加 `ksp` classifier：

```groovy
implementation 'io.github.asasa868:Dusk:1.7.0'
ksp 'io.github.asasa868:Dusk:1.7.0:ksp'
```

`scripts/fixtures/consumer` 的 `verifyKspRegistration` 验证本地候选的服务生成和依赖边界。

确认 Maven Central 发布完成后只需 `google()` 与 `mavenCentral()`，删除临时候选仓库；版本必须以维护者核验的公开产物为准。

JitPack 是另一条构建渠道：仓库 `https://jitpack.io`，当前只发布 `dawn` 一个公开模块，按 JitPack 的单产物规则使用仓库坐标 `com.github.asasa868:DuskMVX:已验证标签`。JitPack 仅在存在多个已发布模块时才提供 `com.github.User.Repo:Module:Tag` 形式，本仓库不发布 `dawn` 的模块坐标。这里的“已验证标签”需替换为渠道返回成功且提交一致的真实标签；使用前请以实际公开产物为准。规则见 [JitPack 官方说明](https://docs.jitpack.io/building/#multi-module-projects)。

## 发布前置条件

1. 在拟发布提交上手动运行“候选验证与发布门禁”的 `workflow_dispatch`，将 `release_tag` 留空时只验证候选。流程完成构建、处理器及 Android 回归、模拟器生命周期仪器测试、静态检查、候选哨兵与依赖边界检查、独立消费者验证，生成同提交和产物摘要绑定的附件；框架、处理器、设备生命周期及消费者各自必须有实际通过的测试报告，缺失、零用例、跳过或失败均拒绝通过。
2. 真实发布获得单独授权后，才可填写 `release_tag` 运行受控入口；标签只能是当前候选版本或带小写 `v` 前缀的同版本。流程先完成全部候选检查，再等待 `release` 环境人工审核，并在创建标签前重新校验同提交候选摘要。维护者须同时检查必要设备生命周期记录。
3. 仓库管理员须配置覆盖全部标签、无排除项且启用创建限制的有效规则集，并为 `release` 环境设置必要审核人；规则最多只允许单一自动化应用绕过，管理员角色、组织管理员或团队等人工绕过均被门禁拒绝。工作流通过接口校验实际策略，未配置则失败。受审核的发布自动化仍须具备该规则允许的创建权限，权限不足时保留失败，不关闭保护或改用未审核凭据。本次不配置远端策略，也不创建标签或发布。
4. 受控入口创建同提交标签后，必须确认指定 JitPack 版本的请求状态、数据格式、构建状态、提交、版本以及 POM、AAR、`-ksp.jar` 产物全部成功，才创建唯一 GitHub Release。受控入口在同一运行内完成后续渠道与发布门禁，直接推送标签不会创建 GitHub Release；渠道尚未完成时该运行失败，维护者可稍后重跑发布任务，已有标签必须仍指向同一提交。
5. 外部 JitPack 可能直接监听标签，标签后的检查无法阻止它提前开始构建。受控入口把候选检查与人工授权安排在创建标签之前；覆盖全部标签的远端创建限制仍是防止其他入口绕过的必要条件，未经远端策略核验不得声称所有标签路径已被阻断。
6. Maven Central 保留人工签名及认证发布入口。真实发布、版本调整和凭据轮换均需另行授权；不将开发者本地配置或真实凭据用于候选检查，也不把敏感值写入公开元数据。逐步命令和发布后切换顺序见[发布执行手册](docs/release.md)。

CI 与 JitPack 使用 `CI=true bash gradlew` 走项目原生 Wrapper，不依赖开发者的 Windows 转发工具；开发机默认仍通过 Windows 构建机。发布门禁的纯离线回归可运行 `python3 -m unittest discover -s scripts/tests -p "test_release_gate.py"`。
## 具体用法
架构中封装了两种架构分别是MVVM，和MVI。
使用MVVM架构可以继承**BaseMvvmActivity**，使用MVI架构可以继承**BaseMviActivity**，
Fragment就是**BaseMvvmFragment**和**BaseMviFragment**，compose版本还在研究。

## Android 构建与运行版本

当前稳定工具链为 Gradle `9.9.2`、Android Gradle Plugin `9.5.3`、Kotlin/Compose Compiler `2.4.21`、KSP `2.3.14`、Build Tools `37.0.0` 与 NDK `30.0.16248370`。Android 模块使用 AGP 内置 Kotlin 和公开 Variant API；Gradle 发行包启用 SHA-256 校验，Wrapper JAR 与启动脚本已按官方版本更新并核验。运行 Gradle 和 API37 Robolectric 测试使用 JDK21，产物仍以 JVM17 为目标。

- 最低系统版本保持 API26；编译平台为稳定版 `37.2`，示例 App 的 `targetSdk` 为 `37`（目标版本没有小版本设置）。
- 库的公开 AndroidX/Compose 依赖也已升级；接入方需要支持 SDK37.2 的构建工具链。旧编译器或旧构建插件不在此次接入验证范围。
- target35 起的示例界面在系统35及以上处理系统栏和刘海剩余安全区域；旧系统保留原有布局行为，Compose 使用安全区域 padding。
- target37 的局域网访问需要宿主按功能声明并请求权限，见下方说明；公网请求不增加局域网权限弹窗。
- 新系统继续采用平台的证书透明度、预测返回与后台限制，不通过关闭平台保护维持旧行为。跨版本单测不等于已验证所有厂商系统或真实网络环境。

## 网络响应结构配置

响应解析按每个 `DawnNetWork` 实例配置，在首次调用 `getApiService()` 创建网络配置时生效。未重写配置时，`getHttpResponseCode()` 和 `getResponseEnvelopeParser()` 都返回 `null`，直接使用 Gson 将整个响应反序列化为接口声明的数据类型；无包装对象、根数组和基础类型都可以沿用这个默认入口。库不会默认强制拆解 `{code,msg,data}`。

### 顶层字段映射

现有 `IResponseCode` 保持兼容，适合根对象中包含整数业务码、消息和数据字段的后端。字段名称按字面匹配，不解释点号路径。例如 `{"errorCode":0,"errorMsg":"成功","data":[{"id":1}]}` 可以继续在网络子类中重写：

```kotlin
override fun getHttpResponseCode(): IResponseCode = object : IResponseCode {
    override fun getCodeName() = "errorCode"
    override fun getMessageName() = "errorMsg"
    override fun getDataName() = "data"
    override fun isSuccessCode() = 0
}
```

### 自定义嵌套结构与成功判断

字段存在嵌套、成功标志是字符串或布尔值，或不同接口使用不同包装时，使用 `IResponseEnvelopeParser`。解析器接收完整 JSON 根节点，返回实际数据节点；数据节点仍交给原有 Gson 类型适配器处理，保留集合、嵌套泛型和已注册的数据类型适配器。解析器无需自行反序列化实体，也不要再构造 `DawnHttpResult`。

以下示例处理 `{"meta":{"status":"OK","message":"成功"},"result":{"items":[{"id":1}]}}`，在网络子类中添加：

```kotlin
override fun getResponseEnvelopeParser(): IResponseEnvelopeParser =
    IResponseEnvelopeParser { response ->
        if (!response.isJsonObject) {
            throw JsonParseException("响应根节点必须是对象")
        }
        val root = response.asJsonObject
        val meta = root.getAsJsonObject("meta")
            ?: throw JsonParseException("缺少响应状态")
        val status = meta.get("status")?.asString
            ?: throw JsonParseException("缺少业务状态")
        if (status != "OK") {
            // 字符串业务码在此映射为现有错误处理接口使用的整数。
            throw DawnException(1001, meta.get("message")?.asString ?: "业务请求失败")
        }
        val result = root.getAsJsonObject("result")
            ?: throw JsonParseException("缺少响应数据")
        result.get("items") ?: throw JsonParseException("缺少列表数据")
    }
```

对应接口仍使用既有返回形式，例如：

```kotlin
data class Item(val id: Int)

interface ExampleApi {
    @GET("items")
    fun items(): Call<DawnHttpResult<List<Item>>>

    @GET("items")
    suspend fun suspendItems(): DawnHttpResult<List<Item>>
}
```

示例使用 `com.lzq.dawn.network.core.IResponseEnvelopeParser`、`com.lzq.dawn.network.core.IResponseCode`、`com.lzq.dawn.network.bean.DawnHttpResult`、`com.lzq.dawn.network.error.DawnException`、`com.google.gson.JsonParseException`、`retrofit2.Call` 和 `retrofit2.http.GET`。重写方法放在现有 `DawnNetWork<ExampleApi>` 子类中，基址、请求头等其他配置保持原样。

解析器也可以返回整个根节点，例如 `IResponseEnvelopeParser { response -> response }`，直接处理数组或无信封响应；也可以自行按响应内容选择不同的数据路径。布尔成功标志可在解析器中用 `asBoolean` 判断。库不提供额外的路径表达式语法，字段路径和成功规则由解析器明确控制。

### 独立使用转换器

不继承网络基类时，使用具名工厂配置已有 Retrofit 构建器；例如后端统一把实际数据放在 `payload` 中：

```kotlin
val parser = IResponseEnvelopeParser { response ->
    response.asJsonObject.get("payload")
}
val errorHandler = DawnErrorHandler()
val retrofit = Retrofit.Builder()
    .baseUrl("https://example.com/")
    .addConverterFactory(
        DawnConverterFactory.createWithEnvelopeParser(parser, errorHandler)
    )
    .addCallAdapterFactory(DawnCallAdapterFactory.create(errorHandler))
    .build()
```

上述工厂和调用适配器位于 `com.lzq.dawn.network.core`，默认错误处理器位于 `com.lzq.dawn.network.error`。自定义 Gson 使用 `DawnConverterFactory.createWithEnvelopeParser(gson, parser, errorHandler)`；该实例同时用于请求体和数据节点。新解析入口在接口返回 `DawnHttpResult<T>` 时直接按 `T` 解析数据，结果包装仍由调用适配器创建，因此无需额外注册包装类型适配器，已注册的业务数据类型适配器仍然生效。旧 `create(responseCode, errorHandler)`、`create(gson, responseCode, errorHandler)` 和构造入口继续可用，包括传入 `null` 响应契约的调用；未配置新解析器时，自定义 Gson 的原有注册要求也保持不变。

### 优先级与异常约定

- `getResponseEnvelopeParser()` 返回非空时优先使用新解析器，忽略 `getHttpResponseCode()`；返回 `null` 时完全沿用旧配置。不同网络实例各自持有配置，无全局解析器开关。解析器可能并发执行，应保持无状态或自行保证线程安全。
- 成功返回实际数据节点。返回 `null` 或 JSON 空值时沿用现有空体语义，由 `DawnHttpResult.Failure` 返回 `RESPONSE_BODY_NULL_CODE`；需要把缺失字段视为格式错误时，在解析器中显式抛出 `JsonParseException`。
- 业务失败抛出 `DawnException`。现有 `DawnException.code` 是整数，字符串或布尔业务状态由使用方决定映射规则；原业务码和消息交给 `IErrorHandler` 处理一次。异步及挂起调用继续映射为原有 `RESPONSE_EXCEPTION_NULL_CODE`，不会改变既有失败结果码；同步 `execute()` 继续抛出业务异常。
- 格式错误及其他解析异常沿原调用链传播或映射，不冒充业务错误；取消语义、原始 HTTP 响应和响应体关闭行为保持不变。解析器处理 JSON 内容，不接收 HTTP 状态或响应头；HTTP 错误仍由既有调用适配器处理。

相关回归与静态检查：

```bash
bash gradlew :dawn:testDebugUnitTest :dawn:lintDebug :examples:modules:app:compileDebugKotlin --stacktrace
```

## Android 17 接入与升级边界

Android 17 对 `targetSdk >= 37` 的应用启用局域网运行时权限。仅访问公网的应用无需请求此权限；需要连接局域网设备、广播、多播或本地服务发现的宿主，按实际功能在自己的清单声明：

```xml
<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
```

Dawn 和示例应用不会合并注入该权限。宿主在用户发起局域网操作时检查 `com.lzq.dawn.util.network.LocalNetworkPermission.isGranted(context)`，未授权时使用 Activity Result 请求；以下代码放在宿主 Activity 中，`connectToLocalDevice()` 和 `showLocalNetworkPermissionDenied()` 由宿主实现：

```kotlin
private val requestLocalNetwork = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
) { granted ->
    if (granted && LocalNetworkPermission.isGranted(this)) {
        connectToLocalDevice()
    } else {
        showLocalNetworkPermissionDenied()
    }
}

fun onConnectToLocalDeviceClick() {
    if (LocalNetworkPermission.isGranted(this)) {
        connectToLocalDevice()
    } else {
        requestLocalNetwork.launch(LocalNetworkPermission.PERMISSION)
    }
}
```

示例还需导入 `androidx.activity.result.contract.ActivityResultContracts` 和 `com.lzq.dawn.util.network.LocalNetworkPermission`。权限请求必须由局域网功能触发，不在启动或普通公网请求前统一弹出。拒绝时保留可重试的局域网界面状态；永久拒绝由宿主提供设置入口。每次操作前重新检查，授权后仍需处理实际连接失败与授权撤销。工具类只检查系统与目标版本以及当前授权，不猜测 URL 或自动请求，网络公开入口及原有异常传播保持不变；旧系统或 `targetSdk < 37` 时该辅助检查直接允许，其他网络、位置和 Wi-Fi 权限仍按各 API 要求处理。Android 16 的局域网保护可选测试模式不属于这一默认检查策略。

Android 17 的目标版本行为还限制后台音量修改：没有相应前台资格时，系统可能忽略 `VolumeUtils.setVolume()` 的调用，宿主应把用户音量操作放在可见界面中，不能把方法返回当成系统已完成调整。反射写入也受静态 `final` 字段保护；`ReflectUtils.field(name, value)` 不保证能修改常量，拒绝写入时沿用 `ReflectException` 失败出口，宿主应改用正常可变状态或公开配置接口。

权限与行为规则见 [Android 局域网权限说明](https://developer.android.com/privacy-and-security/local-network-permission) 和 [Android 17 目标版本行为变更](https://developer.android.com/about/versions/17/behavior-changes-17)。新增回归用例针对旧系统和显式版本策略条件，不能替代 Android 17 设备上的授权弹窗、局域网连接与后台音量验证。


## 资料 
下面就是框架中使用到的库和未来版本要添加的功能所使用到的库（包括但不限于）。
* [Kotlin](https://github.com/JetBrains/kotlin)
* [Kotlin-Coroutines-Flow](https://github.com/JetBrains/kotlin)
* [Lifecycle](https://developer.android.com/jetpack/androidx/releases/lifecycle)
* [ViewModel](https://developer.android.com/topic/libraries/architecture/viewmodel)
* [LiveData](https://developer.android.com/topic/libraries/architecture/livedata)
* [ViewBinding](https://developer.android.com/topic/libraries/view-binding)
* [Hilt](https://developer.android.com/jetpack/androidx/releases/hilt)
* [OkHttp](https://github.com/square/okhttp)
* [Retrofit](https://github.com/square/retrofit)
* [MMKV](https://github.com/Tencent/MMKV)
* [Coil](https://github.com/coil-kt/coil)
* [EventBus](https://github.com/greenrobot/EventBus)
* [Bugly](https://bugly.qq.com/v2/index)
* [LeakCanary](https://github.com/square/leakcanary)
* [AndroidAutoSize](https://github.com/JessYanCoding/AndroidAutoSize)

