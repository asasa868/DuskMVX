# 从 2.0 回退到 1.7.0 指南

> **适用场景**：宿主已开始 2.0（`com.github.asasa868:DuskMVX:2.0.0`）迁移，但因阻塞缺陷、排期或线上风险需要暂时回到公开 `1.7.0`。
> **前置事实**：1.x 已封版于 `1.7.0`（标签 `1.7.0` 指向提交 `91cab7c`），`release/1.x` 是冻结维护分支，只接受严重缺陷或安全修复，不再承载新功能、新依赖或 API 扩展。
> 回退是**短期止损手段**，不是长期方案：1.8 / 1.9 不会存在，后续仍须回到 2.x。

## 1. 回退前确认

1. 记录 2.0 迁移涉及的提交范围与已改动的宿主文件，回退后仍可重新应用。
2. 确认宿主没有依赖 2.0 独有能力（`Dusk.*` 浮层、`DuskDI`、`DuskSafeWebView`、`DuskViewModel` 进程恢复等）；这些能力只能改写成 1.x 等价实现或暂时下线。
3. 确认数据可回退：2.0 的 DataStore / Tink 加密文件与 1.x 的 SharedPreferences / 明文 Cookie 不是同一份存储，回退后用户会回到 1.x 的旧数据快照。需要保留 2.0 数据时，先导出或双写，不要直接删除 2.0 存储目录。
4. 若只是部分模块受阻，优先保留「2.0 与 1.7.0 同进程共存」的逐项替换方案：两者包名分别为 `com.lzq.dusk.*` 与 `com.lzq.dawn.*`，可以同时存在于同一 APK，按功能域逐步切回。

## 2. 坐标切换

宿主 `gradle.properties` 的 2.0 版本开关改回 1.7.0：

```groovy
# 回退目标：公开 JitPack 1.7.0
duskVersion=1.7.0
```

`build.gradle.kts` 改回 1.x 的双坐标（运行库 + `ksp` 分类器）：

```groovy
dependencies {
    implementation("com.github.asasa868:DuskMVX:1.7.0")
    // 1.x 的模块生命周期依赖处理器，2.0 已删除该分类器。
    ksp("com.github.asasa868:DuskMVX:1.7.0:ksp")
}
```

仓库声明保留 `https://jitpack.io`；若宿主同时保留 2.0 依赖，必须确认两个坐标都能解析，不要让仓库镜像把 `com.github.asasa868:DuskMVX` 指向错误的渠道。

## 3. 依赖与构建脚本回退

| 2.0 依赖 / 配置 | 回退到 1.7.0 的写法 | 说明 |
| --- | --- | --- |
| 单制品 `implementation("com.github.asasa868:DuskMVX:2.0.0")` | `implementation("com.github.asasa868:DuskMVX:1.7.0")` | 仓库级单坐标不变，只改版本 |
| 无 KSP | `ksp("com.github.asasa868:DuskMVX:1.7.0:ksp")` | 1.x 通过处理器生成 `BaseApplicationLifecycle` 服务注册 |
| Compose 编译器插件 | 保留（1.x 的 Compose 示例同样需要） | 与框架版本无关 |
| `kotlinx.serialization` 插件 | 可以保留，但 1.x 网络默认走 Gson | 由宿主自行决定是否继续使用 |
| `minSdk 26` | 不变 | 1.7.0 同样是 `minSdk 26` |

回退后执行一次干净构建，确认 Gradle 没有缓存 2.0 的 AAR：

    bash gradlew --refresh-dependencies :app:assembleDebug

## 4. API 回退对照

