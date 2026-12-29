<!--
 @projectName DuskMVX
 @author Lzq
 @date : Created by Lzq on 2026/12/15 08:26
 @version 2.7.0
 @description: 晨读模板运行和整页替换

 与晨读模板和界面库源码同步维护。
-->

# 用晨读模板启动新项目

> 本文保留 2.7.0 晨读模板的运行与整页替换说明。2.10.0 起阅读业务不再随 `dusk-ui` 发布，模板自带同源业务模块副本 `examples/starter/ui-modules`，当前结构与迁移见[阅读业务内部模块](showcase/wanandroid/modules.md)和[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

[examples/starter](../examples/starter) 是一个可独立复制的 Android 应用工程，运行与复制说明见 [examples/starter README](../examples/starter/README.md)；默认通过复合构建联调仓库内的主库和界面库，模板内的 `ui-modules` 模块包含阅读业务源码，不依赖其他示例目录。使用 JDK 21、Android SDK 37.2 和 Build Tools 37.0.0，设备最低 API 26。

## 跑通第一条路径

1. 在仓库根目录执行 `bash gradlew -p examples/starter :app:starterCheck --configuration-cache --no-daemon --stacktrace`。它会运行单元测试、页面替换测试和 Lint，生成调试应用和测试 APK；再单独执行 `bash gradlew -p examples/starter :app:assembleRelease --configuration-cache --no-daemon --stacktrace`，避免两个变体同时占用打包内存。仓库中的 `gradlew` 是转发入口，`gradlew.local` 只用于显式本机模式；Windows 可使用 `gradlew.bat`。
2. 通过 `~/.wbuild/emu take` 领取设备后，用返回串口执行 `ANDROID_SERIAL=<租约返回串口> bash gradlew -p examples/starter :app:connectedDebugAndroidTest`，核对 `examples/starter/app/build/outputs/androidTest-results/connected` 中的 JUnit XML。手动体验可用 Android Studio 打开模板并运行 app。
3. 点“游客阅读”，打开“河畔清晨”，把离线网页加入收藏。返回书房，在收藏夹移除条目，再查看浏览历史、搜索和消息中心。设置中可切换深色模式，查看协议或提交本次运行内的反馈。
4. 通过“账号管理”用虚构账号注册，切换游客后再切回来。演示账号随进程结束失效。已注册账号可点“获取验证码”后使用一次 `270000`。请勿使用真实密码。接入生产系统前请替换演示网关和反馈接收端，详见[模块接入](dusk-2.7-modules.zh-CN.md)。

## 换掉整个登录页

在 `MainActivity` 中给 `Starter` 传入页面映射。映射中的页面优先于默认页面，其他入口保持原样。替换页收到导航回调。自定义登录成功时调用 `app.accounts.signIn` 更新会话，身份变化后书房会按用户重新加载。

<!-- snippet:begin id=starter.routes source=examples/starter/app/src/main/java/com/example/dusk/starter/MainActivity.kt -->
```kotlin
@Composable
internal fun Starter(app: StarterApplication, replacements: Map<Page, Replacement> = emptyMap()) {
    val sessions by app.accounts.sessions.collectAsState()
    val settings by app.settings.items.collectAsState()
    val receive = settings.first { it.id == "push" }.checked
    LaunchedEffect(receive) {
        if (receive) app.inbox.collectFrom(StarterPush())
    }
    DuskTheme(darkTheme = settings.first { it.id == "dark" }.checked) {
        Surface(Modifier.fillMaxSize()) {
            key(sessions.current?.id) {
                Reader(app, sessions.current, replacements)
            }
        }
    }
}
```
<!-- snippet:end id=starter.routes -->

下面的测试把默认账号页换成企业入口，并断言原游客按钮消失。其他路由同样可以替换，例如将 `Page.ARTICLE` 映射到自己的阅读器。

<!-- snippet:begin id=starter.replace source=examples/starter/app/src/test/java/com/example/dusk/starter/ReplacementTest.kt -->
```kotlin
val custom: Replacement = { Text("企业登录") }
compose.setContent { Starter(app, mapOf(Page.ACCOUNT to custom)) }
```
<!-- snippet:end id=starter.replace -->

## 复制到独立目录

独立构建时，复制模板目录及仓库根目录的 `gradle/wrapper`、`gradlew.local` 和 `gradlew.bat`，将 `gradlew.local` 更名为 `gradlew`（仓库中的 `gradlew` 是转发入口，`gradlew.local` 才是原生 Wrapper）；模板自带的 `ui-modules/` 已包含阅读业务模块副本，无需复制其他示例目录。在模板的 `gradle.properties` 写入 `duskVersion=2.11.5` 即可从 JitPack 解析同版主库和界面库。留空只在仓库内复合构建联调源码时使用；独立复制后不要留空，否则会尝试相对路径的复合构建。复制后请更改应用标识、命名空间、包名和清单，按项目需要配置发布签名。

`duskVersion` 是普通 Gradle 项目属性，按 Gradle 的优先级合并：命令行 `-P` 最高，其次是 `org.gradle.project.duskVersion` 系统属性与 `ORG_GRADLE_PROJECT_duskVersion` 环境变量，再次是用户目录 `~/.gradle/gradle.properties`，最后才是模板目录的 `gradle.properties`。用户目录或环境中留有同名属性时，即使模板没有声明版本，联调也会被切到公开坐标；联调源码前先确认这些位置没有定义，或用 `-PduskVersion=` 显式覆盖为空值。

2.10.0 起，晨读业务由模板自带的 `examples/starter/ui-modules` 承载（与 `examples/wanandroid/ui-modules` 同源副本），不再把 `com.lzq.dusk.ui.modules` 假设为已发布 API；通用组件与主题见 [dusk-ui 文档](ui/README.md)。
