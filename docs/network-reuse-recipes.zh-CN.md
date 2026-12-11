# 宿主网络复用配方

withClient 已随 1.3.0 公开发布，包含 1.2 开发周期实现的 SSE 与 WebSocket 宿主客户端显式借用工厂。依赖公开 1.3.0 及以上的工程可直接使用下文新工厂；旧版本 1.1.0 只支持旧构造器。

## 普通请求

在 DawnNetWork 子类中返回宿主客户端原实例：

```kotlin
override fun createOkhttpClient(): OkHttpClient = hostClient
```

宿主接管认证与传输配置；框架默认日志、请求拦截器及请求头处理不会自动追加，需由宿主明确配置。普通 HTTP 直接返回宿主客户端实例的原写法已无可运行示例；暮光阅读的 [WanRepository.kt](../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/WanRepository.kt#L46) 从 `super.createOkhttpClient()` 派生客户端，覆盖的只是派生写法。2.0 示例的统一网关见 [WanGateway.kt](../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/WanGateway.kt)，`DuskNetwork.execute` 复用宿主 `OkHttpClient`；1.x 的 SSE / WebSocket 用法模块已随迁移移除，流式协议入口保留在 `DuskSseClient` 与 `DuskWebSocketClient`。

## 事件流与长连接借用

```kotlin
val events = SseClient.withClient(SseConfig(eventsUrl), hostClient).connect()
val socket = WebSocketClient.withClient(socketUrl, hostClient)
```

```java
SseClient events = SseClient.withClient(config, hostClient);
WebSocketClient socket = WebSocketClient.withClient(socketUrl, hostClient);
```

工厂精确使用传入实例。宿主认证拦截器实际处理事件流和升级请求；新收集或新升级重新读取宿主动态认证，配置请求头仍应用。宿主超时、拦截器、内部重试、调度器、连接池及缓存保持原配置。长连接三项传输超时仅用于旧构造器，借用时重连预算和消息队列配置仍生效。

长时流式请求需要专用超时时，由宿主自行派生并继续拥有共享资源：

```kotlin
val streaming = hostClient.newBuilder()
    .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
    .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
    .retryOnConnectionFailure(false)
    .build()
```

框架重试与宿主内部恢复互相独立；认证后续请求、重定向需分别计数。

## 生命周期与所有权

事件流在收集时调用，正常结束不重连；取消仅取消本收集并释放响应体，错误状态或媒体类型通过流异常结束。宿主负责最终释放共享资源。

长连接构造后立即连接。借用实例 close() 永久停止消息与重连并请求握手；首次关闭起最多等待 5,000 毫秒，未结束则取消该套接字。未打开或无法入队立即取消；重复关闭不延时，迟到打开也取消。独立清理任务不关闭宿主线程池、不清池、不关闭缓存。

## 旧构造器边界

SseClient(config) 仍自建客户端，只能使用认证头快照，不运行宿主拦截器，令牌变化不自动更新。WebSocketClient(url, config, strategy) 仍自建客户端，没有宿主升级认证；认证消息不能替代升级认证，不应把令牌放进地址。

旧长连接 close() 保持原握手行为，不新增五秒兜底。1.3.0 保留原构造器及默认参数桥；使用新工厂时才显式借用宿主客户端。

[设计与未决问题](host-network-reuse-design.zh-CN.md)、[实际验证与未运行范围](host-network-reuse-verification.zh-CN.md)。
