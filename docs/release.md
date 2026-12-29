# 发布执行手册

> 版本兼容与演进规则见[版本演进策略](versioning-strategy.md)。

DuskMVX 2.5 起同一版本线发布两个制品。已核验 JitPack 正式标签 `2.11.5` 的两个模块与聚合入口，后续版本须按各自标签重新核验。

| 写法 | 坐标 | 实际内容 |
|---|---|---|
| 仓库级（2.4 及以前同款，仍可用） | `com.github.asasa868:DuskMVX:<版本>` | 聚合 POM：本体为空 JAR，主库与 UI 以模块坐标作为传递依赖进入类路径 |
| 仅主库 | `com.github.asasa868.DuskMVX:dusk:<版本>` | `dusk` AAR |
| 仅 UI（自动带主库） | `com.github.asasa868.DuskMVX:ui:<版本>` | `ui` AAR+ 同版本主库 |

两个制品共用 `PUBLISH_VERSION` 且同时发布；UI 的 POM 以 `api` 依赖指向同版本主库坐标。Maven Central 目标为 `io.github.asasa868:Dusk` 与 `io.github.asasa868:Dusk-ui`；2.4 及以前只有 `:dusk` 单制品。

> **2.5 的 JitPack 行为变化**：仓库级坐标因多模块发布变成聚合 POM。老宿主只改版本号仍能编译运行——已用真实 Gradle 实测：
> `implementation("com.github.asasa868:DuskMVX:<sha>")` 解析出空 jar + `dusk`、`ui` 两个 AAR，16 个消费用例通过。
> 代价是会连带引入 `ui` 制品及其 Compose 依赖；只需要主库时改用 `com.github.asasa868.DuskMVX:dusk:<版本>`。
> 注意仓库级坐标不能再加 `@aar` 选择器（`.aar` 返回 404），依赖声明写纯坐标即可。Maven Central 目标坐标不变。

所有远端操作——提交、推送、打标签、JitPack 构建与 GitHub Release——都必须由负责人逐项授权；未授权前只允许本地候选与 mavenLocal 演练。

## 一、前置条件

- 版本唯一来源是根 `gradle.properties` 的 `PUBLISH_VERSION`，必须与 `buildSrc/src/main/java/ProjectConfigs.kt` 的 `versionName` 一致；`verifyCandidate` 会拒绝不一致。
- 拟发布提交上必须通过：

```bash
bash gradlew :dusk:testDebugUnitTest :dusk:lintDebug :dusk:assembleRelease \
  :dusk:verifyPackageBoundaries :dusk:duskApiCheck \
  :dusk-ui:testDebugUnitTest :dusk-ui:lintDebug :dusk-ui:assembleRelease \
  :dusk-ui:verifyPackageBoundaries :dusk-ui:duskApiCheck :buildSrc:test
bash gradlew :dusk:testReleaseUnitTest :dusk-ui:testReleaseUnitTest \
  :dusk-ui:exportDesignTokens :dusk-ui:checkDesignTokens
bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate
bash gradlew -p examples/wanandroid -PduskPublicCoordinate= :core:verifyPublishedCoordinate \
  :core:testDebugUnitTest :app:testDebugUnitTest :ui-modules:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease :app:lintDebug
python3 scripts/check_ui_boundaries.py
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
python3 scripts/doc_snippets.py --check
python3 scripts/check_translations.py
python3 scripts/check_visual_baselines.py
```

受控工作流的候选作业还会在合规输入生成后运行 `python3 scripts/check_page_alignment.py`，并单独执行 `examples/starter` 的 `starterCheck` 与 Release 组装；候选门禁与 `ci.yml` 的必跑检查保持同一入口，不得只依赖提交前的 CI 结果。

- 仓库管理员须为 `release` 环境设置必要审核人，并配置覆盖全部标签与当前仓库、无排除项且处于启用状态的标签规则集。门禁按仓库所有者类型核验形态（策略文件须附带 `repository.fullName` 与 `repository.ownerType`）：组织仓库只接受形态 A，个人仓库接受形态 A 或形态 B。
  - **形态 A（组织仓库必须采用）**：规则集拦截 `creation`，至多允许单一 `Integration`（仅 GitHub Actions 应用，固定集成 ID `15368`）以 `always` 模式绕过；其他 GitHub App、管理员角色、组织管理员或团队等人工绕过均被拒绝。
  - **形态 B（仅个人仓库，本仓库自 2.1.0 起采用）**：GitHub 拒绝为个人仓库配置 GitHub Actions 应用旁路，实测 `PUT /repos/asasa868/DuskMVX/rulesets/28561889` 返回 422（`Actor GitHub Actions integration must be part of the ruleset source or owner organization`）。因此规则集不拦截 `creation`，但必须同时保护 `deletion` 与 `update`（标签不可删除、不可移动），旁路至多一个 GitHub Actions 应用或 `RepositoryRole` 且必须为 `always`。标签创建改由发布门禁控制：候选证据、`release` 环境人工审核与 `authorize-tag` 的版本/提交校验。自 2.1.0 起本仓库采用这一形态；2.0 及以前「停用规则集→创建标签→恢复规则集」的恢复流程仅作历史记录。
  - 规则集 `conditions` 只允许 `ref_name` 与 `repository_name`。组织级继承的规则集若声明 `repository_name`，其 `include` 必须以 `~ALL`、当前仓库名（不含所有者）或命中当前仓库名的 fnmatch 模式覆盖本仓库，且 `exclude` 不得命中或含无法判定的条目；按 `repository_id`、`repository_property` 等方式定位的规则集无法由策略文件核实，一律视为不满足。
- 工作流通过接口校验实际策略，未配置或形态不符则失败。发布使用的自动化仍须具备该规则允许的标签创建权限；权限不足时保留失败，不关闭保护，也不改用未审核凭据。

## 二、发布步骤

### 1. 校验两个制品

`:dusk:verifyCandidate` 自动执行 `:dusk-ui:verifyCandidate`。两者分别检查归档、源码包、POM、哨兵、依赖边界和接口基线，再核对界面库的主库依赖。两种形态都必须通过。在同一工作目录重复执行会重建候选仓库，切换形态前保存报告与制品。受控工作流先验渠道形态，最后用 Maven 形态生成发布附件。

```bash
bash gradlew :dusk:verifyCandidate
JITPACK=true bash gradlew :dusk:verifyCandidate
```

| 形态 | 坐标与证据 |
|---|---|
| Maven | `io.github.asasa868:Dusk` 与 `io.github.asasa868:Dusk-ui` 各有 AAR、POM、源码包和 `.module` |
| JitPack | `com.github.asasa868.DuskMVX:dusk` 与 `com.github.asasa868.DuskMVX:ui` 各有 AAR、POM 和源码包，禁止 `.module` 和 `-ksp.jar` |

每个模块的 `build/candidate-repository` 只包含本模块制品，报告位于 `build/reports/candidate-validation.txt`；重建前上一轮候选目录经 `buildSrc` 的 `BuildRecycle` 送入系统回收站，回收不可用时任务失败并保留目录。渠道形态还在 `dusk/build/reports/jitpack-repository` 放入两个模块和本地模拟的仓库级聚合 POM、空 JAR。聚合 POM 必须直接依赖两个同版 AAR。模拟入口仅供演练，正式入口由 JitPack 生成。

### 2. 外部消费与升级演练

在同一构建环境执行下列命令。使用构建机转发时直接沿用仓库的 `bash gradlew`，不要为了默认隔离额外设置 `WBUILD_ROOT`：每次构建会在远端根下生成唯一快照目录并回传至 `build/wbuild/<snapshot>/`；只有在确实需要指定独立远端根时才显式设置，并先确认未被其他会话占用。把 `repository` 换成渠道候选快照里的绝对仓库路径。旧宿主保留原依赖声明。新版夹具先仅声明聚合入口，确认类路径包含三个坐标，再直接声明两个模块，保留最终双坐标报告。

```bash
version="$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)"
repository="$PWD/dusk/build/reports/jitpack-repository"
bash gradlew -p scripts/fixtures/consumer-2.4 -PduskVersion="$version" \
  -PduskRepository="$repository" testDebugUnitTest assembleDebug
for aggregate in true false; do
  bash gradlew -p scripts/fixtures/consumer-2.5 -PduskVersion="$version" \
    -PduskRepository="$repository" -PduskAggregate="$aggregate" \
    testDebugUnitTest assembleDebug assembleRelease verifySingleCoordinate \
    reportPomDependencies verifyConsumerProguard verifyR8Trimming
done
```

当前门禁与历史演练分开维护：`ci.yml` 的 `consumer` 作业把当前 `PUBLISH_VERSION` 发布到 `mavenLocal`，运行 `consumer-2.0`、`consumer-2.1`（源码兼容门禁）；`release.yml` 的候选作业运行 `consumer-2.4`、`consumer-2.5`（候选门禁，2.5 覆盖聚合/双模块两种模式）。`consumer-2.2`、`consumer-2.3` 当前未被工作流直接运行；`consumer-2.6`、`consumer-2.7` 的 `verify.sh` 分别限定 `2.6.*`、`2.8.*`，属于历史限版本演练。2.5 的主要证据位于 `scripts/fixtures/consumer-2.5/build/`。

