# 1.2 宿主网络复用设计

> 当前状态（2026-12-04）：本页的 1.2 开发工作已随 1.3.0 公开发布，独立示例默认消费 JitPack 1.3.0。下文保留开发阶段的坐标、命令、计数与未运行边界；“尚未发布”和“默认 1.1.0”均指当时状态。当前接入口径见[接入说明](integration.md)。

状态：已实现（1.2 开发中，2026-12-04）。Owner 已直接授权启动 1.2，取代此前仅保留配方的结论；尚未发布，不更改版本号。开发基线为 master@8b3e557a2918d2d71c77b7eab9d2013bce81fa80。

## 范围与历史基线

前置案例证明普通请求可通过现有覆写点复用宿主客户端，而旧事件流与长连接构造器均自建客户端，无法继承宿主认证。该负向对照保留，新增能力通过显式工厂进入；不引入全局注册器、请求头参数或数据类字段。仓库受控案例不能替代外部业务证据；实际命令和结果见[验证记录](host-network-reuse-verification.zh-CN.md)。

## V120-01：已实现接口与优先级

两个工厂均声明在伴生对象，带静态桥与默认参数重载：

```kotlin
@JvmStatic
@JvmOverloads
fun withClient(config: SseConfig, client: OkHttpClient, callback: SseCallback? = null): SseClient

@JvmStatic
@JvmOverloads
fun withClient(
    url: String,
    client: OkHttpClient,
    config: WebSocketConfig = WebSocketConfig(),
    strategy: WebSocketStrategy = DefaultWebSocketStrategy(),
): WebSocketClient
```

实现入口分别为 dawn/src/main/java/com/lzq/dawn/sseClient/SseClient.kt 和 dawn/src/main/java/com/lzq/dawn/webSocket/WebSocketClient.kt。注入在首次调用或升级前固定，精确使用传入客户端，不派生、不改配置。宿主拦截器处理事件流与升级请求；事件流配置请求头仍按现状应用，宿主拦截器可按自身规则覆盖。每次收集都会重新经过宿主认证，令牌轮换不再受配置快照限制。

长连接配置中的连接、读取、写入超时仅用于旧构造器自建客户端；借用模式使用宿主三项超时。事件流当前配置只有地址、请求头、重试次数和延迟，没有超时字段；本轮不增加字段。框架重连预算与消息队列配置保持生效。

需要流式专用配置，由宿主自行派生：

```kotlin
val streaming = hostClient.newBuilder()
    .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
    .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
    .retryOnConnectionFailure(false)
    .build()
val events = SseClient.withClient(SseConfig(eventsUrl), streaming).connect()
val socket = WebSocketClient.withClient(socketUrl, streaming)
```

派生实例共享资源仍归宿主。框架重试与宿主单次调用内部恢复是两层预算；认证后续请求、重定向另计，框架预算不等于所有故障下服务端请求数上界。

Java 可直接调用 SseClient.withClient(config, hostClient) 与 WebSocketClient.withClient(url, hostClient)。

## 兼容边界

原公开双参数事件流构造器、三参数长连接构造器及默认参数桥、顺序、默认值、可见性、构造即连接行为均保留；内部新增私有构造路径。旧事件流仍自建默认客户端，旧长连接仍按配置创建客户端；旧关闭路径只请求正常握手。

不修改配置数据类、组件方法或复制方法。接口清单通过项目 dawnApiDump、dawnApiUpdate、dawnApiCheck 任务生成和核对，旧条目逐类比较，只允许新增伴生对象及工厂符号。Kotlin 与 Java 源码测试实际执行；旧字节码验证范围单列，不以重新编译冒充。

## V120-02：所有权与关闭规则

| 资源 | 所有者 | 框架允许 | 框架禁止 |
|---|---|---|---|
| 宿主客户端及派生实例 | 宿主 | 原样借用 | 修改其超时、拦截器、重试或资源 |
| 调度线程池、连接池、缓存 | 宿主 | 保持可用 | 全局取消、关闭线程池、清池或关闭缓存 |
| 事件流单次调用和响应体 | 本次收集 | 结束时取消自己的调用、响应体和重试 | 干扰其他收集或宿主请求 |
| 借用套接字、消息和重连任务 | 当前实例 | 永久停止、正常握手、有界取消 | 关闭后发送或重连、干扰其他实例 |
| 旧构造器自建客户端 | 框架实例 | 保持旧关闭行为 | 自动套用借用新契约 |

首次 close() 起采用单调时钟计算固定 5,000 毫秒截止时间。先永久禁止发送和重连，取消本实例消息及重连作用域，再请求正常关闭握手；未打开或请求无法入队立即取消该套接字，到期仍未结束则调用该套接字 cancel()。

清理任务使用独立作用域；关闭或传输失败回调在消息作用域之外撤销任务，强制取消后释放。重复关闭不延时、不重复创建任务；迟到打开回调取消其携带套接字。同步终态回调也不会在终态后重启任务。全过程不关闭宿主客户端或共享资源。

## V120-03：错误、重试、结束和取消

| 场景 | 行为 |
|---|---|
| 事件流正常结束 | 不重连，未闭合事件不补派发 |
| 401、503、错误媒体类型 | 抛输入输出异常，不派发正文、不按状态重试 |
| 事件流正文中断 | 按配置预算重试，携带已提交事件编号 |
| 事件流主动取消 | 仅取消本收集调用和重试 |
| 多次收集 | 调用、状态、预算独立，认证重新经过宿主 |
| 长连接失败 | 预算和退避保留，打开仍清零失败预算 |
| 借用长连接关闭 | 永久禁发和禁连，最多五秒握手，终态独立清理 |
| 旧长连接关闭 | 保留原有握手请求和协程取消，不新增五秒兜底 |

## V120-04：验收与消费者

框架测试位于 dawn/src/test/java/com/lzq/dawn/sseClient/BorrowedSseClientTest.kt、webSocket/BorrowedWebSocketClientTest.kt 和 webSocket/BorrowedFactoriesJavaTest.java。通过本地受控服务验证认证、轮换、错误、正文中断、正常结束、取消、握手、无应答超时、重复关闭、迟到打开、宿主异步探活和空闲连接保留；不以反射检查私有状态代替传输。

消费者 HostNetworkReuseExample 同时展示普通请求覆写及两类工厂；其测试保留原十一项有效覆盖与旧构造器认证缺口，增加两个受保护端点正向用例。本轮消费者使用实际生成归档的隔离验证来源和摘要门禁；默认公开 1.1.0 不提供新接口，新增示例需显式使用本轮归档。没有更改默认坐标、版本或发布配置。

## 未决问题与后续审阅点

- 外部消费者、业务流程和接入成本仍待收集，受控案例不能替代。
- 静态工厂及传入配置优先已由本轮授权确定，实际接口差异须门禁验证。
- 自建客户端是否需要额外释放生命周期另行审阅，本轮不新增关闭接口。
- 结构化事件流错误和响应头未实现，不扩大本轮接口范围。
- 认证刷新和握手失败重试分类仍由宿主与业务边界负责，没有新增统一策略。
- 真实认证刷新器、证书、代理、缓存及多协议并发压力验收仍待安排，以验证记录为准。
