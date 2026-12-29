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

import android.os.Looper
import androidx.annotation.AnyThread
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.editKeys
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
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
 * 线程安全：读走内存快照，写异步落盘；按域、路径、名称合并，全部公开入口可跨线程调用。
 * 构造时立即在后台开始一次水合，[loadForRequest] 与 [saveFromResponse] 在后台请求线程按需等待，
 * 主线程不阻塞：读取只返回已就绪快照，写入先登记并在水合完成后按原顺序合并落盘。
 * [hydrate] 可重复调用，[flush] 用于关闭前确认待写快照已落盘。
 * 显式 [hydrate] 在并发写入、上次落盘失败、索引或任一域读取失败时保留内存快照。
 *
 * 容量上限：单个域最多 100 条、全部域合计最多 500 条，单条名称与值合计不超过 4096 字节（UTF-8）。
 * 超出时按记录先后淘汰最旧的条目（同键覆盖会刷新到最新），超长单条直接拒绝且不影响已有记录；
 * 一次保存或水合中无论淘汰、拒绝多少条只记一条警告日志，不向调用方抛异常，也不影响已有请求。
 * 进程边界：实例与内存快照只在创建它的进程内共享，不提供跨进程同步；其他进程应使用
 * 各自独立的 Cookie 容器，或通过 IPC 把读写路由到同一主进程。
 *
 * @param store 实际负责持久化的键值存储；建议使用 Tink 加密实现，必须支持多线程访问。
 * @param scope 异步落盘使用的作用域，推荐与应用同生命周期；只借用其生命周期，落盘固定在 IO 线程执行。
 * @param now 当前时间毫秒值，测试可注入确定性时钟。
 */
