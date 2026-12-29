# 晨读模板（Starter）

`examples/starter` 是可独立复制的 Android 应用模板，演示从登录到离线阅读的完整页面路径、模板自带的业务模块副本，以及整页替换入口。它不是发布制品，也不配置 `maven-publish`。

## 目录

| 路径 | 作用 |
| --- | --- |
| `app/` | `StarterApplication`、`MainActivity`、演示账号与消息适配、单元测试和设备测试 |
| `ui-modules/` | 模板自带的同源业务模块副本（账号、收藏、历史、消息、搜索、设置与记录存储），仅随模板复制，不发布 |
| `gradle.properties`、`settings.gradle.kts`、`build.gradle.kts` | Gradle 属性、公开坐标/复合构建切换与工具链配置 |

## 在仓库内运行

在仓库根目录执行：

```bash
bash gradlew -p examples/starter :app:starterCheck --configuration-cache --no-daemon --stacktrace
bash gradlew -p examples/starter :app:assembleRelease --configuration-cache --no-daemon --stacktrace
```

`starterCheck` 会运行 `:app:testDebugUnitTest`、`lintDebug`、`assembleDebug` 与 `assembleDebugAndroidTest`，覆盖 `GatewayTest` 和 `ReplacementTest`。设备测试先领取设备租约，再使用返回串口：

```bash
ANDROID_SERIAL=<租约返回串口> \
bash gradlew -p examples/starter :app:connectedDebugAndroidTest --configuration-cache --no-daemon --stacktrace
```

仓库根 `gradlew` 在开发机是 Windows 构建机转发入口，`gradlew.local` 只用于显式本机模式；不要在仓库命令里把 `gradlew.local` 当作默认入口。

## 独立复制

1. 复制整个 `examples/starter` 目录，以及仓库根的 `gradle/wrapper`、`gradlew.local` 和 `gradlew.bat`。
2. 将复制出的 `gradlew.local` 更名为 `gradlew`，取得独立工程的原生 Wrapper。
3. 在模板的 `gradle.properties` 写入公开版本，例如 `duskVersion=2.11.5`，从 JitPack 解析同版 `dusk` 与 `ui` 坐标。
4. 按宿主项目修改应用标识、命名空间、包名、清单和发布签名；`ui-modules` 已包含业务源码，不需要再复制其他示例目录。

`duskVersion` 是普通 Gradle 项目属性：命令行 `-P` 优先，其次是系统属性和 `ORG_GRADLE_PROJECT_duskVersion` 环境变量、用户目录 `~/.gradle/gradle.properties`，最后才是模板目录的 `gradle.properties`。仓库内留空时，`settings.gradle.kts` 通过 `includeBuild("../..")` 复合构建替换当前工作树的 `:dusk` 与 `:dusk-ui`；独立目录应明确设置 `duskVersion`。

## 页面替换与业务接入

在 `app/src/main/java/com/example/dusk/starter/MainActivity.kt` 中，`Starter(app, replacements)` 接收 `Map<Page, Replacement>`。映射中的页面优先于默认页面，其他入口保持原样；例如替换 `Page.ACCOUNT` 后，原“游客阅读”入口不再显示。

模板内置的 `DemoGateway`、`LocalFeedback` 和内存账号仅用于演示：账号和会话随进程结束失效，验证码固定为 `270000`，不要使用真实密码。接入生产系统前，替换 `DemoGateway`、`StarterApplication` 中的插件配置以及消息/反馈实现；`ui-modules/` 中的业务页面可直接复用，也可按宿主产品替换。

## 验证边界

- 仓库内验证使用 `bash gradlew -p examples/starter :app:starterCheck` 与 `:app:assembleRelease`；CI 会核对 `GatewayTest`、`ReplacementTest` 的 JUnit XML 非空且零跳过、零失败、零错误。
- 设备测试 `ReaderTest` 覆盖游客阅读、收藏、历史、消息、设置、协议与调试默认关闭；执行前需准备 API 26 及以上设备。
- 模板默认 `CorePlugin(debug = false)`，不显示调试面板；公开坐标构建与独立复制后的真机构建不在本页自动执行。
