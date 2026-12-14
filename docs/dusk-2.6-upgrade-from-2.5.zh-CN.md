# 从 2.5 升级到 2.6

**2.5 宿主保持原依赖写法，统一更新版本号即可。** JitPack 已提供 [2.6.0 正式版](release.md#260--2026-12-14)。

## 保留原有入口

| 现有依赖 | 升级方式 |
| --- | --- |
| `com.github.asasa868:DuskMVX` | 保留聚合入口。它的描述文件直接依赖同版 `dusk` 与 `ui`，配套空包不含实现。 |
| `com.github.asasa868.DuskMVX:dusk` | 继续只引入主库。需要界面组件时可增加同版 `ui`。 |
| `com.github.asasa868.DuskMVX:ui` | 继续传递引入同版主库。若同时显式声明两个模块，使用同一个版本变量。 |

原聚合写法可直接复用。演练通过 `-PduskVersion=2.6.0` 传入版本。若使用版本目录，只需修改相应的版本项。

<!-- snippet:begin id=consumer25.aggregate source=scripts/fixtures/consumer-2.5/build.gradle.kts -->
```kotlin
dependencies {
    implementation("com.github.asasa868:DuskMVX:$duskVersion")
}
```
<!-- snippet:end id=consumer25.aggregate -->

保持传递依赖开启。锁定 `@aar`、禁用传递依赖或手工复制归档的项目，参照[上一版升级指南](dusk-2.5-upgrade-from-2.4.zh-CN.md)核对依赖。2.4 仍可沿用普通仓库级依赖。

## 增量启用能力

- 原有初始化和页面无需改写。[崩溃恢复页](dusk-2.6-reliability.zh-CN.md)需要显式开启，诊断上报器由宿主提供。主线程和慢帧告警阈值默认均为零。已有分页可继续沿用，按需保存游标并调用 `restoreThrough`。
- [进阶组件、表单与品牌主题](dusk-2.6-ui.zh-CN.md)按页面引入。既有表单无需注册到新的控制器。使用骨架屏时留意系统关闭动画后的静态展示。
- 暮光阅读默认使用 `duskPublicCoordinate=com.github.asasa868:DuskMVX:2.6.0`。传入 `-PduskPublicCoordinate=` 可联调当前源码。验证入口为 `:core:verifyPublishedCoordinate`。已使用新接口的示例无法直接切回 2.5.0。

## 验证升级

使用公开版时，在仓库根运行 `bash scripts/fixtures/consumer-2.6/verify.sh https://jitpack.io`。

### 验证本地候选

在仓库根执行下列命令。第一步仅生成本地渠道形态。使用远程构建时，第二步须传入第一步输出的远端快照中 `dusk/build/reports/jitpack-repository` 的绝对路径。

```bash
JITPACK=true bash gradlew :dusk:verifyCandidate :dusk-ui:verifyCandidate --no-daemon --stacktrace
bash scripts/fixtures/consumer-2.6/verify.sh "$PWD/dusk/build/reports/jitpack-repository"
```

[升级演练](../scripts/fixtures/consumer-2.6/verify.sh) 固定 2.4 正式版的源码和测试、2.5 正式版的完整夹具。先跑 2.4 原断言与调试包，再分别用 2.5 聚合入口和双模块声明跑单测、调试包、发布包、依赖树、消费者规则与裁剪检查。对照 `build/reports/consumer-dependencies.txt` 中两个摘要和候选归档。远程构建的每轮报告位于各自快照下。

回退时先撤回使用 2.6 新接口的业务改动，再将同一组版本恢复为 2.5.0，重建调试包和混淆发布包。只改过版本的宿主可直接回退版本项。
