# 宿主网络复用实现验证记录

所列示例工程已在示例瘦身时移除，路径保留作记录。

> 当前状态（2026-12-04）：本页的 1.2 开发工作已随 1.3.0 公开发布，独立示例默认消费 JitPack 1.3.0。下文保留开发阶段的坐标、命令、计数与未运行边界；“尚未发布”和“默认 1.1.0”均指当时状态。当前接入口径见[接入说明](integration.md)。

状态：已实现（1.2 开发中，2026-12-04）。基线 master@8b3e557a2918d2d71c77b7eab9d2013bce81fa80；六项前置改动已保留并更新，所有改动未暂存、未提交、未推送、未打标签、未发包、未触发远端流水线。版本与发布配置未变，新增能力尚未公开发布。

本节为本轮结论；文末保留前置研究和审阅历史，其“尚未实现”“禁止实现”等描述仅属于原先范围，已由 Owner 本轮直接授权取代。

## 实现与接口

两个伴生对象工厂带静态桥及默认参数重载，精确借用原客户端，不派生、不修改宿主配置。事件流配置没有超时字段，本轮不新增字段；长连接三项超时仍只影响旧构造器。借用关闭采用单调五秒截止时间、独立清理作用域、未打开或无法入队立即取消、迟到打开取消、重复关闭不延时；原构造器和原关闭行为保留。

实际执行项目 dawnApiDump、dawnApiUpdate、dawnApiCheck。旧接口成员 2,396 项零删除零修改；新增成员 16 项、伴生类型 2 个，包括两个伴生字段、五个静态重载、五个伴生重载、两个默认参数桥及两个私有构造访问所需的合成桥。原构造器及默认参数桥、数据类字段、组件方法和复制方法均未变。Java 测试实际调用两个工厂全部重载，Kotlin 测试实际运行传输。

## 最终运行结果

| 组别 | 通过 | 失败 | 错误 | 跳过 |
|---|---:|---:|---:|---:|
| 框架相关回归 | 99 | 0 | 0 | 0 |
| 渐进消费者相关回归 | 36 | 0 | 0 | 0 |
| 合计 | 135 | 0 | 0 | 0 |

框架九类：借用事件流 5、既有事件流 21、借用套接字 8、Java 工厂 1、既有套接字生命周期 6、响应调用 21、信封集成 14、信封解析 16、服务集成 7。

消费者四类：HostNetworkReuseTest 13、StreamingExampleTest 8、NetworkExampleTest 9、WebSocketClientLifecycleTest 6。原十一项覆盖和旧构造器缺口对照全部保留，新增两个受保护端点通过用例；未删除有效断言。

| 验收条件 | 最终判据 |
|---|---|
| 事件流认证、200 和事件、令牌轮换、配置头 | 通过；服务端真实检查认证，公开调用覆写入口证明原实例使用 |
| 401、503、错误媒体类型 | 通过；抛异常、不派发、不额外请求 |
| 正常结束与正文中断 | 通过；结束不重连，截断按一次预算重试，无完整事件派发 |
| 并发收集和取消 | 通过；两条同时存活，取消一条另一条仍完成 |
| 受保护升级、宿主拦截器 | 通过；升级实际成功码为 101，事件流普通成功码为 200 |
| 借用超时、重连预算与有限队列 | 通过；非法配置不触发自建客户端、预算和消息实际运行 |
| 正常握手、重复关闭、禁发及禁连 | 通过；对端握手、实际消息和额外请求分别检查 |
| 五秒强制取消 | 通过；真实传输失败在首次关闭后 4,500 至 6,500 毫秒内到达；前 2,500 毫秒未取消，重复关闭不延时 |
| 未打开、无法入队、迟到打开 | 通过；公开替身确定性控制竞态，无反射 |
| 终态撤销独立清理任务 | 通过；消息作用域取消后直接送达终态，超过五秒不再强制取消 |
| 共享资源及普通请求 | 通过；关闭前后池与线程检查，再真实异步探活 |
| 旧构造器认证负向对照 | 通过；事件流和升级缺失宿主认证仍为 401 |
| 源码调用与接口兼容 | 通过；Java 和 Kotlin 编译运行，旧成员逐项比较 |

