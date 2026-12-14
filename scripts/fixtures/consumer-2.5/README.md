# consumer-2.5 外部消费夹具

本夹具是 2.5 版本线的发布演练消费者：从候选仓库（本地 `mavenLocal` 或显式指定的
`-PduskRepository`）解析**两个真实发布坐标**，不依赖仓库内工程或处理器分类器。

## 坐标

| 制品 | 默认坐标 | 说明 |
|---|---|---|
| 主库 | `com.github.asasa868.DuskMVX:dusk:$duskVersion` | JitPack 模块坐标，仅主库 |
| UI（可选） | `com.github.asasa868.DuskMVX:ui:$duskVersion` | JitPack 模块坐标；`ui` 为 `dusk-ui` 的发布工件名，自动带同版本主库 |
| 仓库级（兼容写法） | `com.github.asasa868:DuskMVX:$duskVersion` | 2.5 起是聚合 POM：本体 265 字节空 jar，主库与 UI 以模块坐标传递进来；实测纯坐标声明可编译运行，但会连带 UI。写入后不能加 `@aar` 选择器 |

夹具默认验证前两种模块坐标（`verifySingleCoordinate` 会按 `@aar` 取归档，仓库级坐标没有 `@aar`）；
仓库级写法的编译兼容性单独用 `-PduskCoordinate=com.github.asasa868:DuskMVX:$duskVersion` 跑
`assembleDebug testDebugUnitTest` 验证，不启用归档取证任务。

`duskVersion` 默认取 `gradle.properties` 的 `2.5.0`，发布演练时由 `-PduskVersion` 覆盖；本地
`mavenLocal` 演练要显式传入候选仓库形态的坐标（见发布手册第 2 节）。
主库与 UI 的版本必须一致；UI 的 POM 对主库依赖由 Gradle 映射为主库的实际发布坐标，
夹具在编译期与 `verifySingleCoordinate` 中都会解析该传递依赖。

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

`consumer-2.0` 到 `consumer-2.4` 保留为已发布版本的历史消费记录。