| 2.0 用法 | 回退到 1.7.0 的用法 | 注意事项 |
| --- | --- | --- |
| `DuskApplication` + `configureDusk` | `RootApplication` / `BaseApplication` + `DawnBridge.init(application, isDebug)` | 恢复三层 Application 或只保留 1.x 允许的层数；初始化后不可重复应用调试标记 |
| `Dusk.put` / `Dusk.find` / `DuskDI` | 宿主自建单例或 1.x 全局对象 | 1.x 没有等价零反射容器 |
| `DuskViewModel<S, E>` | `BaseMvvmViewModel` / `BaseMviViewModel` + `MutableLiveData` | 状态与效果需改回 LiveData/回调 |
| `DuskComposeActivity` | 1.x Compose 示例中的 Activity 或 `BaseRootActivity` + Compose View | `DuskOverlayHost` 需替换为宿主自己的弹窗/Toast 方案 |
| `Dusk.snackbar` / `Dusk.toast` / `dialog` / `showLoading` | `ToastUtils` / `ShapeLoadingDialog` / 宿主 Dialog | 1.x 没有统一浮层事件源；`Dusk.toast` 对应 `ToastUtils` 的系统 Toast 语义 |
| `DuskNetwork` + `DuskHttpResult` | `DawnNetWork<T>` + `DawnHttpResult` + `IResponseCode` | 结果只有成功/失败两态，错误分类需宿主自行补 |
| `DuskEnvelopeFields` / `allowNullData` | `IResponseEnvelopeParser` / 自定义转换器 | 玩安卓式 `errorCode` / 空数据要重新写解析器 |
| `kotlinx.serialization` 模型 | Gson 模型或继续使用 kotlinx.serialization + 自定义转换器 | 1.x 默认转换器是 Gson，混用需显式配置 |
| `KeyValueStore` / `EncryptedKeyValueStore` | `SharedPreferences` / 宿主加密方案 / `PersistentCookieJar` | 2.0 的 DataStore 文件不会被 1.x 读取 |
| `DuskStorageRuntime.roomBuilder` | `DawnRoom` 注册表 + `DatabaseConfig` | 数据库文件名与迁移策略需按 1.x 配置重写 |
| `DuskSafeWebView` / `DuskWebViews` | 宿主手写 `WebView` 封装 | 1.x 没有内置安全 WebView |
| `DuskTestHarness` | 宿主自建测试隔离 | 1.x 没有纯 Kotlin 测试基座 |
| `Dusk.to` / `offAll` / `back` | 显式 `Intent` + `onActivityResult` | 强类型契约需改为手工编解码 |

## 5. 清理 2.0 残留

1. 删除宿主中对 `com.lzq.dusk.*` 的 import 与依赖；保留会与 1.x 共存但不再使用的类会增加包体与混淆面。
2. 删除 2.0 的消费者混淆规则（如果有）：1.x 的消费者规则由 `dawn` AAR 自带，不要混用两套 `DuskPlugin` / `DawnApplication` 规则。
3. 删除或归档 2.0 引入的 DataStore / Tink 密钥文件与迁移脚本，避免下次升级时误判数据版本。
4. 保留 2.0 的迁移分支与本文档；回退不是回滚 Git 历史，重新迁移时按[迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)逐项恢复。

## 6. 回退后的验证

1. `:app:assembleDebug` 与 `:app:assembleRelease`（R8）均通过。
2. 宿主单测通过，且 `:app:dependencies` 中只保留 1.7.0 的 `dawn` 与 `ksp` 分类器。
3. 在 API 26 与 API 34 设备上验证启动、登录、列表、WebView 与设置页。
4. 确认崩溃上报仍能收到异常（1.x `CrashUtils` 与三方崩溃库的冲突需复测）。
5. 记录回退原因、影响范围与重新迁移的计划；`release/1.x` 不接受为新功能而做的修改。

## 7. 相关文档

- [1.7 → 2.0 逐项迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)
- [2.0 快速入门与迁移配方](dusk-2.0-quick-start.zh-CN.md)
- [接入路径与能力目录](integration.md)
- 1.x 的用法、验证与发布记录不再随主线维护；需要时查看标签 `1.7.0` 与分支 `release/1.x` 处的文档
