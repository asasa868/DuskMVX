# 发布执行手册

> 后续版本兼容与演进规则见[版本演进策略（已确认规划草案）](versioning-strategy.md)。

## 2.0 单制品发布（当前）

> 2.0–2.4 全程只发布唯一制品 `:dusk`，公开坐标为 `com.github.asasa868:DuskMVX:<版本>`（Maven Central 配置目标为 `io.github.asasa868:Dusk:<版本>`）。下面所有远端操作——提交、推送、打标签、JitPack 构建与 GitHub Release——都必须由负责人逐项授权；未授权前只允许本地候选与 mavenLocal 演练。

### 0. 前置检查

- 版本唯一来源是根 `gradle.properties` 的 `PUBLISH_VERSION`，必须与 `buildSrc/src/main/java/ProjectConfigs.kt` 的 `versionName` 一致；`verifyCandidate` 会拒绝不一致。
- 发布前必须在拟发布提交上通过：

      bash gradlew :dusk:testDebugUnitTest :dusk:lintDebug :dusk:assembleRelease :dusk:verifyPackageBoundaries :dusk:duskApiCheck :buildSrc:test
      bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate :core:testDebugUnitTest :app:assembleDebug :app:assembleRelease
      python3 -m unittest discover -s scripts/tests -p 'test_*.py'
      python3 scripts/doc_snippets.py --check

### 1. 候选制品校验

      bash gradlew :dusk:verifyCandidate
      JITPACK=true bash gradlew :dusk:verifyCandidate

候选仓库为 `dusk/build/candidate-repository`，校验报告为 `dusk/build/reports/candidate-validation.txt`。两条命令都必须通过：前者覆盖 Maven 形态（含 `.module`），后者覆盖 JitPack 形态（无 `.module`、无 KSP 分类器）。

### 2. 外部消费夹具与本地演练

先发布到本地 mavenLocal（单一坐标），再用夹具解析该坐标并构建 Debug 与 R8 Release：

      bash gradlew :dusk:publishReleasePublicationToMavenLocal \
        -PPUBLISH_GROUP_ID=com.github.asasa868 -PPUBLISH_ARTIFACT_ID=DuskMVX
      bash gradlew --project-dir scripts/fixtures/consumer-2.0 \
        testDebugUnitTest assembleDebug assembleRelease verifySingleCoordinate reportPomDependencies \
        verifyConsumerProguard verifyR8Trimming

证据固定在 `scripts/fixtures/consumer-2.0/build/`：

| 证据 | 路径 | 校验内容 |
| --- | --- | --- |
| 单坐标依赖报告 | `reports/consumer-dependencies.txt` | 只有一条 Dusk 坐标，无 1.x 归档、KSP 分类器、处理器或测试库；含实际 AAR 的 SHA-256 |
| POM 依赖树 | `reports/pom-dependencies.txt` | POM 声明依赖与宿主实际运行依赖树 |
| R8 裁剪 | `outputs/mapping/release/mapping.txt`、`usage.txt` | `com.lzq.dusk.testing` 0 条，未引用能力（SSE / WebSocket / CustomTabs）被裁剪，`Dusk` 门面保留 |
| 消费者混淆规则 | `proguard-rules.pro` | 无新增指令，AAR 自带 `DuskPlugin` 契约 |

发布门禁 `scripts/release_gate.py` 会在候选清单中绑定这些证据；篡改报告、映射或规则会直接失败。

### 3. 受控发布（待授权后执行）