框架组耗时 1 分 25 秒；接口检查与主示例 assembleDebug 成功，耗时 2 分 7 秒；渐进消费者组装与回归成功，耗时 1 分 36 秒。所有构建均由 bash gradlew 转发 Windows，使用隔离 WBUILD_ROOT 和无持久守护模式。

## 实际命令

以下在仓库根执行，完整环境与命令均保留于对应日志：

```sh
WBUILD_ROOT=C:/dev/DuskMVX-withClient-1.2 WBUILD_LOG=$PWD/build/wbuild/host-reuse-1.2-green.log bash gradlew :dawn:testDebugUnitTest --tests 'com.lzq.dawn.sseClient.*' --tests 'com.lzq.dawn.webSocket.*' --tests 'com.lzq.dawn.network.*' :dawn:dawnApiUpdate :dawn:generatePomFileForReleasePublication --no-daemon --console plain

WBUILD_ROOT=C:/dev/DuskMVX-withClient-1.2 WBUILD_LOG=$PWD/build/wbuild/host-reuse-1.2-api-check.log bash gradlew :dawn:dawnApiCheck :examples:modules:app:assembleDebug --no-daemon --console plain

WBUILD_ROOT=C:/dev/DuskMVX-withClient-1.2 WBUILD_LOG=$PWD/build/wbuild/host-reuse-1.2-consumer.log bash gradlew -p examples/gradual-integration :app:assembleDebug :app:testDebugUnitTest --tests com.example.duskmvx.gradual.HostNetworkReuseTest --tests com.example.duskmvx.gradual.StreamingExampleTest --tests com.example.duskmvx.gradual.NetworkExampleTest --tests com.example.duskmvx.catalog.streamingremaining.WebSocketClientLifecycleTest -PcandidateRepository=C:/dev/DuskMVX-withClient-1.2/validation-repository -PcandidateVersion=1.1.0 -PcandidateAar=C:/dev/DuskMVX-withClient-1.2/validation-repository/io/github/asasa868/Dusk/1.1.0/Dusk-1.1.0.aar -PcandidateSha256=84d98ce7a1dc08c0f4461cbec8f4afad0e0c3ab86a4f65a159286bfe7f71f2f7 --no-daemon --console plain
```

独立消费者通过已有参数和摘要门禁，消费本轮实际归档及生成依赖描述的临时本地副本；未调用任何发布任务。此处 1.1.0 仅为版本号未变下的本地验证身份，不代表公开版本已有新增接口。消费者归档与最终框架归档摘要完全相等；未修改默认依赖、工具链或发布配置。

## 证据与可重复门禁

以下以仓库根为起点：

- 框架最终快照：build/wbuild/20261204-084151-e9b8eb7e/；原始结果位于 dawn/build/test-results/testDebugUnitTest/TEST-*.xml，包含源码摘要、报告、生成清单和框架归档。
- 接口及主示例：build/wbuild/20261204-084307-0379f7dc/；含 dawn/build/abi/generated/dawn.api、主示例安装包与源码摘要。
- 消费者：build/wbuild/20261204-084423-82597deb/；结果位于 examples/gradual-integration/app/build/test-results/testDebugUnitTest/TEST-*.xml，另含报告、安装包及 outputs/api-evidence/dependency-identity.txt。
- 完整命令输出：build/wbuild/host-reuse-1.2-green.log、host-reuse-1.2-api-check.log、host-reuse-1.2-consumer.log。
- 验证归档复制：build/wbuild/host-reuse-1.2-validation-source.log；进程和回收：build/wbuild/host-reuse-1.2-cleanup.log。
- 接口差异、门禁源码、结果和流程记录：.claude/workflow/evidence/host-reuse-1.2/ 下的 api-diff.json、gate.py、gate.log、gate.json、scene-check.log、scene-resolve.log、memory-review.log。
- 实际执行 python3 .claude/workflow/evidence/host-reuse-1.2/gate.py 通过：核对 135 项原始计数及零失败、源码快照摘要、仅增接口、两组安装包、归档身份、未暂存和工作区边界。

