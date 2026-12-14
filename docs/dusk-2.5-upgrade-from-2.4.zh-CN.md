# 从 2.4 升级到 2.5

[2.5.0](https://github.com/asasa868/DuskMVX/releases/tag/2.5.0) 已于 2026-12-14 发布，以下坐标已在 JitPack 核验。2.4 及以前只有主库一个制品。

## 1. 旧项目只改版本号

已有 `implementation("com.github.asasa868:DuskMVX:2.4.0")` 的项目，把版本改为 `2.5.0` 即可。若依赖使用版本变量，只改 `duskVersion`。保留现有仓库、插件、清单、初始化与业务代码。

<!-- snippet:begin id=consumer25.aggregate source=scripts/fixtures/consumer-2.5/build.gradle.kts -->
```kotlin
dependencies {
    implementation("com.github.asasa868:DuskMVX:$duskVersion")
}
```
<!-- snippet:end id=consumer25.aggregate -->

2.5 的仓库级入口是聚合 POM 和空 JAR，传递引入同版 `dusk` 与 `ui` 两个 AAR。普通坐标仍适用。显式使用 `@aar`、禁用传递依赖或手工下载归档的宿主需改用模块坐标并确保依赖完整。对依赖体积有要求时按下一节只选主库。

## 2. 选择需要的模块

| 目标 | JitPack 坐标 | 实际引入 |
|---|---|---|
| 保留原写法 | `com.github.asasa868:DuskMVX:2.5.0` | 聚合入口、主库、界面库 |
| 只用主库 | `com.github.asasa868.DuskMVX:dusk:2.5.0` | 主库，无界面库 |
| 使用界面库 | `com.github.asasa868.DuskMVX:ui:2.5.0` | 界面库及同版主库 |

使用主库模块的宿主可按需加一行 `implementation(duskUiCoordinate)`。下面的变量来自[外部消费夹具](../scripts/fixtures/consumer-2.5/build.gradle.kts)，其中 `duskVersion` 在工程属性中设为 `2.5.0`。

<!-- snippet:begin id=consumer25.coordinate source=scripts/fixtures/consumer-2.5/build.gradle.kts -->
```kotlin
val duskVersion = providers.gradleProperty("duskVersion").get()
val duskCoordinate = providers.gradleProperty("duskCoordinate").orNull?.takeIf { it.isNotBlank() }
    ?: "com.github.asasa868.DuskMVX:dusk:$duskVersion"
val duskUiCoordinate = providers.gradleProperty("duskUiCoordinate").orNull?.takeIf { it.isNotBlank() }
    ?: "com.github.asasa868.DuskMVX:ui:$duskVersion"
```
<!-- snippet:end id=consumer25.coordinate -->

<!-- snippet:begin id=consumer25.dependency source=scripts/fixtures/consumer-2.5/build.gradle.kts -->
```kotlin
dependencies {
    implementation(duskCoordinate)
    // 可选 UI 制品：宿主按需追加一行即可，未引入时主库依赖图不变。
    implementation(duskUiCoordinate)
}
```
<!-- snippet:end id=consumer25.dependency -->

Maven Central 的目标坐标为 `io.github.asasa868:Dusk:2.5.0` 和 `io.github.asasa868:Dusk-ui:2.5.0`，公开可用性另行核验。两个渠道选其一，模块版本保持一致。

## 3. 核对兼容性与回退

- `:dusk` 的 2.4 既有公开接口和行为零变化。版本常量更新为 2.5.0，新增的页面四态、分页和状态恢复接口按需调用。既有插件、默认配置、权限和消费者混淆规则无需调整。只引入主库模块不会带入 `dusk-ui`。引入界面库也不会自动替换现有主题或页面。
- 检查编译与运行依赖树，确认只出现所选组合和同一版本。运行原有测试，组装调试包与开启 R8 的发布包。发布配置保持 `CorePlugin.debug` 关闭，确认调试面板和抓包均未激活。
- 采用[组件与模板](dusk-2.5-ui.zh-CN.md)后，检查亮暗色、读屏、布局方向和字号。回退时先撤销新增接口调用与界面库依赖，再恢复原仓库级 `2.4.0` 坐标并重跑宿主测试。