| 证据 | 路径 | 校验内容 |
| --- | --- | --- |
| 双坐标依赖报告 | `reports/consumer-dependencies.txt` | 主库与 UI 各一条坐标，无 1.x 归档、KSP 分类器、处理器或测试库；含两个实际 AAR 的 SHA-256。UI POM 的主库依赖是 `com.github.asasa868.DuskMVX:dusk`（JitPack 模块形态），版本必须一致且真实解析 |
| POM 依赖树 | `reports/pom-dependencies.txt` | 主库 POM 声明依赖与宿主实际运行依赖树 |
| UI POM 依赖树 | `reports/ui-pom-dependencies.txt` | UI POM 声明依赖；主库依赖版本必须与消费版本一致，且不得引入 media3/camera/icons-extended |
| R8 裁剪 | `outputs/mapping/release/mapping.txt`、`usage.txt` | `com.lzq.dusk.testing` 0 条，未引用能力（SSE / WebSocket / CustomTabs）被裁剪；`Dusk` 门面被 R8 内联后移除，不作为对照；对照项是映射到真实类名的 `com.lzq.dusk.` 框架类 |
| 消费者混淆规则 | `proguard-rules.pro` | 无新增指令，AAR 自带 `DuskPlugin` 契约与 `work` Worker 保留 |
| 2.1 新增依赖 | `consumer-2.1/build/reports/pom-dependencies.txt` | POM 声明 `androidx.work:work-runtime-ktx`，消费端可见 |

发布门禁 `scripts/release_gate.py` 会在候选清单中绑定这些证据；篡改报告、映射或规则会直接失败。

候选还保存启动基准的原始 JSON、JUnit、被测 APK 与 Release APK。`reports/performance/evidence.json` 记录本次候选提交和双库 AAR 的 SHA-256。写入和复验候选清单时均重新核对文件摘要与性能预算，缺失报告或摘要不一致时停止发布。CI 与发布候选的 Gradle 命令仅在失败摘要的末层原因均为 Maven Central 下载返回 HTTP 429 时重试，间隔 15 秒和 45 秒。混合故障或其他失败直接返回退出码。

### 3. 受控发布

1. 负责人授权后提交并推送拟发布提交。
2. 在 GitHub Actions 手动运行 `.github/workflows/release.yml`，`release_tag` 留空，仅验证候选。候选作业包含设备回归、候选产物检查、外部消费验证与候选清单绑定。
3. 候选通过后再次运行，`release_tag` 填写与 `PUBLISH_VERSION` 完全一致的标签（版本号本身，例如 `2.11.0`；不接受 `v` 前缀或其他别名——JitPack 以标签名作为构建版本传入 `PUBLISH_VERSION`，带前缀会导致版本约束校验失败），经 `release` 环境人工审核。
4. 工作流校验候选、提交、版本、发布环境人工审核与标签保护规则后，创建同提交标签并触发 JitPack。
5. 门禁轮询 JitPack，核对版本、提交、模块清单及聚合 POM 的两个同版直接依赖。两个模块的 AAR 和源码包须与候选附件的 SHA-256 一致，模块 POM 仅归一化约定的渠道坐标及制品名称，并在 JitPack 渠道忽略其注入的 `inceptionYear` 元数据，其余字段严格比对。任一不符立即失败。构建进行中、网络错误和 404、408、425、429、5xx 可继续轮询。验证通过后，工作流通过草稿先上传已核对的八个候选附件，再公开 Release，禁止更新已有正式 Release。
6. 记录主库与 UI 公开 AAR 的 SHA-256，切换 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`（及按需引入的 UI 坐标）与文档入口。
7. 预发布版本公开消费实测通过后，再按同样步骤发布正式版本；不要把预发布版本与正式版混用同一标签。

外部 JitPack 可能直接监听标签，标签后的检查无法阻止它提前开始构建；受控入口把候选检查与人工授权安排在创建标签之前。个人仓库形态下远端规则集不拦截创建，其他具备写权限的入口仍可自行创建标签，因此不得声称所有标签路径已被阻断；未经远端策略核验，也不得把受控入口的校验等同于全局约束。

## 三、发布后校验

```bash
release_version="$(sed -n 's/^PUBLISH_VERSION=//p' gradle.properties)"
python3 scripts/release_gate.py jitpack \
  --url "https://jitpack.io/api/builds/com.github.asasa868/DuskMVX/$release_version" \
  --commit "<同提交 SHA>" --tag "$release_version" \
  --root candidate-evidence --manifest candidate-evidence/manifest.json
```

外部消费夹具可用 `-PduskRepository=https://jitpack.io` 指向公开渠道复验同一双坐标：

```bash
bash gradlew -p scripts/fixtures/consumer-2.4 -PduskVersion="$release_version" \
  -PduskRepository=https://jitpack.io testDebugUnitTest assembleDebug
for aggregate in true false; do
  bash gradlew -p scripts/fixtures/consumer-2.5 -PduskVersion="$release_version" \
    -PduskRepository=https://jitpack.io -PduskAggregate="$aggregate" \
    testDebugUnitTest assembleDebug assembleRelease verifySingleCoordinate \
    reportPomDependencies verifyConsumerProguard verifyR8Trimming
done
```

`consumer-2.6` / `consumer-2.7` 的 `verify.sh` 仅用于各自限版本历史演练，不替代当前候选和公开渠道的 `consumer-2.4` + `consumer-2.5` 复验。

分别对照两个模块公开 AAR、源码包与候选的 SHA-256，确认 POM 依赖、缺失的 `.module` 与无 KSP 分类器符合渠道约定，再更新文档与示例。各渠道独立验收：JitPack 可用不等于 Maven Central 已完成。

## 四、Maven Central（配置目标，未核验）

保留同提交受控构建的完整 `candidate-evidence` 目录。签名候选的两个模块均运行 `verifyCandidateSignatures`，验证各自 AAR、POM、源码包和 `.module` 的分离签名。常规 CI 和 JitPack 候选不启用签名。

签名环境须具备 Python 3 与 GnuPG。设置 `RELEASE_GPG_KEYRING` 指向用 `gpg --export <完整主钥指纹> > release-trusted.gpg` 从独立可信来源导出的**二进制公钥环**，并将独立核对过的完整主钥指纹设为 `RELEASE_GPG_FINGERPRINT`。验签可接受可信主钥下的有效签名子钥。Windows 默认使用 `python`，其他平台默认使用 `python3`。可用 `RELEASE_PYTHON` 指定执行文件。缺任一配置、缺 GnuPG、缺签名或签名无效均停止。签名候选使用 `-PsignRelease=true` 和发布密钥配置。

按原有授权创建 USER_MANAGED 部署后，从 Portal 获取部署 UUID。使用 `MAVEN_USERNAME`、`MAVEN_PASSWORD` 提供同命名空间的 Portal 令牌。在人工放行前执行这里的 staging 校验，确认输出的部署 UUID 与 Portal 中将放行的 UUID 一致。门禁要求部署为 `VALIDATED` 且恰好含同版双库，逐字节对照八个候选附件，并验证八份分离签名。验签脚本只读取部署，不执行放行。

```bash
bash gradlew :dusk:publishReleasePublicationToCentralRepository \
  :dusk-ui:publishReleasePublicationToCentralRepository \
  -PallowRemotePublish=true -PsignRelease=true
bash gradlew :dusk:centralManualUpload -PallowCentralStaging=true
python3 scripts/signature_gate.py staging \
  --root candidate-evidence --manifest candidate-evidence/manifest.json \
  --commit "<同提交 SHA>" --version "$release_version" --deployment "<Portal 部署 UUID>"
```

验签通过后，按已有授权在 Portal 人工放行该 UUID。公开渠道可解析性检查在放行后执行。

```bash
python3 scripts/release_gate.py central \
  --group io.github.asasa868 --artifact Dusk --version "$release_version" \
  --timeout 1800 --interval 30
python3 scripts/release_gate.py central \
  --group io.github.asasa868 --artifact Dusk-ui --version "$release_version" \
  --timeout 1800 --interval 30
```

2.5 起 Central 目标为两个制品：`io.github.asasa868:Dusk` 与 `io.github.asasa868:Dusk-ui`，各自 `.pom` / `.aar` / `-sources.jar` / `.module`。2.0 起不再包含 `-ksp.jar`。凭据只从环境或本机 Gradle 属性读取，不写进仓库、不打印到日志。Central 的上传、解析与产物字节目前均未核验。

## 五、回滚与失败处理

- 候选或消费者失败：不创建标签；保留原始报告，修复后重新跑候选。
- Central 校验失败：在 Central Portal 丢弃 USER_MANAGED 部署，不创建标签。
- 标签已创建但 JitPack 未就绪：不要覆盖标签；修好后重跑受控发布任务，已有标签必须仍指向同一提交。
- 已发布版本不可覆盖；需要修复时发布新的补丁版本。
- 使用方回退到 1.7.0 的操作步骤见[从 2.0 回退到 1.7.0 指南](dusk-2.0-rollback-to-1.7.zh-CN.md)。

## 六、渠道记录