三个场景脚本已运行：版本全部一致、场景 none；发现其他项目记忆 duola-server-storage-budget.md 已 129 天未更新，本任务未越界修改。

## 失败与修复记录

首轮 98 项中一项失败，原因是无应答夹具从服务端失败回调观察客户端取消，但服务端收到关闭帧后不再读帧；已改为公开覆写入口观察真实客户端传输终态。第二轮因测试使用内部客户端构造器而编译失败，改为公开无参构造及转发入口。第三轮 99 项行为断言通过，但模拟服务仍等待自己的关闭信号，导致收尾失败；现仅在全部行为断言结束后释放服务端关闭等待，未降低原时间和行为断言。

原失败日志为 build/wbuild/host-reuse-1.2.log、host-reuse-1.2-final.log、host-reuse-1.2-verified.log，对应快照 20261204-083035-1d192870、20261204-083554-6bc3e245、20261204-083833-8f572d1d。全部保留，不以最终通过覆盖历史。既有弃用提示和安卓平台探测回退输出保留，未屏蔽日志或删除断言。

## 未运行与剩余风险

- 框架全部测试、消费者全集、设备安装与交互、生产端点：未运行，仅运行所列相关回归及构建。
- 旧消费者字节码不重新编译直接运行：未执行；完整接口及默认桥已核对，不能以源码重编译冒充字节码运行。
- 真实认证刷新器、证书、代理、缓存及多协议压力：未运行；客户端原样借用和受控资源测试不能替代生产验证。
- 外部消费者证据与独立专项审阅仍待后续安排；本轮完成关闭、锁顺序、竞态和接口自查，没有启动辅助代理。
- 无 Unreleased 段，未改版本条目、版本号、发布配置或公开渠道状态。

## 资源收尾

构建及测试活动进程数确认零，测试宿主自行释放线程池与连接；未启动设备或运行服务。远端六个快照与临时验证目录先打印实际路径并严格核对，再通过系统回收站回收，未永久删除。本地源码归档、报告、安装包与证据按交付保留；实时终端关闭回执另存证据目录，交付前复查无暂存和无提交。

## 历史前置与审阅记录

以下结论、数量与未运行范围仅属于其注明的前置快照，不作为本轮新增能力证据。

### 宿主网络复用案例验证记录

日期：2026-12-04；基线：`master@8b3e557a2918d2d71c77b7eab9d2013bce81fa80`。本轮仅四个新增文件，全部保持未暂存、未提交；没有改框架、发布配置或本地配置，没有推送、标签、发布、远端流水线、公开事项或合并请求操作。

审阅修订的最终结论与证据见文末“独立审阅修订闭环”；以下首轮与审阅前记录保留原始结果，不将旧源码的门禁结果视为修订后结果。

#### 改动与入口

| 文件与行号 | 改动 |
|---|---|
| `examples/gradual-integration/app/src/main/java/com/example/duskmvx/gradual/HostNetworkReuseExample.kt:24` | 新增普通请求消费者，`:29` 原样返回宿主客户端 |
| `examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/HostNetworkReuseTest.kt:50` | 独立回环服务、动态宿主认证、预热共享连接；`:70` 清理；`:84` 起十一个实际网络场景；受审阅影响的断言见文末逐项记录 |
| `docs/host-network-reuse-design.zh-CN.md:16` | 当前实现精确行号评估；`:80` 最小接口草案；`:131` 所有权；`:149` 错误与生命周期；`:163` 完整场景及未来测试 |
| 本文件 | 真实命令、结果、证据与未验证范围 |