@AnyThread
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

    private sealed interface Write {
        data class Snapshot(val cookies: List<Cookie>) : Write
        data class RemoveDomain(val domain: String) : Write
    }

    private class Receipt(val write: Write, val failure: CompletableDeferred<Throwable?> = CompletableDeferred())

    /** 内存快照，每次变更整体替换，读取方拿到的列表不再被内部修改。 */
    private var cookies: List<Cookie> = emptyList()

    /** 内存快照变更代次，用于识别 hydrate 读取期间发生的并发写入。 */
    private var mutationEpoch: Long = 0L

    private val hydrated = AtomicBoolean(false)

    private var lastWrite: Receipt? = null

    // 主线程水合未完成时暂存写入，避免阻塞同时不覆盖磁盘上的其它域。
    private val pendingMainSaves = ArrayDeque<PendingSave>()
    private var mainDrainJob: Job? = null
    private var clearEpoch: Long = 0L
    private var initialHydration: HydrationAttempt? = null

    // 仅由按回执顺序执行的写任务访问。失败时保留待删除的域与可能已部分写入的键。
    private val pendingRemovals = mutableSetOf<String>()
    private val attemptedDomains = mutableSetOf<String>()

    init {
        synchronized(hydrateLock) {
            initialHydration = startHydrationAttemptLocked()
        }
    }

    private class HydrationAttempt(
        val job: Job,
        val finished: CountDownLatch,
        val applied: AtomicBoolean,
    )

    private class PendingSave(
        val cookies: List<Cookie>,
        val clearEpoch: Long,
    )

    /**
     * 从持久化存储恢复会话，可重复调用；调用前会等待挂起写入完成。
     *
     * 所有域读取成功后才允许替换内存或回写清理结果。缺失的域跳过，损坏的内容剔除，取消向调用方传递。
     */
    suspend fun hydrate() {
        val pending = synchronized(hydrateLock) {
            initialHydration?.takeIf { it.finished.count > 0L }
        }
        if (pending != null) {
            pending.job.join()
            if (pending.applied.get()) return
        }
        hydrateInternal()
    }

    private suspend fun hydrateInternal(): Boolean {
        val (startEpoch, write) = synchronized(lock) { mutationEpoch to lastWrite }
        val failure = write?.failure?.await()
        val context = currentCoroutineContext()
        context.ensureActive()
        val domains = try {
            readDomains()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DuskLog.w(TAG_LOG, "会话索引读取失败，保留当前内存快照")
            return false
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
                    return false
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
        var evicted = 0
        val applied = synchronized(lock) {
            // 存储可能同步返回，最后一次读取期间的取消也要在替换前检查。
            context.ensureActive()
            if (mutationEpoch != startEpoch) return false
            if (failure != null) {
                // 重试原意图，避免尚未水合时的分域删除把其它域也清空。
                mutationEpoch += 1
                enqueueWrite(checkNotNull(write).write)
                return false
            }
            val limited = restored.toMutableList()
            evicted = enforceLimits(limited)
            cookies = limited
            mutationEpoch += 1
            hydrated.set(true)
            if (pruned || evicted > 0) enqueueWrite(Write.Snapshot(cookies))
            true
        }
        if (evicted > 0) logLimitEnforcement(evicted, rejected = 0)
        return applied
    }

    /** 清除全部会话（登出），立即清内存、异步落盘。 */
    fun clear() {
        synchronized(lock) {
            clearEpoch += 1
            pendingMainSaves.clear()
            cookies = emptyList()
            mutationEpoch += 1
            hydrated.set(true)
            enqueueWrite(Write.Snapshot(cookies))
        }
    }

    /** 只清除指定域的会话；域比较忽略大小写与前导点。 */
    fun clear(domain: String) {
        val target = normalizeDomain(domain)
        synchronized(lock) {
            clearEpoch += 1
            pendingMainSaves.clear()
            cookies = cookies.filterNot { normalizeDomain(it.domain) == target }
            mutationEpoch += 1
            // 尚未 hydrate 时内存不含其它域，不能按「内存即全量」重写磁盘索引；
            // 改为只从磁盘索引摘除目标域，保留其它域密文键。
            enqueueWrite(if (hydrated.get()) Write.Snapshot(cookies) else Write.RemoveDomain(target))
        }
    }

    /**
     * 确认调用时已入队的最新快照落盘。等待期间新入队的修改需再次调用。
     *
     * 存储失败时抛出原异常，等待方或写任务取消时抛出取消异常。等待方取消不会取消写任务。
     */
    suspend fun flush() {
        var drain = synchronized(lock) { mainDrainJob }
        while (drain != null) {
            drain.join()
            drain = synchronized(lock) {
                if (mainDrainJob === drain && !drain.isActive) mainDrainJob = null
                mainDrainJob
            }
        }
        val write = synchronized(lock) { lastWrite }
        val failure = write?.failure?.await()
        currentCoroutineContext().ensureActive()
        if (failure != null) throw failure
    }

    /**
     * 只返回与请求地址匹配且未过期的 Cookie。
     *
     * 读取路径不抛异常：任何存储或解析故障都退化为当前内存快照，避免拖垮真实请求。
     * 可在任意线程（含主线程）调用；初始水合未完成时只读当前快照，不阻塞等待磁盘。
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
                enqueueWrite(Write.Snapshot(cookies))
            }
            // RFC 6265 §5.4：路径更长者排在前面，同长度保持原有顺序。
            alive.filter { it.matches(url) }.sortedByDescending { it.path.length }
        }
        matched
    }.getOrDefault(emptyList())

    /**
     * 保存服务器返回的会话，同时移除同域、同路径、同名旧值及已过期值。
     *
     * 名称与值合计超过 4096 字节的单条直接拒绝，不覆盖已有同名记录；
     * 写入后超出单域或总数上限时按记录先后淘汰最旧的条目，一次保存只记一条警告日志。
     * 可在任意线程（含主线程）调用；主线程在初始水合完成前只登记写入，
     * 由后台队列在水合完成后按原顺序合并落盘。
     */
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        if (!hydrated.get() && MainThreadDetector.isCurrent()) {
            queueMainSave(cookies)
            return
        }
        val _ = runCatching {
            ensureHydrated()
            applySave(cookies)
        }
    }

    private fun applySave(cookies: List<Cookie>, expectedClearEpoch: Long? = null) {
        val timestamp = now()
        var rejected = 0
        var evicted = 0
        synchronized(lock) {
            if (expectedClearEpoch != null && clearEpoch != expectedClearEpoch) return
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
            enqueueWrite(Write.Snapshot(this.cookies))
        }
        if (evicted > 0 || rejected > 0) logLimitEnforcement(evicted, rejected)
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
        // 主线程不等待磁盘，读取使用当前快照，写入交给后台水合完成后的队列。
        if (MainThreadDetector.isCurrent()) return
        val initial = synchronized(hydrateLock) { initialHydration }
        if (initial != null) {
            if (!awaitHydration(initial) || hydrated.get()) return
            if (initial.applied.get()) return
        }
        val retry = synchronized(hydrateLock) {
            val current = initialHydration
            if (current != null && current.finished.count > 0L) {
                current
            } else {
                startHydrationAttemptLocked()
            }
        }
        awaitHydration(retry)
    }

    /** 在后台线程等待一次异步水合；中断时恢复标记并立即返回，避免拖住请求线程。 */
    private fun awaitHydration(attempt: HydrationAttempt): Boolean = try {
        attempt.finished.await()
        true
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    private fun startHydrationAttemptLocked(): HydrationAttempt {
        val finished = CountDownLatch(1)
        val applied = AtomicBoolean(false)
        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            try {
                applied.set(hydrateInternal())
            } finally {
                finished.countDown()
            }
        }
        job.invokeOnCompletion { finished.countDown() }
        return HydrationAttempt(job, finished, applied).also {
            initialHydration = it
            job.start()
        }
    }

    private fun queueMainSave(cookies: List<Cookie>) {
        synchronized(lock) {
            pendingMainSaves.addLast(PendingSave(cookies.toList(), clearEpoch))
            ensureMainDrainLocked()
        }
    }

    private fun ensureMainDrainLocked() {
        if (mainDrainJob?.isActive == true) return
        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) { drainMainSaves() }
        mainDrainJob = job
        job.invokeOnCompletion {
            synchronized(lock) {
                if (mainDrainJob === job) mainDrainJob = null
            }
        }
        job.start()
    }

    private suspend fun drainMainSaves() {
        try {
            ensureHydrated()
            while (true) {
                val pending = synchronized(lock) {
                    if (pendingMainSaves.isEmpty()) return
                    pendingMainSaves.removeFirst()
                }
                val _ = runCatching { applySave(pending.cookies, pending.clearEpoch) }
            }
        } finally {
            synchronized(lock) {
                mainDrainJob = null
                if (pendingMainSaves.isNotEmpty()) ensureMainDrainLocked()
            }
        }
    }

    /** 调用方持有内存锁，保证快照与回执的入队顺序和内存变更一致。 */
    private fun enqueueWrite(write: Write) {
        val previous = lastWrite
        val receipt = Receipt(write)
        lastWrite = receipt
        val job = scope.launch(Dispatchers.IO) {
            previous?.failure?.await()
            try {
                persist(write)
                currentCoroutineContext().ensureActive()
                receipt.failure.complete(null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                receipt.failure.complete(error)
                DuskLog.w(TAG_LOG, "Cookie 会话落盘失败", error)
            }
        }
        // 启动前已取消的任务不会进入协程体，仍要为等待方完成回执。
        job.invokeOnCompletion { cause -> if (cause != null) receipt.failure.complete(cause) }
    }

    /** 写任务串行执行，未落盘的删除在下一次写入时继续尝试。 */
    private suspend fun persist(write: Write) {
        val payloads = when (write) {
            is Write.RemoveDomain -> {
                pendingRemovals += write.domain
                emptyMap()
            }
            is Write.Snapshot -> write.cookies.withIndex().groupBy { normalizeDomain(it.value.domain) }
                .mapValues { (_, indexed) ->
                    // 保留全局先后顺序，重启后也能跨域淘汰最旧条目。
                    JSON.encodeToString(
                        ListSerializer(StoredCookie.serializer()),
                        indexed.map { (index, cookie) -> StoredCookie.from(cookie, index.toLong()) },
                    )
                }
        }
        val diskDomains = readDomains(rebuildCorruptIndex = write is Write.Snapshot).toSet()
        val nextDomains = when (write) {
            is Write.RemoveDomain -> diskDomains.filterNot { normalizeDomain(it) in pendingRemovals }.toSet()
            is Write.Snapshot -> payloads.keys
        }
        val stale = (diskDomains + attemptedDomains + pendingRemovals) - nextDomains
        val values = payloads.mapKeys { (domain, _) -> domainKey(domain) }.toMutableMap()
        val removals = stale.mapTo(mutableSetOf(), ::domainKey)
        if (nextDomains.isEmpty()) {
            removals += KEY_INDEX
        } else {
            values[KEY_INDEX] = JSON.encodeToString(ListSerializer(String.serializer()), nextDomains.sorted())
        }
        // 自定义存储可能写到一半就失败，记录新键和待删除键供下一次落盘清理。
        attemptedDomains += payloads.keys
        pendingRemovals += stale
        store.editKeys(values, removals)
        attemptedDomains.clear()
        pendingRemovals.clear()
    }

    private suspend fun readDomains(rebuildCorruptIndex: Boolean = false): List<String> {
        val raw = store.read(KEY_INDEX) ?: return emptyList()
        return try {
            JSON.decodeFromString(ListSerializer(String.serializer()), raw)
        } catch (error: IllegalArgumentException) {
            if (!rebuildCorruptIndex) throw error
            emptyList()
        }
    }

    private fun domainKey(domain: String): String = "$KEY_PREFIX$domain"

    /** Android 主线程识别；纯 JVM 单测缺少 Looper 时按普通后台线程处理。 */
    private object MainThreadDetector {
        private val mainLooper by lazy {
            try {
                Looper.getMainLooper()
            } catch (_: RuntimeException) {
                null
            }
        }

        fun isCurrent(): Boolean {
            val main = mainLooper ?: return false
            return try {
                Looper.myLooper() === main
            } catch (_: RuntimeException) {
                false
            }
        }
    }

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
