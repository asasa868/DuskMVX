/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 示例单元测试装配
 *
 * 用 2.0 的测试替身替代 1.x 的 SharedPreferences 与自定义 Cookie 容器：
 * 存储走 `FakeKeyValueStore`，接口用可挂起的动态代理，取消与延迟都受测试调度器控制。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.JsonElement
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.startCoroutine

/** 把文本解析为统一 JSON 树，失败直接抛出序列化异常。 */
internal fun json(text: String): JsonElement = WanJson.parseToJsonElement(text)

/**
 * 构造可挂起的假接口。
 *
 * 调用参数去掉末尾的续体后原样记录；响应体在调用方协程上下文中执行，
 * 因此 `delay`、`withContext(NonCancellable)` 与取消语义都和真实实现一致。
 */
internal fun fakeWanApi(
    calls: MutableList<Pair<String, List<Any?>>>,
    respond: suspend (String, List<Any?>) -> JsonElement?,
): WanApi = Proxy.newProxyInstance(WanApi::class.java.classLoader, arrayOf(WanApi::class.java)) { _, method, args ->
    val values = args.orEmpty().dropLast(1)
    calls += method.name to values
    @Suppress("UNCHECKED_CAST")
    val continuation = args!!.last() as Continuation<JsonElement?>
    val work: suspend () -> JsonElement? = { respond(method.name, values) }
    var outcome: Result<JsonElement?>? = null
    var started = false
    val completion = Continuation<JsonElement?>(continuation.context) { result ->
        outcome = result
        // 同步完成由调用点直接返回；已经返回挂起标记时再把结果交还调用方续体。
        if (started) result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
    }
    work.startCoroutine(completion)
    started = true
    val value = outcome
    if (value != null) value.getOrThrow() else COROUTINE_SUSPENDED
} as WanApi

/** 内存存储装配的本地快照，落盘在非受限调度器上同步完成。 */
internal fun testStorage(store: KeyValueStore = FakeKeyValueStore()): WanStorage =
    WanStorage(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

/** 内存存储装配的会话容器。 */
internal fun testCookies(
    store: KeyValueStore = FakeKeyValueStore(),
    now: () -> Long = System::currentTimeMillis,
): DuskCookieJar = DuskCookieJar(store, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), now)

/** 模型装配：登录用户、内存存储与假接口。 */
internal fun testModel(
    calls: MutableList<Pair<String, List<Any?>>>,
    user: User = User(id = 99),
    respond: suspend (String, List<Any?>) -> JsonElement?,
): WanViewModel {
    val storage = testStorage().apply { saveUser(user) }
    return WanViewModel(WanClient(fakeWanApi(calls, respond), storage), testCookies())
}