#### 实际命令与结果

##### 流程入口与只读检查

已运行三个场景脚本并阅读流程入口、方案设计与验证底板；未修改任何本地流程配置。场景检查返回“全部一致”，场景解析返回“none”；记忆审阅发现其他项目的 `duola-server-storage-budget.md` 已有 129 天未更新，本任务不对其他项目记忆作改动。项目根存在代码索引，已先通过代码图梳理三个网络入口及调用方，再读取未覆盖的构建和文档资料。

##### 首轮消费者运行

```sh
WBUILD_ROOT=C:/dev/DuskMVX-host-network-reuse \
WBUILD_LOG=/Users/macbook/LZQ/private_project/DuskMVX/build/wbuild/host-network-reuse.log \
bash gradlew -p examples/gradual-integration :app:testDebugUnitTest \
  --tests com.example.duskmvx.gradual.HostNetworkReuseTest \
  --no-daemon --console plain --info
```

结果：退出码 0，十项测试通过，失败 0、错误 0、跳过 0；构建耗时 1 分 14 秒。此轮之后增加首事件后主动取消场景，并补强宿主预热连接在关闭前后的保留断言，故最终证据以下一轮为准。

证据根目录：`build/wbuild/20261204-074222-126721c5/`；完整日志：`build/wbuild/host-network-reuse.log`。

##### 审阅前组装与相关回归

```sh
WBUILD_ROOT=C:/dev/DuskMVX-host-network-reuse \
WBUILD_LOG=/Users/macbook/LZQ/private_project/DuskMVX/build/wbuild/host-network-reuse-final.log \
bash gradlew -p examples/gradual-integration :app:assembleDebug :app:testDebugUnitTest \
  --tests com.example.duskmvx.gradual.HostNetworkReuseTest \
  --tests com.example.duskmvx.gradual.StreamingExampleTest \
  --tests com.example.duskmvx.gradual.NetworkExampleTest \
  --tests com.example.duskmvx.catalog.streamingremaining.WebSocketClientLifecycleTest \
  --no-daemon --console plain --info
```

结果：退出码 0，示例组装成功，四个测试类共三十四项全部通过，失败 0、错误 0、跳过 0；构建耗时 1 分 8 秒。测试结果时间戳使用协调世界时，开始于 `2026-12-03T23:48:36.980Z`；文件名日期沿用实际开发机记录的 2026-12-04，不把两种时区显示误判为两次不同验证。

| 测试类 | 通过 | 失败／错误／跳过 |
|---|---:|---|
| `HostNetworkReuseTest` | 11 | 0／0／0 |
| `StreamingExampleTest` | 8 | 0／0／0 |
| `NetworkExampleTest` | 9 | 0／0／0 |
| `WebSocketClientLifecycleTest` | 6 | 0／0／0 |
| 合计 | 34 | 0／0／0 |

沿用现有独立消费者的坐标与摘要门禁，实际依赖为 `com.github.asasa868:DuskMVX:1.1.0`，归档摘要为 `4ded6e3984b1fd4b6d3337e8d5a6631bd34b4d65174940abf30daf97dd38ec2d`。未发布本地候选或变更固定坐标。实际构建工具版本为 Gradle 9.9.2、安卓构建插件 9.5.3、Kotlin 2.4.21、符号处理插件 2.3.14；构建机使用 Java 21。

##### 十一个新增场景逐项验收