1. 负责人授权后提交并推送拟发布提交。
2. 在 GitHub Actions 手动运行 `.github/workflows/release.yml`，`release_tag` 留空，仅验证候选。
3. 候选通过后再次运行，`release_tag` 填写与 `PUBLISH_VERSION` 匹配的标签（`2.0.0-rc01` 或 `v2.0.0-rc01`），经 `release` 环境人工审核。
4. 工作流校验候选、提交、版本、发布环境人工审核与标签保护规则后，创建同提交标签并触发 JitPack。
5. 门禁轮询 JitPack，确认版本、提交与单坐标 `.pom` / `.aar` / `-sources.jar` 均可下载后才创建 GitHub Release。
6. 记录公开 AAR 的 SHA-256，切换 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate` 与文档入口。
7. `2.0.0-rc01` 公开消费实测通过后，再按同样步骤发布正式 `2.0.0`；不要把 rc 与正式版混用同一标签。

### 4. 发布后校验

    release_version="$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)"
    python3 scripts/release_gate.py jitpack \
      --url "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/$release_version" \
      --commit "<同提交 SHA>" --tag "$release_version" \
      --artifact-url 'https://jitpack.io/com/github/asasa868/DuskMVX/{version}/DuskMVX-{version}.pom' \
      --artifact-url 'https://jitpack.io/com/github/asasa868/DuskMVX/{version}/DuskMVX-{version}.aar' \
      --artifact-url 'https://jitpack.io/com/github/asasa868/DuskMVX/{version}/DuskMVX-{version}-sources.jar'

外部消费夹具可用 `-PduskRepository=https://jitpack.io` 指向公开渠道复验同一单坐标；记录公开 AAR 的 SHA-256 后再更新文档与示例。

### 5. Maven Central（配置目标，未核验）

    bash gradlew :dusk:publishReleasePublicationToCentralRepository \
      -PallowRemotePublish=true -PsignRelease=true
    bash gradlew :dusk:centralManualUpload -PallowCentralStaging=true
    python3 scripts/release_gate.py central \
      --group io.github.asasa868 --artifact Dusk --version "$release_version" \
      --timeout 1800 --interval 30

2.0 的 Central 产物为 `.pom` / `.aar` / `-sources.jar` / `.module`，不再包含 `-ksp.jar`。凭据只从环境或本机 Gradle 属性读取，不写进仓库、不打印到日志。

### 6. 回退

迁移与回退步骤见 [1.7 → 2.0 迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md) 与 [回退 1.7.0 指南](dusk-2.0-rollback-to-1.7.zh-CN.md)。已发布版本不可覆盖，需要修复时发布新的补丁版本。

## 1.x 历史发布手册（已封版）

以下内容只描述 1.x（至 1.7.0 封版）的历史发布顺序，不代替 2.0 候选门禁；所有远端发布、标签和 Central 交接都需要单独授权。

## 当前渠道状态

- 1.5.2 为发布体验修复版：修复 JitPack 源码变体 404（仅 JitPack 构建关闭 Gradle Module Metadata），并让 JitPack 构建中的候选校验不再要求 `.module`；暮光阅读示例补充启动主题修复 API 26 启动崩溃；运行库与处理器产物、公开接口不变。1.5.1 因候选校验未通过未发布，由 1.5.2 取代。公开验证已通过：暮光阅读默认依赖与固定摘要已切至公开 1.5.2，构建机隔离目录验证了坐标解析、实际 AAR 摘要与 core 单测。

- 1.5.0 为暮光阅读版，交付暮光阅读独立示例与可点击用法模块，并移除四个独立消费者工程；Dawn 框架源码与公开接口相对 1.4.0 零改动，没有新增框架 API。公开消费者验证已通过，暮光阅读默认依赖及固定摘要已切至 1.5.0。

- 1.4.0 为 Compose 渐进接入版，交付页面示例、配方、ViewBinding 对照和独立消费者；Dawn 框架源码与公开接口相对 1.3.0 零改动，没有新增框架 API。公开消费者验证已通过，四条消费者默认依赖及固定摘要已切至 1.4.0；这四个独立消费者工程其后已在示例瘦身时移除，仓库内只保留暮光阅读。

