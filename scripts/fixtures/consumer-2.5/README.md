# consumer-2.5 外部消费夹具

本夹具是 2.5 版本线的发布演练消费者：从候选仓库（本地 `mavenLocal` 或显式指定的
`-PduskRepository`）解析**两个真实发布坐标**，不依赖仓库内工程或处理器分类器。

## 坐标

| 制品 | 默认坐标 | 说明 |
|---|---|---|
| 主库 | `com.github.asasa868.DuskMVX:dusk:$duskVersion` | JitPack 模块坐标，仅主库 |
| UI（可选） | `com.github.asasa868.DuskMVX:ui:$duskVersion` | JitPack 模块坐标；`ui` 为 `dusk-ui` 的发布工件名，自动带同版本主库 |
| 仓库级（兼容写法） | `com.github.asasa868:DuskMVX:$duskVersion` | 2.5 起是聚合 POM：本体 265 字节空 jar，主库与 UI 以模块坐标传递进来；实测纯坐标声明可编译运行，但会连带 UI。写入后不能加 `@aar` 选择器 |

默认直接声明两个模块。加上 `-PduskAggregate=true` 时只声明仓库级坐标，编译与运行类路径都必须解析到聚合入口和两个同版模块。归档取证始终从模块坐标取两个 AAR。两种模式均运行下方完整任务。

`duskVersion` 默认取 `gradle.properties` 的 `2.5.0`。用 `-PduskRepository` 指定候选仓库，见[发布手册](../../../docs/release.md)。

## 任务

```bash
bash gradlew --project-dir scripts/fixtures/consumer-2.5 \
  testDebugUnitTest assembleDebug assembleRelease verifySingleCoordinate reportPomDependencies \
  verifyConsumerProguard verifyR8Trimming
```

| 任务 | 证据 |
|---|---|
| `verifySingleCoordinate` | `build/reports/consumer-dependencies.txt`：主库与 UI 各一条坐标、两个 AAR 的 SHA-256 |
| `reportPomDependencies` | `build/reports/pom-dependencies.txt` 与 `build/reports/ui-pom-dependencies.txt` |
| `verifyConsumerProguard` | `build/reports/consumer-proguard.txt` |
| `verifyR8Trimming` | `build/outputs/mapping/release/mapping.txt`、`usage.txt`、`build/reports/r8-trimming.txt` |

当前门禁与历史演练的划分见[发布手册](../../../docs/release.md)：`consumer-2.0`、`consumer-2.1` 由 CI 源码兼容门禁运行，`consumer-2.4`、`consumer-2.5` 由发布候选门禁运行，2.6/2.7 为限版本历史演练。