| 场景 | 结果与判据 |
|---|---|
| 普通请求复用 | 通过；框架服务使用宿主认证拦截器，令牌轮换进入后续请求，连接内序号连续 |
| 宿主三协议正对照 | 通过；宿主普通请求、事件流读取、长连接升级均带认证头；派生客户端调度器和连接池身份相同 |
| 框架事件流正常结束 | 通过；手工认证头到达服务端，完整事件到达后正常结束，无重连；宿主拦截器没有执行 |
| 框架事件流认证缺口 | 通过负向断言；受保护端点实际返回 401，宿主认证拦截器未执行 |
| 事件流状态错误 | 通过；401、503 均抛异常，不把正文派发为事件，也没有内部状态重试 |
| 事件流传输中断 | 通过；两次响应均在正文中断，按一次重试预算耗尽后抛异常，无第三次请求 |
| 事件流挂起时取消 | 通过；服务端收到真实请求后取消收集，任务结束，无重试 |
| 事件流读取中取消 | 通过；收到首个完整事件后取消正在读取的限速长正文，无重试 |
| 框架长连接认证缺口 | 通过负向断言；受保护升级请求未带宿主认证头，实际返回 401 |
| 长连接正常关闭 | 通过；升级成功、服务端确认关闭握手、重复关闭可用、关闭后发送不会触发新连接 |
| 长连接失败后关闭 | 通过；先实际收到 503，随后关闭，超过重试间隔的观察窗口内没有新请求 |

所有框架关闭或取消场景均在新的宿主异步探活之前检查预热的空闲连接仍存在，并检查宿主线程池未关闭；探活成功后再确认连接池可用。宿主原生升级正对照会消费自己的空闲连接，因此只对该正对照豁免“原空闲连接必须仍在”的断言，不改变框架关闭场景的验收。

##### 日志中的已知环境提示

纯虚拟机传输测试的网络库平台探测输出安卓日志方法未模拟的提示并回退；既有普通请求回归在 Windows 的安卓模拟环境中输出读取 `/proc/0/cmdline` 的文件不存在堆栈。此外构建提示既有弃用接口。上述原始输出均保留，四份测试结果明确记录失败和错误为零；没有屏蔽日志、修改既有断言或降低通过门槛，也没有为消除提示修改环境或安装工具。

#### 审阅前证据路径

以下路径均位于仓库根目录下，构建证据保留在已忽略的构建目录：

- 最终完整命令、远端调用及输出：`build/wbuild/host-network-reuse-final.log`。
- 最终源码归档与逐文件摘要：`build/wbuild/20261204-074653-3ecccd05/source.tgz`、同目录 `source-manifest.json`。
- 最终测试结果：`build/wbuild/20261204-074653-3ecccd05/examples/gradual-integration/app/build/test-results/testDebugUnitTest/TEST-*.xml`。
- 可阅读测试报告：`build/wbuild/20261204-074653-3ecccd05/examples/gradual-integration/app/build/reports/tests/testDebugUnitTest/index.html`。
- 组装产物：`build/wbuild/20261204-074653-3ecccd05/examples/gradual-integration/app/build/outputs/apk/debug/app-debug.apk`，仅构建、未安装。
- 实际依赖身份和编译类摘要：同一构建的 `outputs/api-evidence/dependency-identity.txt`、`compiled-files.json`。
- 产物存在性与运行结果门禁：`build/wbuild/host-network-reuse-gate.py`、`build/wbuild/host-network-reuse-gate.json`。实际执行 `python3 build/wbuild/host-network-reuse-gate.py`，退出码 0；门禁核对四个交付文件、源码与已运行快照摘要、四类测试计数、安装包存在性与摘要、编译类摘要、固定归档身份和工作区边界，全部通过。
- 进程退出及回收：`build/wbuild/host-network-reuse-cleanup.log`。

#### 复用结论与最小建议

普通请求：现有受保护覆写点足够，直接返回宿主客户端即可；无需增加接口。事件流：只能复制请求头，不能注入宿主客户端或共享其认证拦截器、线程池、连接池。长连接：既不能注入客户端，也不能为升级请求设置宿主认证头。宿主原生正对照的三协议成功不构成后两类框架共享验收。

建议仅在外部消费者证据和所有权审阅通过后增加两个显式借用工厂：`SseClient.withClient(config, client, callback)` 与 `WebSocketClient.withClient(url, client, config, strategy)`；保留原构造器、默认行为与默认参数桥。宿主拥有共享资源，框架只能结束自己创建的调用、响应体、套接字和协程。完整签名、Java 调用、配置优先级及虚拟机兼容计划见设计说明。

