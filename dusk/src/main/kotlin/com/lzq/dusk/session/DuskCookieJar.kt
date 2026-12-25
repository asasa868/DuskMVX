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

import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
 * 显式 [hydrate] 在并发写入、上次落盘失败、索引或任一域读取失败时保留内存快照。
 *
 * 容量上限：单个域最多 100 条、全部域合计最多 500 条，单条名称与值合计不超过 4096 字节（UTF-8）。
 * 超出时按记录先后淘汰最旧的条目（同键覆盖会刷新到最新），超长单条直接拒绝且不影响已有记录；
 * 一次保存或水合中无论淘汰、拒绝多少条只记一条警告日志，不向调用方抛异常，也不影响已有请求。
 *
 * @param store 实际负责持久化的键值存储；建议使用 Tink 加密实现，必须支持多线程访问。
 * @param scope 异步落盘使用的作用域，推荐与应用同生命周期；只借用其生命周期，落盘固定在 IO 线程执行。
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
        /** 保存先后序号，越小越旧；旧版本落盘数据没有该字段，按 0 处理并保持原有顺序。 */
        val sequence: Long = 0L,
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

            fun from(cookie: Cookie, sequence: Long): StoredCookie = StoredCookie(
                name = cookie.name,
                value = cookie.value,
                domain = cookie.domain,
                path = cookie.path,
                expiresAt = cookie.expiresAt,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly,
                sameSite = cookie.sameSite,
                sequence = sequence,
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

    /** 内存快照变更代次，用于识别 hydrate 读取期间发生的并发写入。 */
    private var mutationEpoch: Long = 0L

    private val hydrated = AtomicBoolean(false)

    /** 最近一次落盘是否失败，失败后显式 hydrate 不得用旧磁盘状态覆盖内存。 */
    private val lastWriteFailed = AtomicBoolean(false)
    private var lastWrite: Job? = null

    /**
     * 从持久化存储恢复会话，可重复调用；调用前会等待挂起写入完成。
     *
     * 所有域读取成功后才允许替换内存或回写清理结果。缺失的域跳过，损坏的内容剔除，取消向调用方传递。
     */
    suspend fun hydrate() {
        val startEpoch = synchronized(lock) { mutationEpoch }
        flush()
        val context = currentCoroutineContext()
        context.ensureActive()
        val domains = try {
            readDomains()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DuskLog.w(TAG_LOG, "会话索引读取失败，保留当前内存快照")
            return
        }
        var pruned = false
        val restored = buildList {
            domains.forEach domain@{ domain ->
                context.ensureActive()
                val raw = try {
                    store.read(domainKey(domain))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 之前读出的域也不能应用，否则清理损坏项时还可能覆盖未读到的域。
                    DuskLog.w(TAG_LOG, "分域会话读取失败，保留当前内存快照")
                    return
                } ?: return@domain
                val stored = try {
                    JSON.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
                } catch (_: IllegalArgumentException) {
                    pruned = true
                    return@domain
                }
                val timestamp = now()
                stored.forEach item@{ item ->
                    val cookie = try {
                        item.toCookie()
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                    if (cookie == null || cookie.expiresAt <= timestamp) {
                        pruned = true
                        return@item
                    }
                    add(item.sequence to cookie)
                }
            }
        }.sortedBy { it.first }.map { it.second }
        var applied = false
        var evicted = 0
        synchronized(lock) {
            // 存储可能同步返回，最后一次读取期间的取消也要在替换前检查。
            context.ensureActive()
            if (mutationEpoch == startEpoch && !lastWriteFailed.get()) {
                // 旧版本可能落盘了超过现行上限的记录，恢复时同样按最旧优先淘汰。
                val limited = restored.toMutableList()
                evicted = enforceLimits(limited)
                cookies = limited
                persistedDomains = domains.toSet()
                mutationEpoch += 1
                applied = true
            } else {
                // 读取期间已有并发写入或上次落盘失败：保留内存中较新的快照，不用旧磁盘状态覆盖。
                persistedDomains = persistedDomains + domains.toSet()
            }
        }
        hydrated.set(true)
        if (evicted > 0) logLimitEnforcement(evicted, rejected = 0)
        if (applied) {
            // 过期、损坏或超限的持久化项在这里就清掉，避免下次启动再次被恢复出来。
            if (pruned || evicted > 0) persist()
        } else if (lastWriteFailed.get()) {
            // 上次落盘失败导致磁盘状态不可信：保留内存并重新安排落盘，避免静默回退旧会话。
            // 这次落盘同样会改写磁盘状态，递增代次让并发的另一次 hydrate 不会拿读到的旧快照覆盖内存。
            synchronized(lock) { mutationEpoch += 1 }
            persist()
        }
    }

    /** 清除全部会话（登出），立即清内存、异步落盘。 */
    fun clear() {
        synchronized(lock) {
            cookies = emptyList()
            mutationEpoch += 1
        }
        persist()
    }

    /** 只清除指定域的会话；域比较忽略大小写与前导点。 */
    fun clear(domain: String) {
        val target = normalizeDomain(domain)
        val partialRemoval = synchronized(lock) {
            cookies = cookies.filterNot { normalizeDomain(it.domain) == target }
            mutationEpoch += 1
            // 尚未 hydrate 时内存不含其它域，不能按「内存即全量」重写磁盘索引；
            // 改为只从磁盘索引摘除目标域，保留其它域密文键。
            !hydrated.get()
        }
        if (partialRemoval) persistDomainRemoval(setOf(target)) else persist()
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
            if (expired.isNotEmpty()) {
                cookies = alive
                mutationEpoch += 1
            }
            // RFC 6265 §5.4：路径更长者排在前面，同长度保持原有顺序。
            alive.filter { it.matches(url) }.sortedByDescending { it.path.length }
        }
        if (expired.isNotEmpty()) persist()
        matched
    }.getOrDefault(emptyList())

    /**
     * 保存服务器返回的会话，同时移除同域、同路径、同名旧值及已过期值。
     *
     * 名称与值合计超过 4096 字节的单条直接拒绝，不覆盖已有同名记录；
     * 写入后超出单域或总数上限时按记录先后淘汰最旧的条目，一次保存只记一条警告日志。
     */
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val _ = runCatching {
            ensureHydrated()
            val timestamp = now()
            var rejected = 0
            var evicted = 0
            synchronized(lock) {
                val merged = this.cookies.toMutableList()
                cookies.forEach { incoming ->
                    if (nameValueBytes(incoming) > MAX_COOKIE_NAME_VALUE_BYTES) {
                        rejected += 1
                        return@forEach
                    }
                    merged.removeAll { old ->
                        old.name == incoming.name && old.domain == incoming.domain && old.path == incoming.path
                    }
                    if (incoming.expiresAt > timestamp) merged += incoming
                }
                evicted = enforceLimits(merged)
                this.cookies = merged
                mutationEpoch += 1
            }
            if (evicted > 0 || rejected > 0) logLimitEnforcement(evicted, rejected)
            persist()
        }
    }

    /**
     * 按上限淘汰最旧记录，返回淘汰条数；调用方必须持有 [lock]。
     *
     * 列表按保存先后排列（越靠前越旧），先逐域淘汰超出单域上限的最旧记录，再按总数上限从全局最旧开始淘汰。
     */
    private fun enforceLimits(merged: MutableList<Cookie>): Int {
        var evicted = 0
        val perDomain = HashMap<String, Int>()
        merged.forEach { cookie -> perDomain.merge(normalizeDomain(cookie.domain), 1, Int::plus) }
        perDomain.forEach { (domain, count) ->
            var excess = count - MAX_COOKIES_PER_DOMAIN
            if (excess <= 0) return@forEach
            val iterator = merged.iterator()
            while (iterator.hasNext() && excess > 0) {
                if (normalizeDomain(iterator.next().domain) == domain) {
                    iterator.remove()
                    excess -= 1
                    evicted += 1
                }
            }
        }
        if (merged.size > MAX_COOKIES_TOTAL) {
            val excess = merged.size - MAX_COOKIES_TOTAL
            repeat(excess) { merged.removeAt(0) }
            evicted += excess
        }
        return evicted
    }

    /** 名称与值的 UTF-8 字节数之和，用于判断单条是否超长。 */
    private fun nameValueBytes(cookie: Cookie): Int =
        cookie.name.toByteArray(Charsets.UTF_8).size + cookie.value.toByteArray(Charsets.UTF_8).size

    /** 一次超限处理只记一条警告，避免按条刷屏。 */
    private fun logLimitEnforcement(evicted: Int, rejected: Int) {
        DuskLog.w(TAG_LOG, "Cookie 超出上限：淘汰最旧 $evicted 条，拒绝超长 $rejected 条")
    }

    private fun ensureHydrated() {
        if (hydrated.get()) return
        synchronized(hydrateLock) {
            if (!hydrated.get()) {
                val _ = runCatching { runBlocking { hydrate() } }
            }
        }
    }

    /** 把当前内存快照按域拆分后落盘；与磁盘实际索引相比消失的域会被精确移除。 */
    private fun persist() {
        val payloads: Map<String, String>
        val removedDomains: Set<String>
        synchronized(lock) {
            // 序号取全局位置，重启后跨域也能按保存先后淘汰最旧记录。
            val grouped = cookies.withIndex().groupBy { normalizeDomain(it.value.domain) }
            payloads = grouped.mapValues { (_, indexed) ->
                JSON.encodeToString(
                    ListSerializer(StoredCookie.serializer()),
                    indexed.map { (index, cookie) -> StoredCookie.from(cookie, index.toLong()) },
                )
            }
            removedDomains = persistedDomains - grouped.keys
            persistedDomains = grouped.keys
        }
        val domains = payloads.keys
        enqueueWrite {
            // 与磁盘实际索引合并计算待删域：首次 hydrate 前直接 clear 时内存不知道旧域，
            // 只靠 persistedDomains 会漏删之前落盘的密文键。
            val diskDomains = readDomainsForWrite().toSet()
            val stale = (diskDomains + removedDomains) - domains
            stale.forEach { store.remove(domainKey(it)) }
            if (payloads.isEmpty()) {
                // 登出后不留下空索引，持久化层回到完全空白。
                store.remove(KEY_INDEX)
            } else {
                store.writeAll(payloads.mapKeys { (domain, _) -> domainKey(domain) })
                store.write(KEY_INDEX, JSON.encodeToString(ListSerializer(String.serializer()), domains.sorted()))
            }
        }
    }

    /** 未 hydrate 时按指定域局部删除：从磁盘索引摘除目标域并删除对应密文键，其它域保持不变。 */
    private fun persistDomainRemoval(domains: Set<String>) {
        enqueueWrite {
            val index = readDomainsForWrite()
            val remaining = index.filterNot { normalizeDomain(it) in domains }
            domains.forEach { store.remove(domainKey(it)) }
            if (remaining.isEmpty()) {
                store.remove(KEY_INDEX)
            } else {
                store.write(KEY_INDEX, JSON.encodeToString(ListSerializer(String.serializer()), remaining.sorted()))
            }
        }
    }

    private fun enqueueWrite(block: suspend () -> Unit) {
        synchronized(writeLock) {
            val previous = lastWrite
            // 固定切到 IO 调度：即使宿主把 scope 放在主线程上，写任务也不会反过来依赖主线程
            // 才能完成，从而避免同步读取 hydrate 时的 runBlocking 死锁。
            lastWrite = scope.launch(Dispatchers.IO) {
                previous?.join()
                try {
                    block()
                    lastWriteFailed.set(false)
                } catch (cancelled: CancellationException) {
                    // 索引读取或写入被取消后，磁盘也可能仍是旧版本。
                    lastWriteFailed.set(true)
                    throw cancelled
                } catch (error: Exception) {
                    // 落盘失败不回滚内存快照，也不把异常抛给请求线程，但记录状态与日志。
                    lastWriteFailed.set(true)
                    DuskLog.w(TAG_LOG, "Cookie 会话落盘失败", error)
                }
            }
        }
    }

    private suspend fun readDomains(): List<String> {
        val raw = store.read(KEY_INDEX) ?: return emptyList()
        return JSON.decodeFromString(ListSerializer(String.serializer()), raw)
    }

    /** 写入时沿用原有的索引重建策略，取消时则立即停止写入。 */
    private suspend fun readDomainsForWrite(): List<String> = try {
        readDomains()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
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

/** 日志标签；放在文件级，避免伴生对象常量进入公开 ABI。 */
private const val TAG_LOG: String = "DuskCookieJar"

/** 单个域最多保留的 Cookie 条数。 */
private const val MAX_COOKIES_PER_DOMAIN: Int = 100

/** 全部域合计最多保留的 Cookie 条数。 */
private const val MAX_COOKIES_TOTAL: Int = 500

/** 单条 Cookie 名称与值合计允许的最大字节数（UTF-8）。 */
private const val MAX_COOKIE_NAME_VALUE_BYTES: Int = 4096
