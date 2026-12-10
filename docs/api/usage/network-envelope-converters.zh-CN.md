# 网络信封与自定义转换器（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本公开网络层；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

需要处理非标准 `{code, msg, data}` JSON 响应体（嵌套节点、字符串或布尔业务码、根数组），或脱离 `DawnNetWork` 基类自行组装 Retrofit 的宿主开发者。

## 覆盖公开成员清单

- `DawnNetWork`：`getBaseUrl()`、`isDebug()`、`createRequestHeader()`、`addInterceptor()`、`createOkhttpClient()`、`getHttpResponseCode()`、`getResponseEnvelopeParser()`、`getErrorExceptionHandler()`、`getApiService()`
- `DawnHttpResult`：`Success(data)`、`Failure(code, message)`、`httpResponse`
- 响应契约与转换器：`IResponseCode`、`IResponseEnvelopeParser`、`DawnConverterFactory`（`create`、`createWithEnvelopeParser`）、`DawnCallAdapterFactory`、`DawnRequestBodyConverter`、`DawnResponseBodyConverter`、`DawnResponseJsonDeserializer`、`DawnRequestInterceptor`
- 错误模型与常量：`IErrorHandler`、`DawnErrorHandler`、`DawnException`、`DawnConstants.NetWorkConstants`

## 1. 顶层平铺信封：`IResponseCode`

适合根 JSON 对象直接包含整数状态码、消息与数据字段的接口；`IResponseCode` 按字面名称匹配，不解析点号嵌套路径。

<!-- snippet:begin id=network.envelope.response-code source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/NetworkEnvelopeSnippets.kt -->
```kotlin
/** 顶层平铺信封：通过 IResponseCode 指定字段字面名与成功状态码。 */
class FlatEnvelopeService(private val base: String) : DawnNetWork<EnvelopeDemoApi>(EnvelopeDemoApi::class.java) {
    override fun getBaseUrl() = base

    override fun isDebug() = false

    override fun createRequestHeader(builder: Request.Builder) = builder.header("X-Client", "dawn-snippet")

    override fun addInterceptor(): MutableList<Interceptor> = mutableListOf(
        Interceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-Trace", "1").build())
        }
    )

    override fun getHttpResponseCode(): IResponseCode = object : IResponseCode {
        override fun getCodeName() = "errorCode"
        override fun getMessageName() = "errorMsg"
        override fun getDataName() = "data"
        override fun isSuccessCode() = 0
    }

    override fun getErrorExceptionHandler(): IErrorHandler = object : IErrorHandler {
        override fun handleError(dawnException: DawnException) {
            // 业务码与消息仅在异常首次产生时分发一次，不要在此忽略未知错误
            if (dawnException.code == -1001) {
                throw IllegalStateException("需要重新登录：${dawnException.message}")
            }
        }
    }

    override fun createOkhttpClient(): OkHttpClient =
        super.createOkhttpClient().newBuilder().retryOnConnectionFailure(true).build()
}
```
<!-- snippet:end id=network.envelope.response-code -->

## 2. 嵌套信封与自定义成功条件：`IResponseEnvelopeParser`

字段存在层级嵌套、成功标志为字符串或布尔值，或同一服务存在不同包装结构时，重写 `getResponseEnvelopeParser()` 并返回实际数据节点（`JsonElement?`）；后续反序列化仍由 Gson 按接口声明类型处理。

<!-- snippet:begin id=network.envelope.custom-parser source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/NetworkEnvelopeSnippets.kt -->
```kotlin
/** 嵌套信封或非整数状态码：通过 IResponseEnvelopeParser 返回数据节点并交由 Gson 解析。 */
class NestedEnvelopeService(private val base: String) : DawnNetWork<EnvelopeDemoApi>(EnvelopeDemoApi::class.java) {
    override fun getBaseUrl() = base

    override fun isDebug() = false

    override fun createRequestHeader(builder: Request.Builder) = builder

    override fun getResponseEnvelopeParser(): IResponseEnvelopeParser = IResponseEnvelopeParser { root ->
        if (!root.isJsonObject) {
            throw JsonParseException("响应根节点必须是 JSON 对象")
        }
        val obj = root.asJsonObject
        val meta = obj.getAsJsonObject("meta") ?: throw JsonParseException("缺少响应 meta 节点")
        val status = meta.get("status")?.asString ?: throw JsonParseException("缺少业务状态字段")
        if (status != "OK") {
            throw DawnException(1001, meta.get("message")?.asString ?: "业务请求失败")
        }
        val result = obj.getAsJsonObject("result") ?: throw JsonParseException("缺少 result 节点")
        result.get("items") ?: throw JsonParseException("缺少 items 数据列表")
    }
}

fun consumeResult(result: DawnHttpResult<List<EnvelopeItem>>): String {
    val rawStatus = result.httpResponse?.code()
    return when (result) {
        is DawnHttpResult.Success -> "成功(${rawStatus ?: 200})：${result.data.size} 条"
        is DawnHttpResult.Failure -> "失败(${result.code})：${result.message}"
    }
}
```
<!-- snippet:end id=network.envelope.custom-parser -->

