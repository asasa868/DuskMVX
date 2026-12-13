/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 05:20
 * @version 2.4.0
 * @description: 线程安全的持久化 Cookie 容器
 *
 * 读走内存快照，写异步落盘；同一域、路径、名称后写覆盖，过期项读取时剔除且不再恢复。
 * 存储按域命名空间拆分键，登出时既能整体清除，也能只清除指定域。
 */
package com.lzq.dusk.session

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * 持久化 Cookie 容器。
 *
 * 线程安全：读走内存快照，写异步落盘；按域、路径、名称合并。
 * OkHttp 的 [loadForRequest] 是同步调用，因此首次访问会把持久化会话一次性水合到内存；
 * [hydrate] 可重复调用，[flush] 用于关闭前与测试等待挂起写入完成。
 *
 * @param store 实际负责持久化的键值存储；建议使用 Tink 加密实现。
 * @param scope 异步落盘使用的作用域，推荐与应用同生命周期。
 * @param now 当前时间毫秒值，测试可注入确定性时钟。
 */
class DuskCookieJar(
    private val store: KeyValueStore,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : CookieJar {
    /** 序列化形态显式保留 hostOnly 等 OkHttp Cookie 属性，避免重启后域匹配放宽。 */
    @Serializable
    private data class StoredCookie(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresAt: Long,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
        val sameSite: String? = null,
    ) {
        fun toCookie(): Cookie = Cookie.Builder()
            .name(name)
            .value(value)
            .path(path)
            .expiresAt(expiresAt)
            .apply {
                if (hostOnly) hostOnlyDomain(domain) else domain(domain)
                if (secure) secure()
                if (httpOnly) httpOnly()
                if (sameSite != null && sameSite in KNOWN_SAME_SITE) sameSite(sameSite)
            }
            .build()

        companion object {
            /** 只重建 OkHttp 支持的 SameSite 取值，未知取值降级为不声明。 */
            private val KNOWN_SAME_SITE = setOf("lax", "strict", "none")

            fun from(cookie: Cookie): StoredCookie = StoredCookie(
                name = cookie.name,
                value = cookie.value,
                domain = cookie.domain,
                path = cookie.path,
                expiresAt = cookie.expiresAt,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly,
                sameSite = cookie.sameSite,
            )
        }
    }

    private val lock = Any()
    private val hydrateLock = Any()
    private val writeLock = Any()

    /** 内存快照，每次变更整体替换，读取方拿到的列表不再被内部修改。 */
    private var cookies: List<Cookie> = emptyList()

    /** 已写入存储的域命名空间，删除域时据此精确移除，避免误删共享存储里的其它键。 */
    private var persistedDomains: Set<String> = emptySet()

    private val hydrated = AtomicBoolean(false)
    private var lastWrite: Job? = null

    /** 从持久化存储恢复会话，可重复调用；调用前会等待挂起写入完成。 */
    suspend fun hydrate() {
        flush()
        val domains = runCatching { readDomains() }.getOrDefault(emptyList())
        var pruned = false
        val restored = buildList {
            domains.forEach domain@{ domain ->
                val raw = runCatching { store.read(domainKey(domain)) }.getOrNull() ?: return@domain
                val stored = runCatching {
                    JSON.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
                }.getOrElse {
                    pruned = true
                    emptyList()
                }
                val timestamp = now()
                stored.forEach item@{ item ->
                    val cookie = runCatching { item.toCookie() }.getOrNull()
                    if (cookie == null || cookie.expiresAt <= timestamp) {
                        pruned = true
                        return@item
                    }
                    add(cookie)
                }
            }
        }
        synchronized(lock) {
            cookies = restored
            persistedDomains = domains.toSet()
        }
        hydrated.set(true)
        // 过期或损坏的持久化项在这里就清掉，避免下次启动再次被恢复出来。
        if (pruned) persist()
    }

    /** 清除全部会话（登出），立即清内存、异步落盘。 */
    fun clear() {
        synchronized(lock) { cookies = emptyList() }
        persist()
    }

    /** 只清除指定域的会话；域比较忽略大小写与前导点。 */
    fun clear(domain: String) {
        val target = normalizeDomain(domain)
        synchronized(lock) {
            cookies = cookies.filterNot { normalizeDomain(it.domain) == target }
        }
        persist()
    }

    /** 等待挂起写入完成（关闭前与测试）。 */
    suspend fun flush() {
        val job = synchronized(writeLock) { lastWrite }
        job?.join()
    }

    /**
     * 只返回与请求地址匹配且未过期的 Cookie。
     *
     * 读取路径不抛异常：任何存储或解析故障都退化为当前内存快照，避免拖垮真实请求。
     */
    override fun loadForRequest(url: HttpUrl): List<Cookie> = runCatching {
        ensureHydrated()
        val timestamp = now()
        val expired = mutableListOf<Cookie>()
        val matched = synchronized(lock) {
            val alive = cookies.filter { cookie ->
                (cookie.expiresAt > timestamp).also { valid -> if (!valid) expired += cookie }
            }
            if (expired.isNotEmpty()) cookies = alive
            alive.filter { it.matches(url) }
        }
        if (expired.isNotEmpty()) persist()
        matched
    }.getOrDefault(emptyList())

    /** 保存服务器返回的会话，同时移除同域、同路径、同名旧值及已过期值。 */
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        runCatching {
            ensureHydrated()
            val timestamp = now()
            synchronized(lock) {
                val merged = this.cookies.toMutableList()
                cookies.forEach { incoming ->
                    merged.removeAll { old ->
                        old.name == incoming.name && old.domain == incoming.domain && old.path == incoming.path
                    }
                    if (incoming.expiresAt > timestamp) merged += incoming
                }
                this.cookies = merged
            }
            persist()
        }
    }

    private fun ensureHydrated() {
        if (hydrated.get()) return
        synchronized(hydrateLock) {
            if (!hydrated.get()) runCatching { runBlocking { hydrate() } }
        }
    }

    /** 把当前内存快照按域拆分后落盘；与上一次快照相比消失的域会被精确移除。 */
    private fun persist() {
        val payloads: Map<String, String>
        val removedDomains: Set<String>
        synchronized(lock) {
            val grouped = cookies.groupBy { normalizeDomain(it.domain) }
            payloads = grouped.mapValues { (_, list) ->
                JSON.encodeToString(ListSerializer(StoredCookie.serializer()), list.map { StoredCookie.from(it) })
            }
            removedDomains = persistedDomains - grouped.keys
            persistedDomains = grouped.keys
        }
        val domains = payloads.keys
        enqueueWrite {
            removedDomains.forEach { store.remove(domainKey(it)) }
            if (payloads.isEmpty()) {
                // 登出后不留下空索引，持久化层回到完全空白。
                store.remove(KEY_INDEX)
            } else {
                store.writeAll(payloads.mapKeys { (domain, _) -> domainKey(domain) })
                store.write(KEY_INDEX, JSON.encodeToString(ListSerializer(String.serializer()), domains.sorted()))
            }
        }
    }

    private fun enqueueWrite(block: suspend () -> Unit) {
        synchronized(writeLock) {
            val previous = lastWrite
            lastWrite = scope.launch {
                previous?.join()
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 落盘失败不回滚内存快照，也不把异常抛给请求线程。
                }
            }
        }
    }

    private suspend fun readDomains(): List<String> {
        val raw = store.read(KEY_INDEX) ?: return emptyList()
        return runCatching {
            JSON.decodeFromString(ListSerializer(String.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun domainKey(domain: String): String = "$KEY_PREFIX$domain"

    private companion object {
        /** 会话索引键，保存当前全部域命名空间。 */
        val KEY_INDEX: String = "session.cookies.index"

        /** 域命名空间前缀，存储键包含域信息。 */
        val KEY_PREFIX: String = "session.cookies."

        /** 宽松 JSON：未知字段忽略，缺省值不参与编码。 */
        val JSON: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            explicitNulls = false
        }

        /** 域比较与命名空间统一忽略大小写与前导点。 */
        fun normalizeDomain(domain: String): String = domain.trim().trimStart('.').lowercase()
    }
}