- JitPack 公开版本为 `com.github.asasa868:DuskMVX:1.7.0`，处理器使用 `com.github.asasa868:DuskMVX:1.7.0:ksp`，不是独立模块坐标。1.5.2 起的公开安装不产出 `.module`（JitPack 关闭 GMM 的发布修复），GitHub Release 仍附带 CI 候选的 `.module`。
- **1.7.0 已于 2026-12-10 发布**，文档与示例覆盖面版；1.6.0 未单独发布，其分页与权限能力随 1.7.0 交付。暮光阅读默认依赖与固定摘要已切至公开 1.7.0。
- **1.5.2 已于 2026-12-10 发布**，发布体验修复版；暮光阅读默认依赖与固定摘要当时切至公开 1.5.2，`1.5.1` 标签因候选校验失败未产生公开产物，作为失败版本保留。
- **1.1.0 已于 2026-12-03 发布**，基于 1.0.1 兼容新增 Kotlin 核心与日志插件初始化；运行库与处理器共用版本。三个消费者当时经隔离构建与 API 31 真机验收切至 1.1.0，此项保留为历史记录。
- **1.5.0 已于 2026-12-08 发布**，交付暮光阅读独立示例与可点击用法模块；暮光阅读默认值已切至公开 1.5.0，Dawn 框架源码及接口相对 1.4.0 零新增。
- 1.4.0 于 2026-12-07 发布，交付 Compose 页面、配方与对照消费者；当时四条独立消费者默认值已切至公开 1.4.0，这些工程其后已在示例瘦身时移除，Dawn 框架源码及接口相对 1.3.0 零新增。
- 历史 1.1.0 的真机与插件验收保留原版本身份；1.5.0 的公开消费者与设备验证精确范围见[支持表](integration.md#已验证组合与已知限制)。
- Maven Central 的 `io.github.asasa868:Dusk:<候选版本>` 是配置目标，版本读取 `PUBLISH_VERSION`；当前未核验该渠道上传、解析和字节。下面 Central 命令是维护者操作步骤，不表示已执行或已发布。
- 各渠道独立验收；JitPack 已可用不等于 Central 已完成，也不需要等 Central 才能按 JitPack 真实坐标验证消费者。

## 0. 版本与前置检查

- 版本唯一来源是根 `gradle.properties` 的 `PUBLISH_VERSION`，必须与 `buildSrc/src/main/java/ProjectConfigs.kt` 的 `versionName` 一致；`verifyCandidate` 会拒绝不一致。
- 候选验证在拟发布提交上运行，`release_tag` 留空：

      bash gradlew :dawn:verifyCandidate

- 发布前必须通过：

      bash gradlew :dawn:testDebugUnitTest :dawn:lintDebug :dawn:dawnApiCheck \
        :auto-service-ksp:test :auto-service-ksp:checkKotlinAbi \
        :examples:modules:app:testDebugUnitTest :examples:modules:app:assembleDebug

## 1. Maven Central 签名发布

凭据只从环境或本机 Gradle 属性读取，不写进仓库、不打印到日志：

    export MAVEN_USERNAME='<Central Portal user token 用户名>'
    export MAVEN_PASSWORD='<Central Portal user token 密码>'
    export SIGNING_KEY='<ASCII-armored PGP 私钥>'
    export SIGNING_PASSWORD='<PGP 私钥口令>'

    bash gradlew :dawn:publishReleasePublicationToCentralRepository \
      -PallowRemotePublish=true -PsignRelease=true

上传完成后创建 USER_MANAGED 部署，正式发布仍在 Central Portal 人工确认：

    bash gradlew :dawn:centralManualUpload -PallowCentralStaging=true

## 2. 校验 Central 可消费产物

    release_version="$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)"
    python3 scripts/release_gate.py central \
      --group io.github.asasa868 --artifact Dusk --version "$release_version" \
      --timeout 1800 --interval 30

该命令会确认 `.pom`、`.aar`、`-ksp.jar`、`-sources.jar`、`.module` 均可下载，并校验 POM 坐标。记录实际 AAR 的 SHA-256，供文档和消费者切换使用：

    curl -fsSL -o "/tmp/Dusk-${release_version}.aar" \
      "https://repo1.maven.org/maven2/io/github/asasa868/Dusk/${release_version}/Dusk-${release_version}.aar"
    shasum -a 256 "/tmp/Dusk-${release_version}.aar"

## 3. 标签与 JitPack

优先使用 `.github/workflows/release.yml` 的受控入口创建同提交标签，不要在本地直接推送标签。JitPack 完成构建后，门禁会校验：

- API 返回的提交和版本与标签一致；
- `DuskMVX-<version>.pom`、`.aar`、`-ksp.jar` 均可下载。

JitPack 镜像会归一化版本号，命令使用 `{version}` 占位符由 API 返回值填充；标签必须匹配本次候选版本，例如 `1.1.0`，不能复用已发布的 `1.0.0` 或 `1.0.1`。

## 4. 切换文档和独立消费者

先选择实际可下载的渠道，并保存 POM、模块元数据、AAR、处理器与摘要。以 JitPack 1.5.0 为例，将 `examples/wanandroid` 复制到仓库外，在复制出的目录里用独立 Gradle 缓存运行以下复验命令（它的包装脚本没有可执行位，所以用 `bash gradlew`）。本轮另完成 R8 Release 构建与构建机 API 34 模拟器上的受控设备测试（完整重跑通过，第一次运行有一项挂起），精确范围见[1.5.0 验证记录](integration.md#已验证组合与已知限制)：

    bash gradlew :core:verifyPublishedCoordinate :core:testDebugUnitTest :app:assembleDebug

当前仅保留暮光阅读独立消费者，固定校验公开坐标与实际 AAR 摘要。[暮光阅读 README](../examples/wanandroid/README.md)记录其用法入口；该项目不接受本地候选参数。本地候选由发布流程复制 scripts/fixtures/consumer 验证，工作流传入 candidateVersion、candidateRepository、candidateAar，夹具比对实际消费归档并记录计算所得摘要。后续版本切换时，仍须先核验相应消费者的坐标、字节和非零行为测试，再更新默认版本、摘要与用户文档。发布包还须验证实际服务发现和回调；`assemble`、映射文件存在或相同摘要的 APK 均不能代替行为测试。若切换 Central，应重新使用 Central 坐标和该渠道独立核验的摘要，不能沿用 JitPack 摘要推断字节相同。

1.0.1 的源码元数据存在已知引用问题，1.5.0 复核仍存在：真实 `-sources.jar` 可下载，但 JitPack `.module` 的源码变体指向不存在的无分类器 `.jar`（1.5.0 实测 HTTP 404）。普通 AAR/KSP 消费已通过；手动附加源码和精确验证范围见[接入说明](integration.md#已验证组合与已知限制)。后续发布应遍历对外 `.module` 的每个变体文件并核验 URL、大小及摘要，不能只检查固定附件是否存在。

## 5. KSP 与 R8 复验

1.x 的 KSP 服务注册夹具已随 `:auto-service-ksp` 在 2.0 移除。2.0 的单坐标消费、R8 裁剪与消费者混淆规则验证统一走本文第 2 节的 `scripts/fixtures/consumer-2.0`，也可在 Windows 构建机用
`powershell -File scripts/Test-Consumer.ps1 -SourceRoot <仓库根>` 复跑；脚本默认从 `gradle.properties` 读取 `PUBLISH_VERSION`。夹具中的本地候选证据必须与公开坐标证据分列。

## 6. 使用方仓库提醒

当前公开 1.5.0 本体托管在 JitPack，即使其传递依赖来自 Google Maven 和 Maven Central，使用方仍需：

    google()
    mavenCentral()
    maven("https://jitpack.io")

只有 Central 对应坐标独立验证通过并完成消费者切换后，才可删除 JitPack 仓库。

## 7. 回滚与失败处理

- 候选或消费者失败：不创建标签；保留原始报告，修复后重新跑候选。
- Central 校验失败：在 Central Portal 丢弃 USER_MANAGED 部署，不创建标签。
- 标签已创建但 JitPack 未就绪：不要覆盖标签；修好后重跑受控发布任务，已有标签必须仍指向同一提交。
- 已发布版本不可覆盖；需要修复时发布新补丁版本。
