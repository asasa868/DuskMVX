# DuskMVX 版本演进策略

> **适用范围：2.x。** 1.x 已止步于 1.7.0 并冻结维护，1.8 / 1.9 不再发布，见下文「1.x 冻结说明」。本文的「现状」依据仓库配置与已核实的发布事实；其余为规则约定，落地或对外承诺需另行决定。

## 已核实的基线

- 2.5 起同一版本线发布两个制品：主库 `:dusk`（JitPack `com.github.asasa868.DuskMVX:dusk:<版本>`，Maven Central 目标 `io.github.asasa868:Dusk:<版本>`，命名空间 `com.lzq.dusk`）与可选 UI 制品 `:dusk-ui`（JitPack `com.github.asasa868.DuskMVX:ui:<版本>`，Maven Central 目标 `io.github.asasa868:Dusk-ui:<版本>`，命名空间 `com.lzq.dusk.ui`）；2.4 及以前只有 `:dusk` 单制品。JitPack 的 2.5.0、2.6.0、2.7.0、2.8.0、2.9.0、2.10.0、2.11.0、2.11.1、2.11.2、2.11.3、2.11.4 和 2.11.5 正式标签、聚合入口及两个模块均已核验，Maven Central 的上传、解析与产物字节尚未核验。
- JitPack 多模块仓库的仓库级坐标 `com.github.asasa868:DuskMVX:<版本>` 自 2.5 起是聚合 POM（本体为 265 字节空 jar，依赖 `dusk` 与 `ui` 两个模块）；纯坐标声明实测可编译运行，但会连带引入 UI 制品，只依赖主库时应改用模块坐标 `com.github.asasa868.DuskMVX:dusk:<版本>`（实测：空 jar + 两个 AAR 上类路径，16 个消费用例通过）。
- 当前公开版本为 [2.11.5](release.md#2115--2026-12-29)，暮光阅读示例默认使用同版 JitPack 聚合入口。
- [2.11.5](release.md#2115--2026-12-29) 已发布并完成标签与 JitPack 核验。此版本收口会话与存储、相机与后台任务、插件与推送、示例离线与阅读恢复、界面库 RTL 滑块与高对比皮肤及发布可信度；公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.4 兼容。
- [2.11.4](release.md#2114--2026-12-28) 已发布并完成标签与 JitPack 核验。此版本汇总方案 A 内部重构，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.3 兼容。
- [2.11.3](release.md#2113--2026-12-25) 已完成标签与 JitPack 核验。此版本修复缺陷并更新 Retrofit 与示例写法，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.2 兼容。
- 2.11.2 已发布并完成标签与 JitPack 核验。此版本清理了 2.11.1 的编译告警，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.1 兼容。记录见[发布手册](release.md#2112--2026-12-25)。
- 2.11.1 已发布并完成标签与公开渠道核验：2.11.0 的缺陷修复与行为收紧，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.0 兼容；沿用 `:dusk` 与 `:dusk-ui` 双制品，不新增模块或坐标。记录见[发布手册](release.md#2111--2026-12-24)。
- 2.11.0 已发布并完成标签与公开渠道核验：A 线新增主库运行观测面板，B 线新增整套皮肤、结构令牌与导出、固定预览；沿用 `:dusk` 与 `:dusk-ui` 双制品，不新增模块或坐标，不升大版本，SDUI 顺延 2.12。升级方法见[2.10 → 2.11 升级指南](dusk-2.11-upgrade-from-2.10.zh-CN.md)，文档入口见 [dusk-ui 文档](ui/README.md)、[暮光阅读示范](showcase/wanandroid/README.md)与[运行观测](dusk-2.11-runtime-observation.zh-CN.md)。
- 2.10.0 已发布并完成标签与公开渠道核验：界面库公开面调整包含阅读业务模块移除、默认组件改为 Compose Foundation 自绘、玻璃主题改为显式 opt-in；主库门面与聚合入口不变。升级方法见[2.9 → 2.10 迁移指南](dusk-2.10-upgrade-from-2.9.zh-CN.md)，文档入口见 [dusk-ui 文档](ui/README.md)与[暮光阅读示范](showcase/wanandroid/README.md)。
- 配置基线：`minSdk=26`、`compileSdk=37`（minor API 2）、`targetSdk=37`、JVM target 17、Gradle 9.9.4、Android Gradle Plugin 9.5.3、Kotlin 2.5.0、KSP 2.3.15；CI 使用 Temurin JDK 21 与 Android SDK 37.2 / Build Tools 37.0.0。来源为 [`ProjectConfigs.kt`](../buildSrc/src/main/java/ProjectConfigs.kt)、[版本目录](../gradle/libs.versions.toml)、[Gradle Wrapper](../gradle/wrapper/gradle-wrapper.properties) 与 [CI 工作流](../.github/workflows/ci.yml)。
- 这些数值说明仓库当前配置与 CI 基线，不是对所有历史版本组合或所有 API 26 以上设备的兼容承诺；仓库没有多版本工具链矩阵。
- `examples/wanandroid` 是唯一保留的业务示例工程；scripts/fixtures/ 下另有独立消费者验证工程，不是独立发行库。

## 2.11 范围与后续路线

2.11.5 已发布，PUBLISH_VERSION 与示例默认坐标均为 2.11.5；沿用 :dusk 与 :dusk-ui 双制品，不新增模块/坐标或升大版本。

- A 线：主库[运行观测](dusk-2.11-runtime-observation.zh-CN.md)，新增面板及 Room 最近行排序元数据登记；只读、会话遮罩、复用已有来源，Release ABI 保留且零激活。
- B 线：[整套皮肤](ui/theme.md)、[结构令牌/双格式导出](ui/tokens.md)、[固定预览](ui/preview.md)与独立非阅读 studio 消费夹具；旧入口、旧 data class 构造器与默认行为保留，无 BCV 例外。私有视觉细节不变成任意可配置承诺。
- 验证：双库测试/Lint/ABI/包边界、令牌与 golden、core 16 项/studio 36 项及 Windows 8+16 图、独立主库宿主和 Release 零激活；release_gate schema 2 要求同 run/完整提交的双平台原始证据，并保留归档消费与 R8。前序分包结果不得替代合流后或发布候选实跑，见[验证口径](ui/verification.md)。
- 未验项：Tokens Studio 插件实际导入、真机 GPU 模糊、长时功耗/采样开销、部分运行观测竞态/取消/异常专项；API26–29 复制 fd 无 CLOEXEC。逐项边界见[操作](dusk-2.11-operations.zh-CN.md)，未验不写成通过。
- SDUI 顺延到 2.12 的后续评估，不在 2.11 实现/验收范围；不把路线记录当作已发布能力或确定交付承诺。

升级见[2.10 → 2.11](dusk-2.11-upgrade-from-2.10.zh-CN.md)。2.10 和更早发布事实保留原记录，不覆盖历史版本文档。

## 1.x 冻结说明

- 1.x 的最后一个版本是 1.7.0（`com.github.asasa868:DuskMVX:1.7.0`，模块注册需要同坐标的 `ksp` 分类器）。
- 1.x 由 `release/1.x` 冻结维护，只接受严重缺陷与安全修复，不承载新功能、新依赖或 API 扩展。
- 1.8 与 1.9 已取消，不再存在过渡版本；需要新能力时进入 2.x。
- 1.x 的历史记录保留在标签 `1.7.0` 与 `release/1.x`，仓库主线不再维护 1.x 文档。

## 2.x 的稳定公开面

以下内容视为公开兼容面：

1. `:dusk` 中面向使用方的 Kotlin/Java 类型与签名，包括 JVM ABI、泛型与空值约束、默认参数生成的 JVM 入口、扩展函数、协程/Flow 调用形式，以及对外异常与返回状态语义。`dusk/api/dusk.api` 是 ABI 基线。
2. 可观察行为与扩展契约：生命周期回调次序、线程与调度、状态流语义、配置默认值、回调次数、错误传播、序列化与网络转换行为，以及公开 SPI 的约定。
3. 消费者可见的接入协议：Maven 坐标、POM 元数据、传递依赖、Android manifest/资源、consumer rules、权限与混淆要求。2.5 的 JitPack 仓库级坐标改为聚合 POM：老宿主只改版本号仍可用，但传递依赖新增 UI 制品（界面库 AAR 及其 Compose 依赖），这属于新增模块带来的依赖集变化，不是编译或运行中断；需要最小依赖时改用 `com.github.asasa868.DuskMVX:dusk:<版本>`。Maven Central 目标坐标不变。
4. 最低系统与构建要求：`minSdk=26`、JVM target 17 及已验证的工具链基线。

`internal`、未发布实现与示例内部代码不承诺 ABI 稳定。若某个公开 API 需要排除兼容承诺，必须在加入时明确标为实验性、说明限制并提供替代路径，不能事后仅凭实现意图把已发布公开 API 改称内部 API。默认公开 API 应提供中文使用说明与可运行示例。

## 版本号规则

主库和 UI 库的构建与运行时版本只维护根 `gradle.properties` 中的 `PUBLISH_VERSION`。构建时由它生成 `DuskVersion.CURRENT` 所用的常量，`DuskUi.VERSION` 直接引用该常量。JitPack 提交哈希仅改变发布坐标，运行时仍使用该提交的语义版本。普通构建和正式标签的版本覆盖必须与根文件一致。

版本号遵循 [Semantic Versioning 2.0.0](https://semver.org/spec/v2.0.0.html)：

| 版本位 | 允许的变更 |
| --- | --- |
| 补丁（2.0.x） | 缺陷修复、安全修复、避免数据损坏的必要修正，以及对既有公开契约无影响的兼容性修复；不加入新公开功能 |
| 次版本（2.x） | 有明确使用场景、向后兼容的公开 API 与能力扩展、诊断与文档改进 |
| 主版本（3.0） | 经证据确认无法在 2.x 内兼容完成的架构/API 调整，如移除旧扩展点、改变核心状态或生命周期契约、拆分发布坐标、提高最低运行或构建要求 |

补充约束：

- 不删除或改名公开 API，不改变默认值、生命周期、返回语义、依赖接入方式或最低支持要求；会影响既有调用结果的「修正」需检查使用方是否依赖旧行为，并在变更说明中披露影响。
- 新增 API 必须有行为测试、ABI 差异审阅、文档与至少一个示例或消费者用例。
- 单纯依赖更新若导致最低 JDK / Gradle / AGP / Kotlin 要求上调，按消费者可感知的兼容变更处理，而不是只看 API diff。
- 已公开版本不覆盖、不复用版本号；已发布产物需修复时发布新的补丁版本。若发布后发现严重问题，发布公告提示受影响版本与临时规避方案，再发布修复后的新补丁版本。
- 弃用 API 时同时给出替代方案与迁移示例。建议的弃用窗口为至少两个稳定次版本且不少于六个月（取较长者）；安全或法律要求需提前移除时，须记录影响、理由、替代/缓解方式并发布专门迁移说明。
- 维护线默认只给最新的 2.x 次版本发布常规缺陷与安全修复，不承诺 LTS 或所有旧次版本回补；严重安全问题是否回补旧版本，由维护者按影响与可验证性单独决定并公开说明。

## 变更决策流程

1. 将每个候选变更关联到可复现的缺陷、用户场景、反馈或明确的维护/安全需求；记录受影响模块、版本、消费者、严重性与替代方案。
2. 先判断是否属于安全/数据风险，再判定兼容等级：兼容修复进入补丁版；兼容新增进入次版本；有破坏性则先尝试新增替代 API、适配层或配置迁移，确实无法兼容才进入主版本评估。
3. 检查 API/ABI 与行为影响、受影响用户和可行迁移路径，确认版本类型与所需测试；用户影响不清楚时先补消费者复现，不直接承诺排期。
4. 在发布说明中写清问题、行为差异、受影响范围、迁移步骤、已知限制与验证证据。无已验证的用户需求或消费者案例时，不把新功能放入承诺路线图。

## 最低系统、依赖与工具链变更

- `minSdk=26` 是当前声明的下限。提高下限会排除现有设备，按破坏性变化处理；只有存在可说明的安全/平台限制或真实用户需求、评估受影响消费者并完成代表性旧/新系统验证后，才进入主版本评估。降低下限必须以 API 使用审计与该下限真实验证为依据。
- 新增或升级运行时依赖前，审阅传递依赖、许可证、体积、初始化副作用、Android/JVM 最低要求与漏洞状态；优先使用固定版本，不依赖动态版本。依赖升级不能默认为行为兼容，必须运行相关测试与真实消费者解析。
- Gradle Wrapper、AGP、Kotlin/KSP、JDK、Android SDK/Build Tools 与字节码目标按相互兼容的组合升级；每次变更在同一候选提交上跑 CI 与独立消费者。只有实际验证过的组合才列入支持矩阵；CI 只固定一个版本就只声明该基线，不宣称宽泛版本区间。官方 [AGP/Gradle 兼容表](https://developer.android.com/build/releases/about-agp)给出工具间要求，不代替本库自身的消费者验证。
- 提高消费者最低 Gradle/AGP/Kotlin/JDK 版本、提高 JVM target，或撤去已发布的依赖入口，均作为潜在不兼容变更评审。

## 反馈渠道

- 普通反馈：仓库 [GitHub Issues](https://github.com/asasa868/DuskMVX/issues)。报告应尽量包含 DuskMVX 坐标与版本、Gradle 与 AGP/Kotlin/JDK 版本、Android API 级别、最小复现、预期与实际结果、脱敏日志及临时绕过方式；不得附密钥、个人数据或未修复漏洞细节。
- 安全反馈：优先使用仓库 Security Advisories 的私密漏洞报告；该入口需仓库管理员启用。启用前不要把漏洞细节发到公开 Issue。
- 排序先看安全/数据损害与服务阻断，其次看影响范围、复现可信度、是否有安全可行的绕过方式、出现频率与维护成本。维护者公开记录「采纳/暂缓/不做」及原因，避免静默积压。

## 每版验证清单

发布人逐项勾选并保存候选提交对应的报告；未运行的项目标为未验证，不能由计划文档、旧报告或相近分支的结果代替。

- [ ] 变更关联反馈/安全事项；完成严重性、兼容级别、版本号、迁移需求与弃用窗口评审。
- [ ] `:dusk:duskApiCheck` 成功；所有 ABI 差异均有解释与审阅，不通过更新基线掩盖未审变更。
- [ ] 按改动影响运行库单元/集成测试、必要的 Android 生命周期测试与静态检查；失败必须解决或经记录的风险接受流程处理，安全问题不可豁免。
- [ ] 构建 Release AAR；组装暮光阅读示例；通过真实坐标验证接入与需要时的 R8 / consumer rules。
- [ ] CI 基线保持可失败、不可跳过：`ci.yml` 的库构建/测试/ABI/包边界、暮光阅读固定坐标校验与组装、外部消费夹具；受控候选流程由 `release.yml` 运行设备回归、lint 与候选清单校验。
- [ ] 若变更触及未覆盖的行为边界，补跑对应专项验收并标出范围；历史验收不自动并入普通 CI。
- [ ] 更新 README / 接入指南 / 变更记录：写明真实坐标、最低系统、经验证工具链、依赖变化、行为差异、迁移示例与已知限制。
- [ ] 对照候选清单核验版本、提交、POM/module、AAR、sources 与校验和；标签只能指向本次已审候选提交，发布失败则停止，不复用已发布版本号。
- [ ] 记录本次通过/失败/未运行的门禁与责任人；未完成项只有在说明用户影响、缓解方案、负责人与复核时点后，才能由维护者显式决定是否例外放行。

## 外部规范来源

- [Semantic Versioning 2.0.0 规范](https://semver.org/spec/v2.0.0.html)
- [Kotlin 库作者的向后兼容指南](https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html)
- [Android Gradle Plugin 与 Gradle 版本要求](https://developer.android.com/build/releases/about-agp)