当前公开版本见 [2.11.5 发布与验证记录](#2115--2026-12-29)。

### 2.0.0 — 2026-12-11

- 公开坐标 `com.github.asasa868:DuskMVX:2.0.0`（JitPack）；发布于 2026-12-11T09:00:41Z，标签 `2.0.0` 指向提交 `ecce463`。
- 发布前以同提交候选通过全部门禁：持续集成（library / examples / consumer）与发布工作流的候选作业均通过，含 Android 17（API 37.2）设备回归。
- 公开 AAR SHA-256：`9b8e782f6c2117d7fb48d46c324b703e58d28c84d9d7fb3765bf056ea114c78c`（567949 字节）；`-sources.jar` 120938 字节，二者与 JitPack 逐字节一致；JitPack 不提供 `.module`（HTTP 404），消费端回退到 POM；POM 27 条直接依赖与候选一致。
- 暮光阅读默认依赖已切至公开 `2.0.0`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.1.0 — 2026-12-12

- 公开坐标 `com.github.asasa868:DuskMVX:2.1.0`（JitPack）；发布于 2026-12-11T16:46:44Z（北京时间 2026-12-12 00:46），标签 `2.1.0` 指向提交 `5574108`。
- 发布前以同提交候选通过全部门禁：持续集成（library / examples / consumer）与发布工作流的候选作业均通过，含 Android 17（API 37.2）设备回归。
- 公开 AAR SHA-256：`781ddd0f9f338404bc97de4f963d0d84172cdc2c33a183c8b099d85a4a3d7f80`（733418 字节）；`-sources.jar` 174008 字节，SHA-256 `1c5f73e514094011c723b63c77e922a5ef7e620e81f04cee653380ac66860653`；二者与 JitPack 逐字节一致；JitPack 不提供 `.module`（HTTP 404），消费端回退到 POM；POM 28 条直接依赖与候选一致。
- 本轮为标签规则集新形态（保护删除 / 更新、不拦截创建）下的首次发布，标签创建一次通过，未走恢复流程。
- 暮光阅读默认依赖已回填公开 `2.1.0`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.2.0 — 2026-12-12

- 公开坐标 `com.github.asasa868:DuskMVX:2.2.0`（JitPack）；发布于 2026-12-11T23:56:24Z（北京时间 2026-12-12 07:56），标签 `2.2.0` 指向提交 `a5f21c0`。
- 发布前以同提交候选通过发布工作流的候选作业：唯一制品编译、单测、Lint、包边界与接口基线，示例 Debug / R8 / 单测，Android 17（API 37.2）设备回归，`consumer-2.2` 外部消费夹具（单测、Debug、R8 Release、单坐标、POM 依赖、消费者混淆规则与 R8 裁剪），候选清单绑定提交与 AAR SHA-256（运行 [48898020024](https://github.com/asasa868/DuskMVX/actions/runs/48898020024)）。
- 公开 AAR SHA-256：`532d71a31030d1ca1bf2414aaf23a80f07aef9bb40256a0e66b74e9e7a8bf685`（1014395 字节）；`-sources.jar` 221500 字节，SHA-256 `57c0134c3ced52fc8f78e2ed242b5a619a81783a87d9060447624e7d4a47791c`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 35 条直接依赖与候选一致。Release 附件归档候选 `pom`（8627 字节）与 `module`（13125 字节）。
- 标签规则集新形态（保护删除 / 更新、不拦截创建）下标签一次创建成功，未走恢复流程。
- 变更范围与升级要点见[2.1 → 2.2 升级指南](dusk-2.2-upgrade-from-2.1.zh-CN.md)：Navigation 3 强类型导航与分栏、深链、H5 一等目的地、后端路由配置与页面指令、凭据登录与生物识别、系统 Photo Picker、逐应用语言列表；2.1 公开 API 零删除。用法见[2.2 导航、H5、后端路由与认证](dusk-2.2-navigation-auth.zh-CN.md)。
- 暮光阅读默认依赖已回填公开 `2.2.0`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.3.0 — 2026-12-12

- 公开坐标 `com.github.asasa868:DuskMVX:2.3.0`（JitPack，唯一制品不变）；发布于 2026-12-12T12:34:23Z（北京时间 2026-12-12 20:34），标签 `2.3.0` 指向提交 `2109e58a302ade845fb0b02e22f42778ad5a52a8`。
- 发布前以同提交候选通过发布工作流的候选作业：唯一制品编译、单测、Lint、包边界与接口基线，示例 Debug / R8 / 单测，Android 17（API 37.2）设备回归，`consumer-2.3` 外部消费夹具（单测、Debug、R8 Release、单坐标、POM 依赖、消费者混淆规则与 R8 裁剪），候选清单绑定提交与 AAR SHA-256（运行 [48971483661](https://github.com/asasa868/DuskMVX/actions/runs/48971483661) attempt 2；首轮 Maven Central 429，重跑通过）。
- 公开 `Dusk-2.3.0.aar` 1160357 字节，SHA-256 `e612ed2cca106a25d55dbbb8ab9ef7b33a27386a61680878d1c182bfe76475dd`；`Dusk-2.3.0-sources.jar` 272042 字节，SHA-256 `fa842215447922cedb2069c703528588647ae1549e2089614ebd1697f2bd6775`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 49 条直接依赖与候选一致（JitPack 将 POM 坐标改写为 `io.github.asasa868:Dusk`，属预期）。Release 附件归档 `Dusk-2.3.0.module`（15619 字节）与 `Dusk-2.3.0.pom`（11208 字节）。
- 标签规则集新形态（保护删除 / 更新、不拦截创建）下标签一次创建成功，未走恢复流程。
- 变更范围与升级要点见[2.2 → 2.3 升级指南](dusk-2.3-upgrade-from-2.2.zh-CN.md)：新增 `com.lzq.dusk.media` 播放套件与 `com.lzq.dusk.camera` 相机套件，`navigation` / `auth` / `media` / `work` / `camera` 五个能力包按功能拆分子包（119 条类型 + 6 条顶层函数 FQCN 变更，详见[2.2 → 2.3 包结构映射](dusk-2.3-package-mapping.zh-CN.md)）。用法见[2.3 媒体播放与相机能力](dusk-2.3-media-camera.zh-CN.md)。
- 暮光阅读默认依赖已回填公开 `2.3.0`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.3.1 — 2026-12-12

- 公开坐标 `com.github.asasa868:DuskMVX:2.3.1`（JitPack，唯一制品不变）；发布于 2026-12-12T16:29:35Z（北京时间 2026-12-13 00:29），标签 `2.3.1` 指向提交 `d483513d14b0b5c0a53e1f649f6998c57d112d24`；GitHub Release 已发布（非草稿、非预发布）。
- 发布前以同提交候选通过发布工作流的候选作业：唯一制品编译、单测、Lint、包边界与接口基线，示例 Debug / R8 / 单测，Android 17（API 37.2）设备回归，`consumer-2.3` 外部消费夹具（运行 [48994890483](https://github.com/asasa868/DuskMVX/actions/runs/48994890483)）。
- 公开 `Dusk-2.3.1.aar` 1189679 字节，SHA-256 `b0f55d2d1cdb776d5e2db68edc7688e02e76505371eb24369000693df57c08bf`；`Dusk-2.3.1-sources.jar` 282654 字节，SHA-256 `c44d18719e74c680932b2721288145f338b3036188df88bac33f8c652453b5c7`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 49 条直接依赖与候选一致（JitPack 将 POM 坐标改写为 `io.github.asasa868:Dusk`，属预期）。Release 附件归档 `Dusk-2.3.1.module`（15619 字节）与 `Dusk-2.3.1.pom`（11208 字节）。
- 标签一次创建成功，未走恢复流程。
- 变更范围：12 项依赖刷新（Kotlin 2.5.0、KSP 2.3.15、Compose BOM 2026.12.00、kotlinx-serialization 1.13.0、Tink 1.24.0、androidx-webkit 1.18.0、androidx-browser 1.10.0、Retrofit 3.0.0、Hilt 2.61、uiautomator 2.4.1、Coil3 3.7.0、Gradle 9.9.4）与 19 项缺陷修复（P1 7 项、P2 11 项、P3 1 项；评审清单中 Room 的 Builder 参数一项被重复提出，只计一次），详见 [CHANGELOG](../CHANGELOG.md)。
- 暮光阅读默认依赖已回填公开 `2.3.1`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.3.2 — 2026-12-12

- 公开坐标 `com.github.asasa868:DuskMVX:2.3.2`（JitPack，唯一制品不变）；发布于 2026-12-12T20:00:08Z（北京时间 2026-12-13 04:00），标签 `2.3.2` 指向提交 `cde8f84558596c26bd712c9714d345b17eafe17f`；GitHub Release 已发布（非草稿、非预发布），见 https://github.com/asasa868/DuskMVX/releases/tag/2.3.2 。
- 发布前以同提交候选通过发布工作流的候选与发布两个作业：唯一制品编译、单测、Lint、包边界与接口基线，examples 复合构建，`consumer-2.3` 外部消费夹具（运行 [49015730638](https://github.com/asasa868/DuskMVX/actions/runs/49015730638)）；release 作业经人工审核后创建标签、轮询 JitPack 通过并创建 Release。
- 公开 `Dusk-2.3.2.aar` 1190278 字节，SHA-256 `a350e68578a55e4bc680cf7c4d0bd5511d27f574a5bac3a1e608d7faba020c24`；`Dusk-2.3.2-sources.jar` 283149 字节，SHA-256 `5d8f0f7e8d6b118d1c9e763a97388dfd04e1595a27cbb08473e5d9ccee53da6a`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 直接依赖 49 条与候选一致（JitPack 将 POM 坐标改写为 `io.github.asasa868:Dusk`，属预期）。Release 附件归档 `Dusk-2.3.2.module`（15619 字节）与 `Dusk-2.3.2.pom`（11208 字节）。
- 标签一次创建成功，未走恢复流程。
- 变更范围：2 项 P2 缺陷修复——网络成功码集合在配置边界冻结；阿拉伯语等 RTL 语言在 Compose 层随 `appLocales` 切换布局方向（示例清单声明 `android:supportsRtl`，语言与外观文档同步），详见 [CHANGELOG](../CHANGELOG.md)。
- 暮光阅读默认依赖已回填公开 `2.3.2`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.4.0 — 2026-12-14

- 公开坐标 `com.github.asasa868:DuskMVX:2.4.0`（JitPack，唯一制品不变）；发布于 2026-12-13T18:17:45Z（北京时间 2026-12-14 02:17），标签 `2.4.0` 指向提交 `7fb7c7f298fc07b6ec153b040f4e72defe160839`；GitHub Release 已发布（非草稿、非预发布），见 https://github.com/asasa868/DuskMVX/releases/tag/2.4.0 。
- 发布前以同提交候选通过发布工作流的候选与发布两个作业：唯一制品编译、单测、Lint、包边界与接口基线，examples 复合构建，`consumer-2.4` 外部消费夹具（运行 [49141695455](https://github.com/asasa868/DuskMVX/actions/runs/49141695455)）；release 作业经人工审核后创建标签、轮询 JitPack 通过并创建 Release。
- 公开 `Dusk-2.4.0.aar` 1458030 字节，SHA-256 `f5e80a2ef291856dcbfed2e98a400cb58d58be1ca6e582e14379c9e5c2bf066d`；`Dusk-2.4.0-sources.jar` 352186 字节，SHA-256 `9817f7430a23d739df556e8fd41e20898a81ab01a13403d0d30dc80fb957cd6e`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 依赖 51 条（50 条直接依赖 + 1 条 Compose BOM 受管导入）与发布附件、仓库内候选三者一致（JitPack 将 POM 坐标改写为 `com.github.asasa868:DuskMVX`，属预期）。Release 附件归档 `Dusk-2.4.0.module`（15789 字节）与 `Dusk-2.4.0.pom`（11396 字节）。
- 标签一次创建成功，未走恢复流程。
- 变更范围：2.4 次版本，公开 API 只增不减（`dusk.api` 新增 522 行基线、0 删除，无包移动或改名），新增加密 Cookie 会话、通知渠道、通用文件分享、域名容灾、图片压缩与 EXIF、强类型埋点（含 Compose 曝光与 JankStats/TTFD）、厂商无关推送抽象与调试能力包，并补齐 Baseline Profile 基准、MMKV `KeyValueStore` 基准、Hilt `@IntoSet`、定位 / 分享 / 支付 `DEFERRED` 插件模板与三方适配器配方，详见 [CHANGELOG](../CHANGELOG.md)。用法见[2.4 运行时能力](dusk-2.4-runtime-capabilities.zh-CN.md)与[2.4 工程配方与基准](dusk-2.4-recipes.zh-CN.md)，升级步骤见[2.3 → 2.4 升级指南](dusk-2.4-upgrade-from-2.3.zh-CN.md)。
- 暮光阅读默认依赖已回填公开 `2.4.0`（`examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`），持续集成的 examples 任务按公开坐标模式验证。

### 2.5.0 — 2026-12-14

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.5.0) 时间为 2026-12-14T11:34:47Z。标签 `2.5.0` 指向 `a774fdfeb10dcfb15e06b8b09877ff7f139d759e`。[候选验证](https://github.com/asasa868/DuskMVX/actions/runs/49253267732/attempts/2) 重跑通过。[正式工作流](https://github.com/asasa868/DuskMVX/actions/runs/49269053774) 经人工审核后完成标签、渠道校验与附件上传，两个作业共 28 个步骤全部通过。

两个模块各有 AAR、源码包、POM 和 `.module` 四个发布附件。JitPack 上的 AAR 和源码包均与对应附件逐字节相同。

| JitPack 模块 | AAR 字节数 | AAR 的 SHA-256 | 源码包的 SHA-256 |
| --- | ---: | --- | --- |
| `com.github.asasa868.DuskMVX:dusk:2.5.0` | 1507849 | `8a573d81ecd769b8b0c7511fe1f853ac1bfecf22d67843fa2197c18394b57762` | `a501ad5765dfc32c4de21ca3476d389ef50f3ec97661b1df8fad35881fac21db` |
| `com.github.asasa868.DuskMVX:ui:2.5.0` | 273018 | `1cf17b20479591b419040d5f14cf221eed36ee566c38c2a53d244b3d3f737b7c` | `b906641e287d1b19fc24cf799654fa13ee7a4c90d96533880f9f16367a1ae0d0` |

聚合入口 `com.github.asasa868:DuskMVX:2.5.0` 的 POM 直接依赖上述两个 AAR，配套空 JAR 为 265 字节。界面库以 `compile` 范围依赖同版主库。按渠道映射主库坐标后，两份 POM 的 51 和 6 项依赖分别与发布附件一致。两个模块的 `.module` 和 `-ksp.jar` 均返回 404。暮光阅读示例默认使用聚合坐标，升级与回退见[升级指南](dusk-2.5-upgrade-from-2.4.zh-CN.md)。

### 2.6.0 — 2026-12-14

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.6.0) 于 2026-12-14T20:21:24Z 完成。标签 `2.6.0` 指向 `cae8ec3f9cdbe6b6a340dea1e775072f85689253`。[首轮候选](https://github.com/asasa868/DuskMVX/actions/runs/49369009197/attempts/1) 的离线横幅测试超时。[第二轮](https://github.com/asasa868/DuskMVX/actions/runs/49369009197/attempts/2) 在相同提交上通过全部 106 项设备测试，零跳过。人工审批后，发布作业通过，8 个附件与候选清单对应文件逐字节一致。

| JitPack 模块 | AAR 字节数 | AAR 的 SHA-256 | 源码包的 SHA-256 |
| --- | ---: | --- | --- |
| `com.github.asasa868.DuskMVX:dusk:2.6.0` | 1500471 | `695eb1927cb1ecc0367abda4c545c1eee1ca53ee903bf785cc627434a43f16ae` | `c55430543d09cc78d28fa82903cb0573e5918a881f695451fef805f3c5211e25` |
| `com.github.asasa868.DuskMVX:ui:2.6.0` | 378188 | `bc107cc1c6e9a8037eb43073c5d3d2771de7b7f34a20bcc43fbd101ac809f7c4` | `a64a714934fbd5584978e7093f0b260957453ebdcaa8c1e981ac01fd6c9967ae` |

发布后 `release_gate.py jitpack` 通过，两个 AAR 与两个源码包均与发布附件逐字节一致。聚合入口 `com.github.asasa868:DuskMVX:2.6.0` 直接依赖同版双模块，配套 JAR 仅含清单，大小 265 字节。UI 以 `compile` 范围依赖同版主库。映射主库坐标并按字段核对排除项后，两个 POM 的 51 和 6 项依赖均与发布附件相符。两个模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404。

[升级演练](../scripts/fixtures/consumer-2.6/verify.sh) 使用公开 JitPack 仓库通过 2.4 旧宿主与 2.5 聚合、双模块两种接入方式的验证。暮光阅读默认使用公开聚合入口，联调与回退见[升级指南](dusk-2.6-upgrade-from-2.5.zh-CN.md)。

### 2.11.5 — 2026-12-29

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.5) 于 2026-12-29T03:40:36Z（北京时间 2026-12-29 11:40）完成，非草稿、非预发布、最新 Release，归档 8 个附件。标签 `2.11.5` 指向 `7ccc17f5fd78bee192e10db5c29c08f219f70e89`（当前 master 在其后含门禁修复提交 `b4647ae0`）。

[受控发布工作流 52432172145](https://github.com/asasa868/DuskMVX/actions/runs/52432172145)（提交 `7ccc17f5`）的 candidate-linux、ui-consumers-windows、starter、candidate 作业均成功，`release` 环境人工审批通过。release 作业创建同提交标签后，因 `scripts/release_gate.py` 尚未忽略 JitPack 注入的 `inceptionYear` 元数据，在模块 POM 字段比对处失败。标签受规则集保护且已指向候选提交 `7ccc17f5`，未移动标签；修复提交 `b4647ae0`（`fix(release): 忽略 JitPack 注入的 POM 起始年份`）修正归一化与测试后，使用修复后的 `release_gate.py jitpack` 对同一候选证据（提交 `7ccc17f5`）和标签 `2.11.5` 复核通过，随后通过草稿上传 8 个候选附件并公开 Release，附件 SHA-256 与候选逐字节一致。

**候选验证**

候选清单记录 2827 项测试；设备门禁按 136 条清单执行（相机权限逐条重装双包 + 自检）。性能与体积门禁均通过：

| 指标 | 实测 / 预算 |
| --- | ---: |
| 主库 AAR | 1,829,726 / 1,900,000 字节 |
| UI AAR | 873,403 / 950,000 字节 |
| Release APK | 7,040,375 / 7,500,000 字节 |
| startupJitOnly 中位 | 2216.29 / 3400 ms |
| startupWithBaselineProfile 中位 | 2410.78 / 3200 ms |
| 峰值匿名 RSS（JIT / Baseline） | 72,956 / 74,136 KB（预算 98,304 KB） |

**JitPack 制品**

| JitPack 制品 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `com.github.asasa868:DuskMVX:2.11.5` 聚合 POM | 791 | `c7dad6995702a34f7afa60dd81be9749dbf4ff2e50d275b25d36ae7a520ad2f0` |
| `com.github.asasa868.DuskMVX:dusk:2.11.5` AAR | 1829726 | `10db0fd6d5e4b8f569e0055f95c96ead4a8aa1c1d030bdc0c9bae281819652e5` |
| `dusk` 源码包 | 442524 | `ee84ce66835485cccb85c05bb2a653a4bb22d2c565f7b24184f1b6257bc4f2c8` |
| `com.github.asasa868.DuskMVX:ui:2.11.5` AAR | 873403 | `ac9664b97f758d1ee07e0d96b5daef29230ead2fb71953190272049aaaf8702a` |
| `ui` 源码包 | 139661 | `632464f6eb7dc10fe300f61015ddf3fbf6efa8ac7d29426624a875db07fc5a13` |

JitPack 构建状态 `ok`，模块 `dusk`、`ui`；两个 AAR 与两个源码包均与 Release 附件逐字节一致。Release 其余 4 个附件为 `Dusk-2.11.5.pom`（11772 字节）、`Dusk-2.11.5.module`（16135 字节）、`Dusk-ui-2.11.5.pom`（2938 字节）、`Dusk-ui-2.11.5.module`（5079 字节）。JitPack 模块 POM 因坐标改写与注入 `inceptionYear` 元数据与 Release 附件不同，由发布门禁归一化后按字段核对。

### 2.11.4 — 2026-12-28

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.4) 于 2026-12-27T21:46:35Z（北京时间 2026-12-28 05:46）完成，非草稿、非预发布。标签 `2.11.4` 指向 `9136b4a19599c139f336e81333d658e67564f798`。`release` 环境经人工审批后完成标签创建、JitPack 校验与发布，归档 8 个附件。

[受控发布工作流 52158509984](https://github.com/asasa868/DuskMVX/actions/runs/52158509984) attempt 1、2 的 candidate-linux 因 Maven Central 限流（HTTP 429）失败，attempt 3 全部作业通过：candidate-linux、ui-consumers-windows、starter、candidate、release 均成功。设备门禁按 136 条清单执行（相机权限逐条重装双包 + 自检），候选清单绑定提交与 AAR 摘要，JitPack 门禁通过后才创建 Release。

| JitPack 制品 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `com.github.asasa868:DuskMVX:2.11.4` 聚合 POM | 791 | `b4faf56e82a375df7c83c79d6c4179d971d354db10e16004f00f2e19ed993cd2` |
| `com.github.asasa868.DuskMVX:dusk:2.11.4` AAR | 1799106 | `531f574806b226ddbafac1a83bb06b666f0d4e77ab625d43ff9b5b9608f106ed` |
| `dusk` 源码包 | 439912 | `f2165a7071b0f0ae45cd20cfbef135b411f78af58ee9aa39cedb177a08de3683` |
| `com.github.asasa868.DuskMVX:ui:2.11.4` AAR | 873665 | `680b5f21cbb793f32cfc4d4b8057e03b8d88b287fce6e56c4298d995c599dfa2` |
| `ui` 源码包 | 139578 | `f2394fe63d5af1def7c28f971c2f69aa506bba1c437484ec4f2b4476747094a6` |

JitPack 构建状态 `ok`，模块 `dusk`、`ui`；两个 AAR 与源码包与 Release 附件逐字节一致。Release 附件另含 `Dusk-2.11.4.pom`（11772 字节）、`Dusk-2.11.4.module`（16135 字节）、`Dusk-ui-2.11.4.pom`（2938 字节）、`Dusk-ui-2.11.4.module`（5079 字节）。JitPack 的模块 POM 因坐标改写与 Release 附件不同，依赖字段由发布门禁按字段核对。

### 2.11.3 — 2026-12-25

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.3) 于 2026-12-25T12:44:59Z（北京时间 2026-12-25 20:44）完成，非草稿、非预发布。标签 `2.11.3` 指向 `905b38ed33bba343670fe787d659ad0dc833db60`。`release` 环境经人工审批后完成标签创建、JitPack 校验与发布，归档 8 个附件。

[受控发布工作流 51778467424](https://github.com/asasa868/DuskMVX/actions/runs/51778467424) 于 2026-12-25T11:33:05Z 创建，12:45:08Z 结束，共 1 小时 12 分 3 秒。attempt 1 的 candidate-linux 因 Maven Central 限流（HTTP 429）失败。执行 `gh run rerun --failed` 后，attempt 2 显示全部作业成功。下表列出各作业的成功执行时间（UTC）。

| 作业 | 开始 → 结束 | 耗时 |
| --- | --- | --- |
| ui-consumers-windows | 11:33:10 → 11:39:33 | 6 分 23 秒 |
| starter | 11:33:14 → 11:44:52 | 11 分 38 秒 |
| candidate-linux | 11:45:50 → 12:41:14 | 55 分 24 秒 |
| candidate | 12:41:21 → 12:41:37 | 16 秒 |
| release | 12:42:41 → 12:45:08 | 2 分 27 秒 |

**测试与性能**

共 2423 项测试，零失败、零错误、零跳过。candidate-linux 运行 2399 项，ui-consumers-windows 运行 24 项。

- 主库 1978 项（Debug 1070、Release 908），较 2.11.2 增加 86 项。dusk-ui 156 项，buildSrc 19 项，候选消费者 16 项。
- Android 17 示例设备回归 120 项。UI 夹具 52 项，其中 core 在 Linux 和 Windows 各 8 项，studio 在 Linux 20 项、Windows 16 项。运行观测宿主 82 项（Debug 80、Release 2）。

| 启动基准 | 中位数 / 预算（ms） | 峰值匿名 RSS / 预算（KB） |
| --- | ---: | ---: |
| JIT | 2260.644379 / 3400 | 73,216.0 / 98,304 |
| Baseline Profile | 2222.523481 / 3200 | 75,144.0 / 98,304 |

体积门禁均通过，实测值与预算以字节计。`mainAarBytes` 为 1,782,605 / 1,800,000，`uiAarBytes` 为 877,293 / 950,000，`releaseApkBytes` 为 6,991,223 / 7,500,000。[合规清单](dusk-2.11-compliance.json)覆盖 229 项依赖，公告零命中，权限来源 7。

**Release 附件与 JitPack 校验**

发布后以同一标签和完整提交运行 `python3 scripts/release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。JitPack 构建记录为 `status=ok`、`commit=905b38ed33bba343670fe787d659ad0dc833db60`、`version=2.11.3`、`modules=[dusk, ui]`。两个 AAR 和两个源码包均与对应 Release 附件逐字节一致。

| Release 附件 | 字节 | SHA-256 | JitPack 同内容文件 |
| --- | ---: | --- | --- |
| `Dusk-2.11.3.aar` | 1,782,605 | `2bad0e2bba558e12a9c5e5f97eb3dd513c3ee86b16735816b297ac741fd1f7cf` | `dusk-2.11.3.aar` |
| `Dusk-2.11.3-sources.jar` | 432,286 | `e77df616ca8a7a421c99c260d498ed789807f042264c59717dc0e88f6e70bd43` | `dusk-2.11.3-sources.jar` |
| `Dusk-2.11.3.pom` | 11,772 | `21838646a03271ea33cc0dda8ae4c6c178745712ea635057d1ff48dae6492339` | — |
| `Dusk-2.11.3.module` | 16,135 | `1fa47fd2aa1467c9640c5d90157f085b913586f6df6a8389c9179439efcb4aef` | — |
| `Dusk-ui-2.11.3.aar` | 877,293 | `916291b8768ac99ee6750bcbbfe0fc4bb3c389802bb5dfc1b53bc89c8955f69d` | `ui-2.11.3.aar` |
| `Dusk-ui-2.11.3-sources.jar` | 139,030 | `34cc9842b4262a6f052ef2ae6150af719b596cb01b0ec636fa5b2462377ec96a` | `ui-2.11.3-sources.jar` |
| `Dusk-ui-2.11.3.pom` | 2,938 | `b8e3e5efd81c90b17db165691e516ac14f8fa2f7936f540a397efbfe5e02d28c` | — |
| `Dusk-ui-2.11.3.module` | 5,079 | `c29a4463309169832335a61506979ccf645774288282329770ed538886b056c3` | — |

| JitPack 坐标 | 类型 | 字节 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868:DuskMVX:2.11.3` | POM | 791 | `a14deb65317ea32f0b3272fc69912022bcb055b50de8b4fe1cd927f01d0027a2` |
| `com.github.asasa868:DuskMVX:2.11.3` | JAR | 265 | `88542cb62fbc80dba2a84b2fb1117ff4862f5f569cf6e4b90eeed6941ece014a` |
| `com.github.asasa868.DuskMVX:dusk:2.11.3` | POM | 11,461 | `788660a6e14cf2cfdd7480bd1780f60c22949b106cb4869aee5660ecc0424c95` |
| `com.github.asasa868.DuskMVX:ui:2.11.3` | POM | 2,626 | `322052577c994b68dcdb96e655e093d3d5bc0b1f9b5e74644e6cbd6ca7df23c1` |

聚合 POM 仅直接依赖同版 `dusk` 和 `ui` 两个 AAR，配套 JAR 仅含 `META-INF/MANIFEST.MF`。主库与 UI 的 JitPack POM 分别为 11,461 和 2,626 字节，对应 Release POM 为 11,772 和 2,938 字节。将 `io.github.asasa868:Dusk` 映射到 `com.github.asasa868.DuskMVX:dusk` 后，主库 52 项、UI 6 项直接依赖、各 1 项依赖管理及排除项均一致。

与 2.11.2 相比，主库新增 `org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0` 运行时依赖，在 `tink-android` 上仍排除 `com.google.code.gson:gson`。UI 以 `compile` 范围依赖主库 2.11.3，无排除项。JitPack 两个模块的 `.module` 和 `-ksp.jar` 均返回 HTTP 404，Release 附件保留 Maven 形态的 `.module`。

**示例与兼容性**

[暮光阅读](../examples/wanandroid/README.md)默认使用 `com.github.asasa868:DuskMVX:2.11.3`。Windows 构建机未传 `-PduskPublicCoordinate=`，`:core:verifyPublishedCoordinate` 确认 10 个运行时类路径的聚合入口、主库和 UI 均解析到 2.11.3，`:app:compileDebugKotlin` 与 `:core:compileDebugKotlin` 编译通过。联调仓库源码时仍可加 `-PduskPublicCoordinate=`。

2.11.3 修复了 2.11.2 的缺陷并更新网络接口与示例写法，公开 API 与 `dusk/api/dusk.api` 未变。外部消费夹具 `consumer-2.4`、`consumer-2.6` 和 `consumer-2.7` 未在 2.11.3 重新运行，兼容性沿用 2.11.0 至 2.11.2 的已有结论。

### 2.11.2 — 2026-12-25

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.2) 于 2026-12-25T02:59:13Z（北京时间 2026-12-25 10:59）完成，非草稿、非预发布。标签 `2.11.2` 指向 `ed3b92525f99cbddc13c367a493b155c375132f7`。`release` 环境经人工审批后完成标签创建、JitPack 校验与发布，归档 8 个附件。

[受控发布工作流 51705656964](https://github.com/asasa868/DuskMVX/actions/runs/51705656964) 于 2026-12-25T01:58:20Z 创建，02:59:27Z 结束，共 1 小时 1 分 7 秒。attempt 1 的 candidate-linux 下载 Robolectric `nativeruntime-dist-compat-1.0.20.jar` 时遇到 Maven Central 限流（HTTP 429）而失败。执行 `gh run rerun --failed` 后，attempt 2 于 02:09:44Z 开始，耗时 49 分 43 秒，全部作业最终成功。以下时间均为 UTC。

| 作业 | 成功轮次 | 开始 → 结束 | 耗时 |
| --- | --- | --- | --- |
| ui-consumers-windows | 沿用 attempt 1 | 01:58:25 → 02:06:16 | 7 分 51 秒 |
| starter | 沿用 attempt 1 | 01:58:29 → 02:09:23 | 10 分 54 秒 |
| candidate-linux | attempt 2 | 02:09:52 → 02:54:12 | 44 分 20 秒 |
| candidate | attempt 2 | 02:54:34 → 02:54:45 | 11 秒 |
| release | attempt 2 | 02:55:19 → 02:59:27 | 4 分 8 秒 |

2335 项测试零失败、零错误、零跳过。主库 1892 项（Debug 1027、Release 865）、dusk-ui 154 项、buildSrc 19 项、候选消费者 16 项、Android 17 示例设备回归 120 项、UI 夹具 52 项（core Linux 8 / Windows 8、studio Linux 20 / Windows 16）、运行观测宿主 82 项（Debug 80、Release 2）。合规检查覆盖 228 项依赖，公告零命中，权限来源 7 项。`check_ui_boundaries`、`doc_snippets` 与 `check_translations` 均通过。

JIT 与 Baseline Profile 两项启动基准的中位数分别为 1647.881198 / 1623.625271 ms（预算 3400 / 3200 ms），峰值 RSS 分别为 72232.0 / 73360.0 KB（预算均为 98304 KB）。性能门禁记录的实际字节数与预算为 `mainAarBytes` 1757225 / 1800000、`uiAarBytes` 862293 / 950000、`releaseApkBytes` 6892483 / 7500000。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。JitPack 构建记录为 `status=ok`、`commit=ed3b92525f99cbddc13c367a493b155c375132f7`、`version=2.11.2`、`modules=[dusk, ui]`。四个公开 AAR 和源码包均与 Release 对应附件逐字节相等。

| JitPack 模块 | 公开文件 | Release 附件 | 字节数 | SHA-256 |
| --- | --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.11.2` | `dusk-2.11.2.aar` | `Dusk-2.11.2.aar` | 1757225 | `fec7bf5afaccb6b28e03fabddc891c918e5c897b537bba6592aa0642d65a709e` |
| `com.github.asasa868.DuskMVX:dusk:2.11.2` | `dusk-2.11.2-sources.jar` | `Dusk-2.11.2-sources.jar` | 427057 | `b74f3278294d260d23590713a730b3a8d98fefc5885a8397c394984f79106cbe` |
| `com.github.asasa868.DuskMVX:ui:2.11.2` | `ui-2.11.2.aar` | `Dusk-ui-2.11.2.aar` | 862293 | `77a35ff1cb79f46c958efee7f56532bda9806d6d78408d2a0725628d7bb49ed4` |
| `com.github.asasa868.DuskMVX:ui:2.11.2` | `ui-2.11.2-sources.jar` | `Dusk-ui-2.11.2-sources.jar` | 139451 | `2ccea1932b4cf6d039935d0c987564f2f103275854dd24fac940e96ca6003ae9` |

聚合入口 `com.github.asasa868:DuskMVX:2.11.2` 的 POM 为 791 字节（SHA-256 `f6f0e5873fb8e93df26f041d0380943da9ff438d3f310b9ae30ba596a00d7c17`），仅直接依赖同版 `dusk` 和 `ui` 两个 AAR。配套 JAR 为 265 字节（SHA-256 `90a8959518e736404865285321be805734de07212bc5b3651706501aaccb112d`），仅含 `META-INF/MANIFEST.MF`。

主库与 UI 的 JitPack POM 分别为 11231 / 2588 字节，Release POM 分别为 11580 / 2938 字节。将 `io.github.asasa868:Dusk` 映射到 `com.github.asasa868.DuskMVX:dusk` 后，51 / 6 项直接依赖、各 1 项依赖管理及排除项全部一致。主库在 `tink-android` 上排除 `com.google.code.gson:gson`，UI 无排除项，以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404。Release 附件保留 Maven 形态的 `.module`，分别为 15961 / 5079 字节。

2.11.2 为 2.11.1 的编译告警清理版本，公开 API 与 `dusk/api/dusk.api` 未变。暮光阅读示例默认坐标已切至 `com.github.asasa868:DuskMVX:2.11.2`。Windows 构建机未传 `-PduskPublicCoordinate=`，`:core:verifyPublishedCoordinate` 确认 10 个运行时类路径的聚合入口、主库和 UI 均解析到 2.11.2，`:app:compileDebugKotlin` 与 `:core:compileDebugKotlin` 编译通过。源码联调仍使用 `-PduskPublicCoordinate=`。2.4、2.6、2.7 外部消费夹具未在 2.11.2 重新运行，兼容性沿用 2.11.0、2.11.1 已有结论。

### 2.11.1 — 2026-12-24

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.1) 于 2026-12-24T12:53:24Z（北京时间 2026-12-24 20:53）完成，非草稿、非预发布。标签 `2.11.1` 指向 `795ece40e9ccb20e968eb70d1b3f5796409adac4`。[受控发布工作流 51569179521](https://github.com/asasa868/DuskMVX/actions/runs/51569179521) 于 2026-12-24T10:49:43Z 启动、12:53:38Z 结束，candidate-linux、ui-consumers-windows、starter、candidate 与 release 作业均成功（各作业耗时 UTC：candidate-linux 10:49:51→11:29:16，39 分 25 秒；ui-consumers-windows 10:49:48→10:55:56，6 分 8 秒；starter 10:49:51→10:57:38，7 分 47 秒；candidate 11:29:27→11:29:47，20 秒；release 12:51:10→12:53:38，2 分 28 秒）；包含 2335 项测试（主库 1892 = Debug 1027 + Release 865、dusk-ui 154、buildSrc 19、候选消费者 16、Android 17 示例设备回归 120、UI 夹具 52 = core Linux 8/Windows 8 + studio Linux 20/Windows 16、运行观测宿主 82 = Debug 80/Release 2）与 2 项启动基准（预算 3400 / 3200ms，实测中位 1739.99 / 1495.84ms，峰值 RSS 73568KB，预算 98304KB）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。JitPack 构建记录为 `status=ok`、`commit=795ece40e9ccb20e968eb70d1b3f5796409adac4`、`modules=[dusk, ui]`。四个公开 AAR/源码包均与 Release 对应附件逐字节相等，主库与 UI 的 AAR 摘要与发布候选清单一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.11.1` | `dusk-2.11.1.aar` | 1756960 | `ab72974d77c8d93c7aa9c4a3b4ec5130e194de2472ebec7d7490bb3f4e72e22e` |
| `com.github.asasa868.DuskMVX:dusk:2.11.1` | `dusk-2.11.1-sources.jar` | 426833 | `28a2e7e51de03e351c85e743e5768f27fe32cda22d6834d176fe7757ef169522` |
| `com.github.asasa868.DuskMVX:ui:2.11.1` | `ui-2.11.1.aar` | 852545 | `ee9e2dfc67043ae16127d2af60c8a0d12b7bfbd0bf2856d3e7d83a427182c0b8` |
| `com.github.asasa868.DuskMVX:ui:2.11.1` | `ui-2.11.1-sources.jar` | 138320 | `0ce4f6b7193d7cecfd09fa902123dd966dc5d900bcef8a73731b40053d753d6b` |

聚合入口 `com.github.asasa868:DuskMVX:2.11.1` 的 POM 为 791 字节，恰好直接依赖同版 dusk 与 ui 两个 AAR；配套 JAR 265 字节，仅含 `META-INF/MANIFEST.MF`。两个模块的 JitPack POM 为 11269 / 2626 字节，Release POM 为 11580 / 2938 字节；二者存在渠道坐标、名称、元数据标记和 XML 表达差异，映射主库坐标后，51 / 6 项直接依赖、各 1 项依赖管理及排除项全部一致（dusk 排除 `com.google.code.gson:gson`，UI 无排除项）。UI 以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404；Release 附件保留 Maven 形态 `.module`，分别为 15961 / 5079 字节。

2.11.1 为 2.11.0 的缺陷修复与行为收紧版本，公开 API 与 `dusk/api/dusk.api` 未变；四个公开 AAR/源码包与 Release 附件、候选产物逐字节相等。暮光阅读示例默认坐标已切至 `com.github.asasa868:DuskMVX:2.11.1`，在 Windows 构建机以默认公开坐标解析并编译 `:app:compileDebugKotlin`、`:core:compileDebugKotlin` 并通过 `:core:verifyPublishedCoordinate` 校验聚合与模块坐标为 2.11.1（未加 `-PduskPublicCoordinate=`）；源码联调仍使用 `-PduskPublicCoordinate=`。2.4、2.6、2.7 外部消费夹具未在 2.11.1 重新运行，兼容性沿用 2.11.0 已验证结论。

### 2.11.0 — 2026-12-24

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.0) 于 2026-12-23T18:39:37Z（北京时间 2026-12-24 02:39）完成，非草稿、非预发布。标签 `2.11.0` 指向 `64b60f4269cdf687505cdf4807ce9eb31a0ef1d8`。[受控发布工作流 51383614172](https://github.com/asasa868/DuskMVX/actions/runs/51383614172) 的 candidate 与 release 作业均成功，包含 1910 项测试（主库 1473 = Debug 789 + Release 684、dusk-ui 154、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120、UI 夹具 52 = core Linux 8/Windows 8 + studio Linux 20/Windows 16、运行观测宿主 81 = Debug 79/Release 2）与 2 项启动基准（预算 3400 / 3200ms，实测中位 2308.72 / 2166.36ms，峰值 RSS 73256KB，预算 98304KB）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0，超时 900 秒、轮询间隔 20 秒）。四个公开 AAR/源码包均与 Release 对应附件逐字节相等，主库与 UI 的 AAR 摘要与发布候选清单一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.11.0` | `dusk-2.11.0.aar` | 1641197 | `93692d2dd7ed5bfb63994e4b4bc657bb2cf6633b441771ca0a5704f1c378ef56` |
| `com.github.asasa868.DuskMVX:dusk:2.11.0` | `dusk-2.11.0-sources.jar` | 386802 | `0ad69fdedbf84c3130edf523f902b50df5b6960e799c800c8e6408120754598a` |
| `com.github.asasa868.DuskMVX:ui:2.11.0` | `ui-2.11.0.aar` | 852548 | `1e16891034f1e1b7f358adf6747c7e9442a04e4f1f668472763f81b2c062faf9` |
| `com.github.asasa868.DuskMVX:ui:2.11.0` | `ui-2.11.0-sources.jar` | 138320 | `0ce4f6b7193d7cecfd09fa902123dd966dc5d900bcef8a73731b40053d753d6b` |

聚合入口 `com.github.asasa868:DuskMVX:2.11.0` 的 POM 为 791 字节，恰好直接依赖同版 dusk 与 ui 两个 AAR；配套 JAR 265 字节，仅含 `META-INF/MANIFEST.MF`。两个模块的 JitPack POM 为 11231 / 2588 字节，Release POM 为 11580 / 2938 字节；二者存在渠道坐标、名称、元数据标记和 XML 表达差异，映射主库坐标后，51 / 6 项直接依赖、依赖管理及排除项全部一致。UI 以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404；Release 附件保留 Maven 形态 `.module`，分别为 15961 / 5079 字节。

公开消费复验在 Windows 构建机通过既有转发入口执行，Dusk 唯一仓库为真实 `https://jitpack.io`。[2.4 旧宿主](../scripts/fixtures/consumer-2.4) 的 14 项测试及 Debug 构建通过；[2.6 宿主](../scripts/fixtures/consumer-2.6) 聚合与双模块方式各通过 19 项测试；[2.7 宿主](../scripts/fixtures/consumer-2.7) 两种方式各通过 20 项测试（旧模块符号移除边界由 `Modules27BoundaryTest` 核对），五组均零失败、零错误、零跳过。2.6 与 2.7 的两种方式均完成 Debug/Release 构建、坐标、POM 依赖、消费者混淆规则与 R8 裁剪检查，依赖报告中的两个 AAR 摘要（`93692d2d…ef56` / `1e168910…faf9`）与上表一致；2.4 无摘要报告，但其唯一仓库为 `https://jitpack.io`，解析公开 2.11.0 制品完成编译与测试。暮光阅读的默认坐标已切至 `com.github.asasa868:DuskMVX:2.11.0`，2.11 界面与兼容说明见[dusk-ui 文档](ui/README.md)、[运行观测](dusk-2.11-runtime-observation.zh-CN.md)与[2.10 → 2.11 迁移指南](dusk-2.11-upgrade-from-2.10.zh-CN.md)。

### 2.10.0 — 2026-12-22

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.10.0) 于 2026-12-22T09:53:23Z（北京时间 2026-12-22 17:53）完成，非草稿、非预发布。标签 `2.10.0` 指向 `c016cbdd8744a58141946dda69514f4c527aaf83`。[受控发布工作流 51020337921](https://github.com/asasa868/DuskMVX/actions/runs/51020337921) 的 candidate 与 release 作业均成功，包含 971 项测试（dusk 710、dusk-ui 111、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120）与 2 项启动基准（预算 3400 / 3200ms，实测中位 1349.19 / 1356.74ms）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0，超时 1800 秒、轮询间隔 30 秒）。四个公开 AAR/源码包均与 Release 对应附件逐字节相等，且与发布前最终候选摘要一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.10.0` | `dusk-2.10.0.aar` | 1623670 | `65cf83c9e3f1b86e10843fdca71782f1f7a5191450b7ba6a0d4521337c77f128` |
| `com.github.asasa868.DuskMVX:dusk:2.10.0` | `dusk-2.10.0-sources.jar` | 383038 | `7eb197e7ab0a960c58b4afb609b669db49eba95c21146a2180f29df0c15de6b7` |
| `com.github.asasa868.DuskMVX:ui:2.10.0` | `ui-2.10.0.aar` | 647378 | `7fd4e03ab2028cb2006321358536ef0467904bed1fd824cd9bd2fd1855125733` |
| `com.github.asasa868.DuskMVX:ui:2.10.0` | `ui-2.10.0-sources.jar` | 110332 | `cfe1871289cad02c1c57e3c532a5f73784b9bfb25d66afa8b4cf5933e83f1c3e` |

聚合入口 `com.github.asasa868:DuskMVX:2.10.0` 的 POM 为 791 字节，恰好直接依赖同版 dusk 与 ui 两个 AAR；配套 JAR 265 字节，仅含 `META-INF/MANIFEST.MF`。两个模块的 JitPack POM 为 11231 / 2588 字节，Release POM 为 11580 / 2938 字节；二者存在渠道坐标、名称、元数据标记和 XML 表达差异，映射主库坐标后，51 / 6 项直接依赖、依赖管理及排除项全部一致。UI 以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404；Release 附件保留 Maven 形态 `.module`，分别为 15961 / 5079 字节。

公开消费复验在 Windows 构建机通过既有转发入口执行，Dusk 唯一仓库为真实 `https://jitpack.io`。[2.4 旧宿主](../scripts/fixtures/consumer-2.4) 的 14 项测试及 Debug 构建通过；[2.6 宿主](../scripts/fixtures/consumer-2.6) 聚合与双模块方式各通过 19 项测试；[2.7 宿主](../scripts/fixtures/consumer-2.7) 两种方式各通过 20 项测试（旧模块符号移除边界由 `Modules27BoundaryTest` 核对），五组均零失败、零错误、零跳过。2.6 与 2.7 的两种方式均完成 Debug/Release 构建、坐标、POM 依赖、消费者混淆规则与 R8 裁剪检查，依赖报告中的两个 AAR 摘要与上表一致；2.4 无摘要报告，但其唯一仓库为 `https://jitpack.io`，解析公开 2.10.0 制品完成编译与测试。暮光阅读的默认坐标已切至 `com.github.asasa868:DuskMVX:2.10.0`，2.10 界面与兼容说明见[dusk-ui 文档](ui/README.md)与[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)。

### 2.9.0 — 2026-12-19

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.9.0) 于 2026-12-19T07:36:01Z（北京时间 2026-12-19 15:36）完成，非草稿、非预发布。标签 `2.9.0` 指向 `7d23d602224b8b4069e6aa7ad86e8ae9da442a05`。[受控发布工作流 50448829422](https://github.com/asasa868/DuskMVX/actions/runs/50448829422) 的 candidate 与 release 作业均成功，包含 970 项测试（dusk 710、dusk-ui 110、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120）与 2 项启动基准（预算 3400 / 3200ms，实测中位 2344.44 / 2160.43ms）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。四个公开 AAR/源码包均与 Release 对应附件逐字节相等，且与发布前最终候选摘要一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.9.0` | `dusk-2.9.0.aar` | 1623657 | `ddb71d664f837b6b5edb69d7103b3f75d4f64e9a8c1f42e711bdcc1f29d5bd82` |
| `com.github.asasa868.DuskMVX:dusk:2.9.0` | `dusk-2.9.0-sources.jar` | 383037 | `dc1ce863680f29549a2ee54ce1f0247f3c28f5c1e6404871b20e71852990c6ff` |
| `com.github.asasa868.DuskMVX:ui:2.9.0` | `ui-2.9.0.aar` | 679021 | `862ed4032d30007211fc83f48e98ee337f782463c946ac7709570918d0e2b4e5` |
| `com.github.asasa868.DuskMVX:ui:2.9.0` | `ui-2.9.0-sources.jar` | 107448 | `fc9672e54df9952c026719875acef6ca874abb1dfffd02609e0225f1ab886327` |

聚合入口 `com.github.asasa868:DuskMVX:2.9.0` 的 POM 为 788 字节，恰好直接依赖同版 dusk 与 ui 两个 AAR；配套 JAR 265 字节，仅含 `META-INF/MANIFEST.MF`。两个模块的 JitPack POM 为 11268 / 2624 字节，Release POM 为 11579 / 2936 字节；二者存在渠道坐标、名称、元数据标记和 XML 表达差异，映射主库坐标后，51 / 6 项直接依赖、依赖管理及排除项全部一致。UI 以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404；Release 附件保留 Maven 形态 `.module`，分别为 15954 / 5070 字节。

公开消费复验在 Windows 构建机通过既有转发入口执行，Dusk 唯一仓库为真实 `https://jitpack.io`。[2.4 旧宿主](../scripts/fixtures/consumer-2.4) 的 14 项测试及 Debug 构建通过；[2.6 宿主](../scripts/fixtures/consumer-2.6) 聚合与双模块方式各通过 19 项测试；[2.7 宿主](../scripts/fixtures/consumer-2.7) 两种方式各通过 23 项测试，五组均零失败、零错误、零跳过。2.6 与 2.7 的两种方式均完成 Debug/Release 构建、坐标、POM 依赖、消费者混淆规则与 R8 裁剪检查，依赖报告中的两个 AAR 摘要与上表一致；2.4 无摘要报告，另核对其 Windows Gradle 缓存中的两个公开 AAR 字节数与摘要一致。暮光阅读的默认坐标已切至 `com.github.asasa868:DuskMVX:2.9.0`，界面与兼容说明见[2.9 界面指南](dusk-2.9-ui.zh-CN.md)。

### 2.8.0 — 2026-12-17

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.8.0) 于 2026-12-17T05:27:12Z（北京时间 2026-12-17 13:27）完成，非草稿、非预发布。标签 `2.8.0` 指向 `d79309f602778cbc06b98e016b0e1c7fce4f44e2`。[受控发布工作流 49978435560](https://github.com/asasa868/DuskMVX/actions/runs/49978435560) 的 candidate 与 release 作业均成功，包含 Android 17 的 112 项示例设备回归和双渠道候选门禁；release 环境经人工审批后完成发布，归档 8 个附件。

发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0，超时 1800 秒、轮询间隔 30 秒）。四个公开 AAR/源码包均与 Release 对应附件逐字节相等，且与发布前最终候选摘要一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.8.0` | `dusk-2.8.0.aar` | 1621954 | `b37dc8b4d12df72288f67af6f09e78701b6113a1c7a995f8ca9a94ad7ce1f53d` |
| `com.github.asasa868.DuskMVX:dusk:2.8.0` | `dusk-2.8.0-sources.jar` | 382632 | `aa12b2e022aaaced626586515913cf25ceac25acb5fc75574096998d14ac761f` |
| `com.github.asasa868.DuskMVX:ui:2.8.0` | `ui-2.8.0.aar` | 580594 | `a6914063b65bf9d7c31a9e24229bfc01b5c6b3475e3916ce1b09572e8c769a34` |
| `com.github.asasa868.DuskMVX:ui:2.8.0` | `ui-2.8.0-sources.jar` | 88109 | `9c9a9303e0fd947b8eaada4e385957ae31093126ec178eb3c1fb0084856f9930` |

聚合入口 `com.github.asasa868:DuskMVX:2.8.0` 的 POM 为 788 字节，恰好直接依赖同版 dusk 与 ui 两个 AAR；配套 JAR 265 字节，仅含 `META-INF/MANIFEST.MF`。两个模块的 JitPack POM 为 11230 / 2586 字节，Release POM 为 11579 / 2936 字节；二者存在渠道坐标、名称、元数据标记和 XML 表达差异，映射主库坐标后，51 / 6 项直接依赖、依赖管理及排除项全部一致。UI 以 `compile` 范围依赖同版主库。JitPack 两模块的 `.module` 与 `-ksp.jar` 均返回 HTTP 404；Release 附件保留 Maven 形态 `.module`，分别为 15954 / 5069 字节。

公开消费复验在 Windows 构建机通过既有转发入口执行，Dusk 唯一仓库为真实 `https://jitpack.io`。[2.4 旧宿主](../scripts/fixtures/consumer-2.4) 的 14 项测试及 Debug 构建通过；[2.6 宿主](../scripts/fixtures/consumer-2.6) 聚合与双模块方式各通过 19 项测试；[2.7 宿主](../scripts/fixtures/consumer-2.7) 两种方式各通过 23 项测试，五组均零失败、零错误、零跳过。2.6 与 2.7 的两种方式均完成 Debug/Release 构建、坐标、POM 依赖、消费者混淆规则与 R8 裁剪检查，依赖报告中的两个 AAR 摘要与上表一致；2.4 无摘要报告，另核对其 Windows Gradle 缓存中的两个公开 AAR 字节数与摘要一致。暮光阅读的默认坐标已切至 `com.github.asasa868:DuskMVX:2.8.0`，接入及回退见[升级指南](dusk-2.8-upgrade-from-2.7.zh-CN.md)。

### 2.7.0 — 2026-12-15

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.7.0) 于 2026-12-15T06:13:44Z 完成。标签 `2.7.0` 指向 `165c8c3076438676c25547ed69475f07e5c5f97f`。[首次候选](https://github.com/asasa868/DuskMVX/actions/runs/49455637032) 的设备测试误用了 2.6.0 公开归档。改为联调当前提交源码后，前两次运行遇到设备测试超时，第三次下载依赖时遇到限流。[第四次运行](https://github.com/asasa868/DuskMVX/actions/runs/49462125851/attempts/4) 通过 Android 17 的 106 项设备回归和 2 项启动基准，零跳过。人工审批后发布成功，8 个附件均与候选文件逐字节一致。

| JitPack 模块 | 文件 | 字节数 | SHA-256 |
| --- | --- | ---: | --- |
| `com.github.asasa868.DuskMVX:dusk:2.7.0` | `dusk-2.7.0.aar` | 1500980 | `748380a001959b16e3977cae475babf6427b36f67324b0947321ceafcfb7ff2c` |
| `com.github.asasa868.DuskMVX:dusk:2.7.0` | `dusk-2.7.0-sources.jar` | 362965 | `71be3e71693c703df3e309b02752bed91b99c0b73f9d8a61132203d09eaa9e82` |
| `com.github.asasa868.DuskMVX:ui:2.7.0` | `ui-2.7.0.aar` | 514496 | `7776a8e51f5b9ceb379f8f4ac096f36b9c16c40afd22f8234d85ebdb1a1dfa9e` |
| `com.github.asasa868.DuskMVX:ui:2.7.0` | `ui-2.7.0-sources.jar` | 79735 | `a99cacc2a1255d2c3f9d9c1be20eb5117573f19f47e4b6b1b01f1350dfa579f8` |

发布后 `release_gate.py jitpack` 通过。两个 AAR 和两个源码包均与发布附件逐字节一致。聚合入口 `com.github.asasa868:DuskMVX:2.7.0` 直接引入同版双模块，配套 JAR 仅含清单，共 265 字节。界面库以 `compile` 范围依赖同版主库。映射主库坐标后，主库与界面库 POM 的 51 项和 5 项直接依赖、各自的依赖管理项及排除项均与发布附件相符。两库的 `.module` 和 `-ksp.jar` 均返回 HTTP 404。

[2.6 宿主](../scripts/fixtures/consumer-2.6) 使用公开聚合入口和双模块坐标各通过 19 项测试，包含 3 项 2.6 升级用例。两种接入方式的调试与发布构建、依赖树、消费者混淆规则及 R8 裁剪均通过，实际解析的双库摘要与上表一致。2.4 旧宿主保持源码和依赖写法不变，14 项单测与调试构建通过。暮光阅读默认使用同版聚合入口，详见[升级指南](dusk-2.7-upgrade-from-2.6.zh-CN.md)。

### 2.0.0-rc01 — 2026-12-11

- 标签指向提交 `128bf70`；JitPack 的 `.pom` / `.aar` / `-sources.jar` 可下载，不提供 `.module`，消费端回退到 POM。
- 公开 AAR SHA-256：`e0a36eccf60f906b1619f415d540a0c055221b6e329f62c8c9b233f4108e6c39`。
- 外部消费夹具以 `https://jitpack.io` 为唯一 Dusk 仓库完成单元测试、Debug、R8 Release、单坐标、消费者混淆规则与 R8 裁剪验证，解析到的 AAR 与 JitPack 字节一致；POM 声明 27 条直接依赖，另导入 Compose BOM。
- Android 17（API 37.2）设备回归由发布工作流在持续集成上执行，rc01 提交的候选作业通过。
