# Kotlin 插件式初始化独立示例

本示例消费当前源码生成的本地 Maven 候选，演示尚未发布的 1.1 核心与日志插件。公开 JitPack 1.0.1 不含这些入口；本目录不修改另外两个公开消费者的默认坐标，也不使用框架源码工程或复合构建替代制品消费。

[完整中文用法](../../docs/api/usage/plugin-initialization.zh-CN.md)涵盖最小接入、只装核心、独立开关、幂等与冲突、只读诊断及旧入口共存。[应用入口](app/src/main/java/com/example/duskmvx/plugins/PluginExampleApplication.kt)保留普通 Application；[服务实现](app/src/main/java/com/example/duskmvx/plugins/PluginLifecycle.kt)由 KSP 生成注册文件；[运行入口](app/src/main/java/com/example/duskmvx/plugins/PluginExampleActivity.kt)执行真实断言并展示结果。

## 构建

先在框架源码根目录使用标准入口生成候选：

    bash gradlew :dawn:verifyCandidate

开发环境会转发至 Windows 独占快照，并回传候选仓库、AAR、处理器及报告。以该次结果中的真实文件计算摘要，再复制本示例到仓库外的独立目录，指定以下参数；不要把候选标作公开版本，也不要通过更换公开1.0.1的字节来运行本示例。

    gradlew.bat :app:verifyCandidateIdentity :app:verifyPluginServiceRegistries :app:testCoreOnlyDebugUnitTest :app:testLoggingOffDebugUnitTest :app:testLoggingOnDebugUnitTest :app:assembleCoreOnlyRelease :app:assembleLoggingOffRelease :app:assembleLoggingOnRelease -PcandidateRepository=C:/本次候选仓库 -PcandidateVersion=本次版本 -PcandidateAar=C:/本次候选.aar -PcandidateSha256=本次AAR摘要 -PcandidateKspSha256=本次处理器摘要

候选版本取自这次源码的 PUBLISH_VERSION；仓库路径、实际坐标和两个摘要共同标识本次未发布制品，不用版本字符串单独判断身份。候选仓库只接受已存在的本地目录，并排他解析 io.github.asasa868:Dusk，防止回退到其他渠道。处理器使用同坐标的 ksp 分类器。

工具链沿用仓库当前的 Gradle9.9.2、AGP9.5.3、Kotlin2.4.21、KSP2.3.14、SDK37.2与JVM17，构建运行使用JDK21；最低系统为API26。构建不会因此扩大框架的最低要求。Release启用代码压缩和资源缩减，仅用本机开发签名便于安装，不是正式发行包。

## 三个运行场景

| 变体 | 核心调试值 | 日志插件 | 初始化后的实际总开关 |
|---|---|---|---|
| coreOnlyRelease | false | 未安装 | 未准备时为未知 |
| loggingOffRelease | true | 已安装 | false |
| loggingOnRelease | false | 已安装 | true |

安装对应APK后启动 PluginExampleActivity，页面显示运行结果；也可用 adb 的 am start 传入 evidenceToken，按 DUSK_PLUGIN_R8 日志标签获取带令牌的实际断言结果。每个场景应使用自己的应用包，首次运行前确保没有旧进程状态；三个包名分别为 com.example.duskmvx.plugins.core.release、com.example.duskmvx.plugins.off.release、com.example.duskmvx.plugins.on.release。

日志变体通过公开的 dTag 与 file 方法验证安装后的实际总开关，并由设备日志核对控制台输出。关闭时验证两个消息对象均未被格式化、没有日志文件且文件系统不变；开启时等待真实文件标记出现，另核对普通日志默认只输出控制台。当前没有公开的活动日志配置获取或替换入口，示例不调用 internal 方法、不使用反射，也不验证独立消费者无法执行的后续配置写入。仅核心变体始终不触碰日志工具。每个变体另外读取50次快照，核对状态、文件与目录、回调和崩溃处理器均无变化，并用设备日志核对快照读取区间没有额外输出。

服务探针发现框架服务与本示例服务后显式执行生命周期方法及前台任务，验证生成资源在压缩后的安装包内真实可用。普通 Application 的显式初始化本身不自动分发业务模块。示例没有为自身服务类附加保留规则，依赖随运行库交付的消费者规则。

构建报告、非零单测与真机运行分别验收。设备与API矩阵见[接入说明](../../docs/integration.md)，未列出的设备和版本不推断为已通过。