#### 未运行与仍待满足

- 尚不存在的框架事件流和长连接客户端注入测试、真正共享资源下的并发取消与所有权验收：未运行，本轮禁止实现公开接口。
- 未来注入接口的 Java 重新编译与旧字节码兼容运行：未运行；本轮只编译现有消费者与既有 Java 测试源码，兼容策略已设计。
- 框架完整回归、完整消费者全集、发布构建和发布门禁：未运行，本轮没有框架及发布改动。
- 真机安装、设备交互、生产端点、实际令牌刷新器、证书与代理：未运行，本轮为受控回环案例。
- 外部消费者证据、所有权设计审阅：未完成，模拟案例不能替代；不宣布 1.2 已立项。

#### 审阅前资源收尾

测试逐项停止受控服务并关闭宿主线程池；无法通过现有公开接口显式关闭的框架内部传输资源，由已退出的测试工作进程回收。远端复查本轮构建与测试相关进程数为零；打印并核对两个快照的实际路径后，已通过系统回收站回收快照及其空父目录，未使用永久删除。

本轮创建的三个实时终端均已关闭，终端回执确认对应进程已终止；没有新增服务、设备、端口、后台等待或守护进程遗留。源码归档、测试结果、安装包和日志作为交付证据保留于构建目录，工作区四个新增源文件与文档保持未暂存、未提交。

#### 独立审阅修订闭环

独立只读审阅指出一项重要意见与六项次要意见；本次只修订设计、测试和本记录，不实现工厂或强制关闭路径，不修改框架及发布配置。

| 审阅项 | 修正及验收口径 |
|---|---|
| 1．有界强制关闭 | 设计 `:111` 固定借用模式关闭契约；`:138` 所有权表明确最多等待 5,000 毫秒握手，超时仅取消本实例套接字，未打开或关闭无法入队则立即取消；`:143` 明确单调截止时间、清理任务独立于已取消作用域、终态撤销、迟到打开回调取消及重复关闭不延时；`:183` 的未来测试只验证该既定契约，不再保留决策 |
| 2．三项超时 | 设计 `:107` 明确连接、读取、写入三项配置均只用于旧构造器自建客户端，注入模式保留宿主三项设置 |
| 3．两层重试 | 设计 `:109` 区分框架重试预算与宿主单次调用内部连接故障恢复，建议宿主流式派生客户端显式关闭内部连接故障重试，并另行统计认证和重定向；当前两次请求断言仅适用于固定正文中断场景，不能移作注入模式出站上界 |
| 4．源码行号 | 设计 `:153` 的正常结束改为 `SseClient.kt:124`，`:155` 的事件编号请求头构造改为 `:58` 至 `:64` |
| 5．中断事件边界 | 测试 `:181` 的截断正文去掉所有事件结束空行，任意截断位置都不可能形成完整事件，保留异常、两次请求与无第三次请求断言 |
| 6．连接归还竞态 | 测试 `:337` 的异步探活回调在响应体作用域退出后再通知结果；尾部保留原有空闲连接断言，`:357` 增加最多 5,000 毫秒、每 10 毫秒检查一次的有界等待，不降低条件 |
| 7．关闭后消息 | 测试 `:260` 为服务端新增实际消息记录；关闭前发送的消息必须先被记录，`:276` 独立断言关闭后发送不得再产生消息；另行检查没有新请求，保留原有握手、重复关闭与宿主探活断言 |

##### 修订后实际命令

