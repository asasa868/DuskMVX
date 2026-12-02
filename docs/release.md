# 1.0 发布执行手册

本文只描述维护者发布 1.0 的操作顺序，不代替候选门禁。所有远端发布、标签和 Central 交接都需要单独授权。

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

    python3 scripts/release_gate.py central \
      --group io.github.asasa868 --artifact Dusk --version 1.0.0 \
      --timeout 1800 --interval 30

该命令会确认 `.pom`、`.aar`、`-ksp.jar`、`-sources.jar`、`.module` 均可下载，并校验 POM 坐标。记录实际 AAR 的 SHA-256，供文档和消费者切换使用：

    curl -fsSL -o /tmp/Dusk-1.0.0.aar \
      https://repo1.maven.org/maven2/io/github/asasa868/Dusk/1.0.0/Dusk-1.0.0.aar
    shasum -a 256 /tmp/Dusk-1.0.0.aar

## 3. 标签与 JitPack

优先使用 `.github/workflows/release.yml` 的受控入口创建同提交标签，不要在本地直接推送标签。JitPack 完成构建后，门禁会校验：

- API 返回的提交和版本与标签一致；
- `DuskMVX-<version>.pom`、`.aar`、`-ksp.jar` 均可下载。

JitPack 镜像会归一化版本号，命令使用 `{version}` 占位符由 API 返回值填充；建议标签使用不带 `v` 的 `1.0.0`，与历史 `0.0.19` 至 `0.0.32` 一致。

## 4. 切换文档和两个独立消费者

Central 产物可下载后，再用显式参数验证 1.0.0，不提前修改仓库默认值：

    bash gradlew -p examples/quick-start :app:verifyPublishedCoordinate \
      :app:testDebugUnitTest :app:assembleDebug \
      -PpublishedVersion=1.0.0 \
      -PpublishedCoordinate=io.github.asasa868:Dusk \
      -PpublishedSha256=<上一步记录的 SHA-256>

    bash gradlew -p examples/gradual-integration :app:verifyPublishedCoordinate \
      :app:testDebugUnitTest :app:assembleDebug \
      -PpublishedVersion=1.0.0 \
      -PpublishedCoordinate=io.github.asasa868:Dusk \
      -PpublishedSha256=<上一步记录的 SHA-256>

通过后再把两个 `app/build.gradle.kts` 的默认坐标、版本和 SHA 改为 1.0.0，并同步更新 `README.md`、`docs/integration.md` 的公开版本描述。未完成这一步前，仓库默认仍验证 0.0.32，这是有意的分层，不是遗漏。

## 5. KSP 与 R8 复验

消费者夹具会同时验证 KSP 服务注册和 release 混淆保留：

    powershell -File scripts/Test-Consumer.ps1 \
      -SourceRoot <仓库根> \
      -CandidateRepository <仓库根>/dawn/build/candidate-repository \
      -WorkRoot <新的隔离目录> \
      -CandidateVersion 1.0.0

`verifyR8Retention` 会检查 release 的 `mapping.txt` 仍包含 `FixtureLifecycle`，防止 `BaseApplicationLifecycle` 的 `ServiceLoader` 实现被裁掉。

## 6. 使用方仓库提醒

1.0 的 Dawn 运行时依赖已全部来自 Google Maven 与 Maven Central，Toast 已改为框架内置的 `ToastUtils`，不再需要 JitPack 仓库。使用方只需：

    google()
    mavenCentral()

旧标签 `com.github.asasa868:DuskMVX:0.0.32` 仍托管在 JitPack，验证旧版本时才需要保留 JitPack。

## 7. 回滚与失败处理

- 候选或消费者失败：不创建标签；保留原始报告，修复后重新跑候选。
- Central 校验失败：在 Central Portal 丢弃 USER_MANAGED 部署，不创建标签。
- 标签已创建但 JitPack 未就绪：不要覆盖标签；修好后重跑受控发布任务，已有标签必须仍指向同一提交。
- 已发布版本不可覆盖；需要修复时发布新补丁版本。