## 3. 脱离 `DawnNetWork` 独立组装 Retrofit

宿主已有自建 `Retrofit.Builder` 与 `OkHttpClient` 时，可通过 `DawnConverterFactory` 与 `DawnCallAdapterFactory` 静态工厂直接装配；推荐将 `DawnRequestInterceptor` 显式加入请求链以保留框架请求头处理。

<!-- snippet:begin id=network.envelope.standalone-retrofit source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/NetworkEnvelopeSnippets.kt -->
```kotlin
/** 不继承 DawnNetWork 时，独立组合转换器工厂、调用适配器与请求头拦截器。 */
fun createStandaloneRetrofit(baseUrl: String): Retrofit {
    val parser = IResponseEnvelopeParser { root ->
        if (!root.isJsonObject) throw JsonParseException("响应不是对象")
        root.asJsonObject.get("payload")
    }
    val customGson = GsonBuilder().serializeNulls().create()
    val errorHandler = DawnErrorHandler()
    val client = OkHttpClient.Builder()
        .addInterceptor(DawnRequestInterceptor())
        .build()

    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(DawnConverterFactory.createWithEnvelopeParser(customGson, parser, errorHandler))
        .addCallAdapterFactory(DawnCallAdapterFactory.create(errorHandler))
        .build()
}
```
<!-- snippet:end id=network.envelope.standalone-retrofit -->

## 4. 失败边界与常见陷阱

<!-- snippet:begin id=network.envelope.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/NetworkEnvelopeSnippets.kt -->
```kotlin
/** 失败边界：空 Gson 防护、无参工厂对比及错误码常量约定。 */
fun verifyEnvelopeFailureBoundaries(): List<Int> {
    val errorHandler = DawnErrorHandler()
    val parser = IResponseEnvelopeParser { element -> element }

    val nullGsonThrown = try {
        DawnConverterFactory.createWithEnvelopeParser(null, parser, errorHandler)
        false
    } catch (ex: DawnException) {
        ex.code == DawnConstants.NetWorkConstants.GSON_NULL_CODE
    }
    check(nullGsonThrown) { "传入空 Gson 必须抛出 GSON_NULL_CODE 异常" }

    // 允许传入默认实现构造不含定制头的普通 Retrofit
    DawnConverterFactory.createWithEnvelopeParser(parser, errorHandler)

    return listOf(
        DawnConstants.NetWorkConstants.GSON_NULL_CODE,
        DawnConstants.NetWorkConstants.RESPONSE_BODY_NULL_CODE,
        DawnConstants.NetWorkConstants.RESPONSE_EXCEPTION_NULL_CODE,
    )
}
```
<!-- snippet:end id=network.envelope.failure-boundaries -->

1. **解析器优先级覆盖**：同时重写 `getResponseEnvelopeParser()`（非空）与 `getHttpResponseCode()` 时，**仅生效 `IResponseEnvelopeParser`**，`IResponseCode` 被完全忽略；若返回 `null` 则完全沿用旧行为。
2. **返回 `null` / `JsonNull` 与缺失字段报错**：`IResponseEnvelopeParser.parse()` 返回 `null` 或 `JsonNull` 时走空体语义，异步结果映射为 `DawnHttpResult.Failure(RESPONSE_BODY_NULL_CODE, ...)`；若业务要求将缺字段视为协议格式错误，必须在 `parse()` 内显式抛出 `JsonParseException`。
3. **空 `Gson` 立即抛出异常**：向 `DawnConverterFactory.create(null, ...)` 或 `createWithEnvelopeParser(null, ...)` 传入 `null` 会立即抛出 `DawnException(GSON_NULL_CODE, "Gson is null")`。
4. **异步 `enqueue` vs 同步 `execute`**：`DawnCallAdapterFactory` 仅接管 `Call<DawnHttpResult<T>>`；异步遇到 `DawnException` 时 `IErrorHandler.handleError` 仅执行一次（`handleOnce`），并映射为 `Failure(RESPONSE_EXCEPTION_NULL_CODE, msg)`；而同步 `execute()` 遇非 2xx 会返回 `Response.error`，遇解析或业务异常直接向调用栈抛出。
5. **完全覆写 `createOkhttpClient()` 陷阱**：若在子类中直接构造新 `OkHttpClient` 而不基于 `super.createOkhttpClient().newBuilder()` 派生，`isDebug()` 日志拦截器、`addInterceptor()`、`createRequestHeader()` 与 `DawnRequestInterceptor` **都不会自动挂载**（参见 [宿主网络复用配方](../../network-reuse-recipes.zh-CN.md)）。
6. **并发无状态要求**：同一 `IResponseEnvelopeParser` 实例可能被 OkHttp 调度线程池并发调用，实现内部不得持有未同步的可变状态。