```sh
WBUILD_ROOT=C:/dev/DuskMVX-host-network-reuse \
WBUILD_LOG=/Users/macbook/LZQ/private_project/DuskMVX/build/wbuild/host-network-reuse-review.log \
bash gradlew -p examples/gradual-integration :app:assembleDebug :app:testDebugUnitTest \
  --tests com.example.duskmvx.gradual.HostNetworkReuseTest \
  --tests com.example.duskmvx.gradual.StreamingExampleTest \
  --tests com.example.duskmvx.gradual.NetworkExampleTest \
  --tests com.example.duskmvx.catalog.streamingremaining.WebSocketClientLifecycleTest \
  --no-daemon --console plain --info
```

结果：退出码 0，示例组装成功，四个测试类共三十四项全部通过，失败 0、错误 0、跳过 0；构建耗时 1 分 6 秒。没有新增或移除测试，原十一项案例和二十三项回归均重新实际执行。

| 修订后测试类 | 通过 | 失败／错误／跳过 |
|---|---:|---|
| `HostNetworkReuseTest` | 11 | 0／0／0 |
| `StreamingExampleTest` | 8 | 0／0／0 |
| `NetworkExampleTest` | 9 | 0／0／0 |
| `WebSocketClientLifecycleTest` | 6 | 0／0／0 |
| 合计 | 34 | 0／0／0 |

原始测试结果从 `2026-12-04T00:08:20.735Z` 开始，新增案例类结果时间为 `2026-12-04T00:08:21.616Z`；远端构建结束时间为 `2026-12-04T00:08:29.6362700Z`。修订后仍沿用相同固定公开归档和既有门禁，未修改依赖或构建配置；原有环境提示如实保留。

修订后证据均位于仓库根目录下：

- 完整命令、远端调用及输出：`build/wbuild/host-network-reuse-review.log`。
- 源码归档与逐文件摘要：`build/wbuild/20261204-080639-3691f352/source.tgz`、同目录 `source-manifest.json`。
- 四份原始测试结果：`build/wbuild/20261204-080639-3691f352/examples/gradual-integration/app/build/test-results/testDebugUnitTest/TEST-*.xml`。
- 可阅读报告：`build/wbuild/20261204-080639-3691f352/examples/gradual-integration/app/build/reports/tests/testDebugUnitTest/index.html`。
- 组装产物：同一构建的 `outputs/apk/debug/app-debug.apk`，摘要为 `e10f581a023cb9b949e5248c973b417646cfced57a67702001f6ba02a4c39e0d`。普通请求主代码未变，安装包与审阅前相同；修订测试重新编译运行，未以旧结果代替。
- 实际依赖身份和编译类摘要：同一构建的 `outputs/api-evidence/dependency-identity.txt`、`compiled-files.json`。
- 本轮产物门禁：执行 `python3 build/wbuild/host-network-reuse-review-gate.py`，退出码 0；结果为 `build/wbuild/host-network-reuse-review-gate.json`。继续校验四项交付文件、源码快照及归档摘要、四类测试计数、安装包和编译类摘要、固定归档身份及未暂存未提交边界。修订测试源码摘要为 `ae84447755fca1a93fe57b6419a7d6e17ca27698cae06a44f667fab4694da40a`，与实际运行快照一致。
- 进程退出及回收：`build/wbuild/host-network-reuse-review-cleanup.log`，确认匹配构建与测试进程数为零；打印实际路径后，已通过系统回收站回收本轮快照及空父目录，未使用永久删除。

修订后未运行范围：借用模式 5,000 毫秒强制取消、宿主两层重试组合、真正共享资源下的并发取消与所有权、未来工厂的源码及虚拟机兼容、真机和生产端点均未运行；前两项已固定契约或计数边界，后续只验证实现。外部消费者门槛和设计后续审阅仍待满足，不以本轮正常握手测试声称对端不应答的有界取消已经实现。

本次修订只改设计、测试和验证记录三份文件；上一轮普通请求消费者保持不变，整个工作区四份新增文件仍全部未暂存、未提交。本轮创建的构建和运行日志两个实时终端均已关闭，终端回执确认进程已终止，没有新增后台服务、设备、端口或等待任务遗留；本地构建结果与日志继续作为交付证据保留。
