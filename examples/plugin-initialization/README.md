# Kotlin 插件式初始化独立示例

本示例默认消费公开 JitPack `com.github.asasa868:DuskMVX:1.4.0`，演示 Kotlin 核心与日志插件；1.0.1 不含这些入口。运行库和 KSP 分类器使用同一版本，不使用框架源码工程或复合构建替代制品消费。

[完整中文用法](../../docs/api/usage/plugin-initialization.zh-CN.md)涵盖最小接入、只装核心、独立开关、幂等与冲突、只读诊断及旧入口共存。[应用入口](app/src/main/java/com/example/duskmvx/plugins/PluginExampleApplication.kt)保留普通 Application；[服务实现](app/src/main/java/com/example/duskmvx/plugins/PluginLifecycle.kt)由 KSP 生成注册文件；[运行入口](app/src/main/java/com/example/duskmvx/plugins/PluginExampleActivity.kt)执行真实断言并展示结果。

## 构建

复制本目录到仓库外的独立目录，使用独立 Gradle 缓存运行（Windows 使用 gradlew.bat，其他平台使用 bash gradlew）：

    bash gradlew :app:verifyPublishedIdentity :app:verifyPluginServiceRegistries :app:testCoreOnlyDebugUnitTest :app:testLoggingOffDebugUnitTest :app:testLoggingOnDebugUnitTest :app:assembleCoreOnlyDebug :app:assembleLoggingOffDebug :app:assembleLoggingOnDebug :app:assembleCoreOnlyRelease :app:assembleLoggingOffRelease :app:assembleLoggingOnRelease

默认固定实际 SHA-256：AAR 为 `b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666`，KSP 分类器为 `c48c4d4aa7bee438e2534b7be2f3015b4a83738be70a5e7d46d56f181ba2aab6`。其他公开版本须同时指定 publishedVersion、publishedSha256 和 publishedKspSha256，可另传 publishedAarLocal 与已下载的归档比对；不允许混入候选参数。

维护者验证本地候选时，先在框架根目录使用 `bash gradlew :dawn:verifyCandidate` 取得候选，再在独立示例目录显式传入全部参数：

    gradlew.bat :app:verifyCandidateIdentity :app:verifyPluginServiceRegistries :app:testCoreOnlyDebugUnitTest :app:testLoggingOffDebugUnitTest :app:testLoggingOnDebugUnitTest :app:assembleCoreOnlyRelease :app:assembleLoggingOffRelease :app:assembleLoggingOnRelease -PcandidateRepository=C:/本次候选仓库 -PcandidateVersion=本次版本 -PcandidateAar=C:/本次候选.aar -PcandidateSha256=本次AAR摘要 -PcandidateKspSha256=本次处理器摘要

候选版本取自这次源码的 PUBLISH_VERSION；仓库路径、实际坐标和两个摘要共同标识本次本地制品，不用版本字符串单独判断身份。候选仓库只接受已存在的本地目录，并排他解析 io.github.asasa868:Dusk，防止回退到其他渠道。处理器使用同坐标的 ksp 分类器；verifyCandidateIdentity 保留为身份校验任务的兼容入口。

工具链沿用仓库当前的 Gradle9.9.2、AGP9.5.3、Kotlin2.4.21、KSP2.3.14、SDK37.2与JVM17，构建运行使用JDK21；最低系统为API26。构建不会因此扩大框架的最低要求。Release启用代码压缩和资源缩减，仅用本机开发签名便于安装，不是正式发行包。

## 三个运行场景

历史 1.1.0 的以下三配置于 2026-12-03 完成 Debug 与 R8 Release 六包验收，设备为 PESM10、Android 12 / API 31：安装包回读摘要一致、冷启动、真实服务与回调、日志开关和文件行为、50 次快照零副作用。仅核心每包 74 项断言，日志配置每包 78 项断言；三配置单测各 3 项，共 9 项。当前 1.4.0 的结果见[接入说明](../../docs/integration.md#已验证组合与已知限制)；其他设备或 API 级别未由此推断通过。

| 变体 | 核心调试值 | 日志插件 | 初始化后的实际总开关 |
|---|---|---|---|
| coreOnlyDebug / coreOnlyRelease | false | 未安装 | 未准备时为未知 |
| loggingOffDebug / loggingOffRelease | true | 已安装 | false |
| loggingOnDebug / loggingOnRelease | false | 已安装 | true |

安装对应APK后启动 PluginExampleActivity，页面显示运行结果；也可用 adb 的 am start 传入 evidenceToken，按 DUSK_PLUGIN_R8 日志标签获取带令牌的实际断言结果。每个场景应使用自己的应用包，首次运行前确保没有旧进程状态；三个包名分别为 com.example.duskmvx.plugins.core.release、com.example.duskmvx.plugins.off.release、com.example.duskmvx.plugins.on.release。

日志变体通过公开的 dTag 与 file 方法验证安装后的实际总开关，并由设备日志核对控制台输出。关闭时验证两个消息对象均未被格式化、没有日志文件且文件系统不变；开启时等待真实文件标记出现，另核对普通日志默认只输出控制台。当前没有公开的活动日志配置获取或替换入口，示例不调用 internal 方法、不使用反射，也不验证独立消费者无法执行的后续配置写入。仅核心变体始终不触碰日志工具。每个变体另外读取50次快照，核对状态、文件与目录、回调和崩溃处理器均无变化，并用设备日志核对快照读取区间没有额外输出。

服务探针发现框架服务与本示例服务后显式执行生命周期方法及前台任务，验证生成资源在压缩后的安装包内真实可用。普通 Application 的显式初始化本身不自动分发业务模块。示例没有为自身服务类附加保留规则，依赖随运行库交付的消费者规则。

构建报告、非零单测与真机运行分别验收。设备与API矩阵见[接入说明](../../docs/integration.md)，未列出的设备和版本不推断为已通过。
