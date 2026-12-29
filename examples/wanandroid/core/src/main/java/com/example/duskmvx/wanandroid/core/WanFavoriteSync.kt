/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 收藏变更的离线队列
 *
 * 收藏先本地乐观生效，再以幂等键（用户 + 文章身份 + 期望状态）入队；
 * 在线时由直接实现同步完成，生产环境交给 `DuskWork` 在恢复网络后自动重放，
 * 成功清除待同步标记，失败保留原因并等待框架退避重试。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueDecodeException
import com.lzq.dusk.storage.keyvalue.KeyValueKey
import com.lzq.dusk.storage.keyvalue.read
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 一次收藏变更，也是离线队列的持久化载荷。
 *
 * @param userId 发起操作的用户编号，恢复同步时与当前会话不一致就丢弃。
 * @param identity 文章身份（站内编号或完整链接），也是同篇文章去重的依据。
 * @param baseUrl 入队时的服务地址，调试切换地址后旧任务不再打到新服务。
 * @param desired 期望状态：true 表示收藏，false 表示取消收藏。
 */
@Serializable
data class FavoriteRequest(
    val userId: Int,
    val identity: String,
    val articleId: Int = 0,
    val originId: Int = -1,
    val collectionEntry: Boolean = false,
    val linkOnly: Boolean = false,
    val link: String = "",
    val title: String = "",
    val author: String = "",
    val desired: Boolean = true,
    val baseUrl: String = "",
    /** 目标版本，旧载荷缺失时按 0 处理。 */
    val revision: Long = 0L,
    /** 登录会话代次，旧载荷缺失时按 0 处理。 */
    val sessionGeneration: Long = 0L,
    /** 环境标识，通常为服务地址。 */
    val environment: String = "",
) {
    /** 幂等键：用户 + 文章身份 + 期望状态，重复入队只保留一条。 */
    val idempotencyKey: String
        get() = "favorite:$userId:$identity:" + if (desired) "collect" else "uncollect"

    /**
     * 后台队列使用的键。
     *
     * 框架限制幂等键 256 字符，超长链接改用稳定摘要，保证同一请求重复入队仍能去重。
     */
    fun workKey(): String {
        if (idempotencyKey.length <= MAX_WORK_KEY_LENGTH) return idempotencyKey
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
            .take(32)
        return "favorite:" + userId + ":" + digest + ":" + if (desired) "collect" else "uncollect"
    }

    /** 站内文章编号；站外链接或无效地址返回空值。 */
    fun internalArticleId(): Int? {
        if (linkOnly) return null
        return if (collectionEntry || originId > 0) originId.takeIf { it > 0 } else articleId.takeIf { it > 0 }
    }

    /** 编码为队列载荷。 */
    fun encode(): String = WanJson.encodeToString(serializer(), this)

    companion object {
        /** 框架允许的幂等键长度。 */
        private const val MAX_WORK_KEY_LENGTH = 256

        /** 从队列载荷还原。 */
        fun decode(text: String): FavoriteRequest = WanJson.decodeFromString(serializer(), text)
    }
}

/** 按摘要构造收藏请求。 */
fun favoriteRequestOf(article: Article, userId: Int, desired: Boolean, baseUrl: String = ""): FavoriteRequest =
    FavoriteRequest(
        userId = userId,
        identity = articleIdentity(article),
        articleId = article.id,
        originId = article.originId,
        collectionEntry = article.collectionEntry,
        linkOnly = article.linkOnly || !safeWebUrl(article.link),
        link = article.link,
        title = article.title,
        author = article.author,
        desired = desired,
        baseUrl = baseUrl,
    )

/** 待同步记录的状态。 */
enum class FavoriteSyncState {
    /** 已入队，等待执行或重试。 */
    PENDING,

    /** 正在执行，进程重启后必须重新对账。 */
    EXECUTING,

    /** 服务端确认前暂存的结果。 */
    AWAITING_CONFIRMATION,

    /** 服务端已确认的最终阶段。 */
    CONFIRMED,

    /** 最近一次执行失败，框架仍会按退避重试，也可由用户手动重试。 */
    FAILED,

    /** 仅用于迁移时隔离没有可验证会话的旧记录。 */
    ISOLATED,
}

/** 一条待同步记录。 */
@Serializable
data class FavoritePending(
    val request: FavoriteRequest,
    val state: FavoriteSyncState = FavoriteSyncState.PENDING,
    val message: String = "",
    val revision: Long = request.revision,
    val sessionGeneration: Long = request.sessionGeneration,
    val environment: String = request.environment.ifBlank { request.baseUrl },
    val confirmed: Boolean? = null,
) {
    /** 兼容观察方使用的阶段名称。 */
    val stage: FavoriteSyncState get() = state
    /** 目标状态的便捷读取。 */
    val desired: Boolean get() = request.desired
}

/** 收藏队列事件，供界面刷新列表与提示失败。 */
sealed interface FavoriteEvent {
    /** 服务端已同步成功。 */
    data class Synced(val request: FavoriteRequest) : FavoriteEvent

    /** 一次同步失败，后续可能自动重试。 */
    data class Failed(val request: FavoriteRequest, val message: String) : FavoriteEvent
}

/**
 * 站外收藏返回的记录编号。
 *
 * 取消收藏必须使用收藏记录编号而不是文章编号；编号跨进程保留，
 * 没有持久化实现时退化为进程内映射，行为与 2.0 保持一致。
 */
class FavoriteCollectionIds(
    private val store: KeyValueStore? = null,
    private val scope: CoroutineScope? = null,
) {
    private val lock = Any()
    private val values = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val writer = scope?.let(::WanSerialWriter)

    /** 会话代次：清理时自增，用于丢弃清理前发起的在途保存与恢复，防止旧账号编号复活。 */
    @Volatile
    private var generation: Long = 0L

    /** 当前会话代次，供在途收藏请求结束写回编号时核对。 */
    fun session(): Long = generation

    /** 从持久化存储恢复；读取期间若已切换会话则丢弃结果。 */
    suspend fun hydrate() = hydrate(strict = false)

    /** 启动关键路径：读取或解码失败直接上抛，不把损坏数据当作空映射。 */
    suspend fun hydrateOrThrow() = hydrate(strict = true)

    private suspend fun hydrate(strict: Boolean) {
        val target = store ?: return
        val session = generation
        // 先等已排队的清理写入落盘，避免读到切换账号前的旧文件。
        flush()
        if (session != generation) return
        val raw = if (strict) {
            target.read(KEY)
        } else {
            runCatching { target.read(KEY) }.getOrNull()
        } ?: return
        val restored = if (strict) {
            WanJson.decodeFromString(MAP_SERIALIZER, raw)
        } else {
            runCatching { WanJson.decodeFromString(MAP_SERIALIZER, raw) }.getOrDefault(emptyMap())
        }
        synchronized(lock) {
            if (session != generation) return
            // 同会话内已保存的编号优先于落盘快照，避免覆盖读取期间的新结果。
            values.value = restored + values.value
        }
    }

    /** 读取某篇文章的收藏记录编号。 */
    fun id(identity: String): Int? = values.value[identity]

    /**
     * 记录服务端返回的收藏记录编号。
     *
     * @param identity 文章身份。
     * @param id 服务端返回的收藏记录编号，非正数忽略。
     * @param session 请求发起时的会话代次，与当前不一致时丢弃旧账号结果。
     * @return 是否实际写入。
     */
    fun save(identity: String, id: Int, session: Long = generation): Boolean {
        if (id <= 0) return false
        synchronized(lock) {
            if (session != generation) return false
            values.value = values.value + (identity to id)
            persistLocked()
        }
        return true
    }

    /** 会话切换时清空，避免新账号复用旧记录编号。 */
    fun clear() {
        synchronized(lock) {
            generation++
            values.value = emptyMap()
            persistLocked()
        }
    }

    /** 等待挂起的写入完成。 */
    suspend fun flush() {
        writer?.flush()
    }

    /** 在临界区内生成快照并按调用顺序串行落盘。 */
    private fun persistLocked() {
        val target = store ?: return
        val activeWriter = writer ?: return
        val text = WanJson.encodeToString(MAP_SERIALIZER, values.value)
        activeWriter.submit { target.write(KEY, text) }
    }

    private companion object {
        /** 持久化键名。 */
        const val KEY = "favorite-collection-ids"

        /** 编号映射序列化器。 */
        val MAP_SERIALIZER = MapSerializer(String.serializer(), Int.serializer())
    }
}

/**
 * 收藏执行边界。
 *
 * 界面只依赖本接口：生产实现负责持久化与后台排队，测试与在线路径可直接同步执行。
 */
interface FavoriteGateway {
    /** 待同步记录，键为幂等键。 */
    val pending: StateFlow<Map<String, FavoritePending>>

    /** 同步结果事件。 */
    val events: Flow<FavoriteEvent>

    /** 提交一次收藏变更；已有同幂等键的待同步记录时直接视为成功。 */
    suspend fun submit(request: FavoriteRequest): Result<Unit>

    /** 会话切换时清理待同步记录与站外记录编号。 */
    fun resetSession()
}

/** 把请求翻译为官方接口调用。 */
class FavoriteSync(private val api: WanApi, private val ids: FavoriteCollectionIds) {
    /** 执行一次收藏变更，失败原样返回。 */
    suspend fun execute(request: FavoriteRequest): Result<Unit> = try {
        val session = ids.session()
        if (request.desired) collect(request, session) else uncollect(request)
        Result.success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }

    internal suspend fun reconcile(request: FavoriteRequest): Result<Boolean?> = try {
        val internalId = request.internalArticleId()
        val selected = if (internalId != null) {
            val user = api.userInfo().wanValue().userInfo
            if (user.id != request.userId) throw WanFailure.LoginRequired
            user.collectIds?.contains(internalId)
        } else {
            var found: Boolean? = null
            for (page in 0 until MAX_COLLECTION_PAGES) {
                val data = api.collections(page).wanValue()
                if (data.datas.any { it.link == request.link }) {
                    found = true
                    break
                }
                if (data.over) {
                    found = false
                    break
                }
            }
            found ?: throw WanFailure.Business(-1, "收藏夹分页超出上限，请稍后重试")
        }
        Result.success(selected)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun collect(request: FavoriteRequest, session: Long) {
        val internalId = request.internalArticleId()
        if (internalId != null) {
            api.collect(internalId).wanValue()
        } else {
            val receipt = api.addCollection(request.title, request.author, request.link).wanValue()
            ids.save(request.identity, receipt.id, session)
        }
    }

    private suspend fun uncollect(request: FavoriteRequest) {
        val internalId = request.internalArticleId()
        when {
            request.collectionEntry || request.originId > 0 ->
                api.uncollect(request.articleId, request.originId.takeIf { it > 0 } ?: -1)
            internalId != null -> api.uncollectOrigin(internalId)
            else -> api.uncollect(externalCollectionId(request), -1)
        }.wanValue()
    }

    /** 站外文章通过收藏夹真实编号取消，不能误用原文章编号。 */
    private suspend fun externalCollectionId(request: FavoriteRequest): Int {
        ids.id(request.identity)?.takeIf { it > 0 }?.let { return it }
        for (page in 0 until MAX_COLLECTION_PAGES) {
            val data = api.collections(page).wanValue()
            data.datas.firstOrNull { it.link == request.link }?.let { return it.id }
            if (data.over) throw WanFailure.Business(-1, "收藏记录已变化，请刷新收藏夹")
        }
        throw WanFailure.Business(-1, "收藏夹分页超出上限，请稍后重试")
    }

    companion object {
        /** 站外取消收藏查找记录编号时允许请求的最大页数。 */
        internal const val MAX_COLLECTION_PAGES: Int = 50
    }
}

/**
 * 直接执行的收藏网关。
 *
 * 单测与无后台能力的环境使用：`submit` 在调用方协程内完成服务端调用，
 * 行为与 2.0 的同步收藏一致。
 */
class ImmediateFavoriteGateway(
    api: WanApi,
    private val ids: FavoriteCollectionIds = FavoriteCollectionIds(),
) : FavoriteGateway {
    private val sync = FavoriteSync(api, ids)
    private val records = MutableStateFlow<Map<String, FavoritePending>>(emptyMap())

    override val pending: StateFlow<Map<String, FavoritePending>> = records.asStateFlow()

    override val events: Flow<FavoriteEvent> = emptyFlow()

    override suspend fun submit(request: FavoriteRequest): Result<Unit> = sync.execute(request)

    override fun resetSession() {
        records.value = emptyMap()
        ids.clear()
    }
}

/**
 * 基于 `DuskWork` 的收藏队列。
 *
 * 入队即返回成功，界面先乐观生效；真正的接口调用由 Worker 在满足网络约束后执行，
 * 成功后保留已确认目标，失败保留原因并按框架退避重试。
 *
 * @param store 待同步记录的持久化边界。
 * @param scope 异步落盘作用域。
 * @param enqueueOperation 入队实现，生产传入 `DuskWork::enqueueOperation`。
 */
class DuskFavoriteGateway(
    private val store: KeyValueStore,
    private val scope: CoroutineScope,
    private val enqueueOperation: (DuskOperationRequest) -> Unit,
    private val collectionIds: FavoriteCollectionIds? = null,
    private val environmentId: String = "",
) : FavoriteGateway {
    private data class Identity(val environment: String, val generation: Long, val userId: Int, val article: String)
    private data class Session(val generation: Long, val userId: Int?, val environment: String)
    private class Execution {
        val mutex = Mutex()
        var users = 0
    }

    private val lock = Any()
    private val records = mutableMapOf<Identity, FavoritePending>()
    private val pendingRecords = MutableStateFlow<Map<String, FavoritePending>>(emptyMap())
    private val bus = MutableSharedFlow<FavoriteEvent>(extraBufferCapacity = 32)
    private val writer = WanSerialWriter(scope)
    private val changes = Mutex()
    private val scheduledKeys = mutableSetOf<String>()
    private val executions = mutableMapOf<Identity, Execution>()
    private var session = Session(0L, null, environmentId)
    private var sessionInjected = false
    private var sessionEpoch = 0L
    private var mutation = 0L
    private var restoreFailure: Exception? = null

    override val pending: StateFlow<Map<String, FavoritePending>> = pendingRecords.asStateFlow()
    override val events: Flow<FavoriteEvent> = bus.asSharedFlow()
    fun sessionGeneration(): Long = synchronized(lock) { session.generation }

    /** 将队列绑定到应用当前登录会话与服务环境。 */
    fun bindSession(generation: Long, userId: Int?, environment: String) {
        require(generation >= 0L)
        synchronized(lock) {
            updateSessionLocked(Session(generation, userId, environment), bound = true)
        }
    }

    private fun updateSessionLocked(next: Session, bound: Boolean) {
        if (sessionInjected == bound && session == next) return
        val rotated = next.generation != session.generation
        if (sessionInjected || rotated) collectionIds?.clear()
        session = next
        sessionInjected = bound
        invalidateLocked()
        if (rotated) persistLocked()
    }

    /** 登录即使账号相同也换代，后台已结束的会话不重复清理。 */
    internal fun rotateSession(userId: Int?, environment: String): Long = synchronized(lock) {
        if (userId != null || !sessionInjected || session.userId != null || session.environment != environment) {
            // 独立使用且从未绑定账号的队列只换代，继续由调用方负责授权。
            updateSessionLocked(Session(session.generation + 1L, userId, environment), sessionInjected || userId != null)
        }
        session.generation
    }

    suspend fun hydrate(): Unit = changes.withLock { hydrateLocked(throwOnFailure = false) }

    /** 启动关键路径：恢复失败时把存储异常交给启动协调器，不静默等待重试。 */
    suspend fun hydrateOrThrow(): Unit = changes.withLock { hydrateLocked(throwOnFailure = true) }

    private suspend fun hydrateLocked(throwOnFailure: Boolean) {
        flush()
        val before = synchronized(lock) { mutation }
        val saved: List<FavoritePending>
        val generation: Long?
        try {
            generation = store.read(SESSION_KEY)?.let {
                requireNotNull(it.toLongOrNull()?.takeIf { value -> value >= 0L }) { "收藏会话代次损坏" }
            }
            saved = store.read(pendingKey()).orEmpty()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (error is KeyValueDecodeException && error.cause is CancellationException) throw error.cause!!
            synchronized(lock) { if (mutation == before) restoreFailure = error }
            if (throwOnFailure) throw error
            reportStorageFailure(error)
            return
        }
        val restored = synchronized(lock) {
            if (mutation != before) return
            restoreFailure = null
            if (!sessionInjected && generation != null) session = session.copy(generation = generation)
            val grouped = saved.map(::normalize).groupBy { identity(it.request) }
            for ((key, entries) in grouped) {
                val newest = entries.maxBy { it.revision }
                val ambiguous = entries.filter { it.revision == newest.revision }.map { it.desired }.distinct().size > 1
                records.putIfAbsent(key, if (ambiguous) {
                    newest.copy(state = FavoriteSyncState.ISOLATED, message = "旧收藏目标冲突，需要重新确认")
                } else newest)
            }
            mutation++
            publishLocked()
            pendingRecords.value.values.toList()
        }
        if (synchronized(lock) { sessionInjected || environmentId.isBlank() }) restored.forEach { enqueue(it) }
    }

    private fun normalize(value: FavoritePending): FavoritePending {
        val request = value.request
        // 旧载荷使用新的工作键，避免仍在队列中的旧载荷占用该键。
        val revision = value.revision.takeIf { it > 0 } ?: request.revision.takeIf { it > 0 } ?: 2L
        val generation = value.sessionGeneration.takeIf { it > 0 } ?: request.sessionGeneration
        val environment = value.environment.ifBlank { request.environment.ifBlank { request.baseUrl } }
        val state = if (value.state == FavoriteSyncState.EXECUTING) FavoriteSyncState.AWAITING_CONFIRMATION else value.state
        return value.copy(
            request = request.copy(revision = revision, sessionGeneration = generation, environment = environment),
            revision = revision,
            sessionGeneration = generation,
            environment = environment,
            state = state,
            confirmed = value.confirmed ?: request.desired.takeIf { value.state == FavoriteSyncState.CONFIRMED },
        )
    }

    override suspend fun submit(request: FavoriteRequest): Result<Unit> = changes.withLock {
        val next: FavoritePending
        val epoch: Long
        synchronized(lock) {
            restoreFailure?.let { return Result.failure(it) }
            epoch = sessionEpoch
            val environment = request.environment.ifBlank { request.baseUrl.ifBlank { session.environment } }
            val normalized = request.copy(sessionGeneration = session.generation, environment = environment)
            val key = identity(normalized)
            if (!activeLocked(key) || (request.sessionGeneration != 0L && request.sessionGeneration != session.generation) ||
                (session.environment.isNotBlank() && request.baseUrl.isNotBlank() && request.baseUrl != session.environment)) {
                return Result.failure(IllegalStateException("收藏会话或环境已变化"))
            }
            val previous = records[key]
            if (request.revision > 0L && previous?.revision != request.revision) {
                return Result.failure(IllegalStateException("收藏目标已变化"))
            }
            if (previous?.desired == request.desired && previous.state != FavoriteSyncState.FAILED && previous.state != FavoriteSyncState.ISOLATED) {
                return enqueue(previous)
            }
            val revision = maxOf(previous?.revision ?: 0L, request.revision) + 1L
            val state = if (previous?.state == FavoriteSyncState.AWAITING_CONFIRMATION) {
                FavoriteSyncState.AWAITING_CONFIRMATION
            } else FavoriteSyncState.PENDING
            next = FavoritePending(normalized.copy(revision = revision), state, confirmed = previous?.confirmed)
        }
        // 提交进入写入队列后，发布该目标和调度工作也必须完成。
        withContext(NonCancellable) {
            val durable = commit(next, epoch)
            if (durable.isFailure) durable else enqueue(next)
        }
    }

    /**
     * 按收藏身份串行处理任务，并在每个回写点重新校验会话授权。
     *
     * @param request 待处理的收藏目标。
     * @param isAuthorized 每次执行和确认前检查请求授权状态。
     * @param reconcile 不确定结果下读取服务端当前状态。
     * @param execute 执行收藏目标。
     * @return 执行成功或包含失败原因的结果。
     */
    suspend fun runWorker(
        request: FavoriteRequest,
        isAuthorized: (FavoriteRequest) -> Boolean,
        reconcile: suspend (FavoriteRequest) -> Result<Boolean?> = { Result.success(null) },
        execute: suspend (FavoriteRequest) -> Result<Unit>,
    ): Result<Unit> {
        val workerRequest = if (request.revision > 0L) request else legacyRequest(request) ?: return Result.failure(IllegalStateException("legacy request unavailable"))
        val key = identity(workerRequest)
        val epoch: Long
        val execution = synchronized(lock) {
            epoch = sessionEpoch
            val item = executions.getOrPut(key) { Execution() }
            item.users++
            item
        }
        try {
            return execution.mutex.withLock {
                processCurrent(workerRequest, epoch, isAuthorized, reconcile, execute)
            }
        } finally {
            synchronized(lock) {
                if (--execution.users == 0) executions.remove(key)
            }
        }
    }

    private suspend fun processCurrent(
        request: FavoriteRequest,
        epoch: Long,
        isAuthorized: (FavoriteRequest) -> Boolean,
        reconcile: suspend (FavoriteRequest) -> Result<Boolean?>,
        execute: suspend (FavoriteRequest) -> Result<Unit>,
    ): Result<Unit> {
        val key = identity(request)
        var target = request
        val expired = IllegalStateException("收藏会话或授权已变化")
        while (true) {
            val current = changes.withLock {
                val initial = synchronized(lock) {
                    if (sessionEpoch != epoch || !activeLocked(key) || !isAuthorized(target)) return Result.failure(expired)
                    restoreFailure?.let { return Result.failure(it) }
                    val record = records[key] ?: return Result.failure(IllegalStateException("收藏记录缺失"))
                    if (target.revision > record.revision ||
                        (target.revision == record.revision && target.desired != record.desired)) {
                        return Result.failure(IllegalStateException("收藏工作载荷与记录不一致"))
                    }
                    if (record.state == FavoriteSyncState.ISOLATED) {
                        return Result.failure(IllegalStateException(record.message))
                    }
                    if (record.state == FavoriteSyncState.CONFIRMED) return Result.success(Unit)
                    if (record.state == FavoriteSyncState.EXECUTING) {
                        record.copy(state = FavoriteSyncState.AWAITING_CONFIRMATION)
                    } else record
                }
                commit(initial.copy(state = FavoriteSyncState.EXECUTING), epoch, initial.revision).getOrElse {
                    return Result.failure(it)
                }
                initial
            }
            var uncertain = false
            val result = try {
                val outcome = if (current.state == FavoriteSyncState.AWAITING_CONFIRMATION) {
                    val remote = if (canContinue(key, epoch, current, isAuthorized)) reconcile(current.request)
                    else Result.failure(expired)
                    val observed = remote.getOrNull()
                    uncertain = observed == null
                    when {
                        remote.isFailure -> Result.failure(checkNotNull(remote.exceptionOrNull()))
                        observed == null -> Result.failure(IllegalStateException("收藏状态待确认"))
                        observed == current.desired -> Result.success(Unit)
                        !canContinue(key, epoch, current, isAuthorized) -> Result.failure(expired)
                        else -> execute(current.request)
                    }
                } else if (canContinue(key, epoch, current, isAuthorized)) {
                    execute(current.request)
                } else {
                    Result.failure(expired)
                }
                (outcome.exceptionOrNull() as? CancellationException)?.let { throw it }
                currentCoroutineContext().ensureActive()
                outcome
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    changes.withLock {
                        val latest = synchronized(lock) { records[key]?.takeIf { sessionEpoch == epoch && activeLocked(key) } }
                        if (latest != null && latest.state != FavoriteSyncState.CONFIRMED) {
                            commit(latest.copy(state = FavoriteSyncState.AWAITING_CONFIRMATION), epoch, latest.revision)
                        }
                    }
                }
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            val latest = changes.withLock {
                val actual = synchronized(lock) {
                    if (sessionEpoch != epoch || !activeLocked(key) || !isAuthorized(current.request)) return Result.failure(expired)
                    records[key] ?: return Result.failure(IllegalStateException("收藏记录缺失"))
                }
                if (actual.state == FavoriteSyncState.CONFIRMED) return Result.success(Unit)
                if (actual.revision != current.revision) {
                    if (result.exceptionOrNull() == WanFailure.LoginRequired) return result
                    synchronized(lock) { scheduledKeys.remove(workKey(current)) }
                    return@withLock actual
                }
                val message = result.exceptionOrNull()?.message ?: "收藏同步失败"
                val settled = when {
                    result.isSuccess -> actual.copy(state = FavoriteSyncState.CONFIRMED, message = "", confirmed = actual.desired)
                    uncertain -> actual.copy(state = FavoriteSyncState.AWAITING_CONFIRMATION, message = message)
                    else -> actual.copy(state = FavoriteSyncState.FAILED, message = message)
                }
                commit(settled, epoch, actual.revision).getOrElse { return Result.failure(it) }
                synchronized(lock) {
                    if (sessionEpoch != epoch || !isAuthorized(current.request)) return Result.failure(expired)
                    scheduledKeys.remove(workKey(actual))
                    val event = if (result.isSuccess) FavoriteEvent.Synced(actual.request) else FavoriteEvent.Failed(actual.request, message)
                    bus.tryEmit(event)
                }
                return result
            }
            target = latest.request
        }
    }

    private fun canContinue(
        key: Identity,
        epoch: Long,
        record: FavoritePending,
        isAuthorized: (FavoriteRequest) -> Boolean,
    ): Boolean = synchronized(lock) {
        sessionEpoch == epoch && activeLocked(key) && records[key]?.revision == record.revision && isAuthorized(record.request)
    }

    /** 兼容原有回调。后台处理器应通过统一入口执行网络请求。 */
    fun complete(request: FavoriteRequest): Boolean = synchronized(lock) {
        val current = currentLocked(request) ?: return false
        replaceLocked(current.copy(state = FavoriteSyncState.CONFIRMED, message = "", confirmed = current.desired))
        persistLocked()
        scheduledKeys.remove(workKey(current))
        bus.tryEmit(FavoriteEvent.Synced(current.request))
        true
    }

    fun complete(key: String) {
        val request = pending.value[key]?.request ?: return
        complete(request)
    }

    fun fail(request: FavoriteRequest, message: String) {
        synchronized(lock) {
            val current = currentLocked(request) ?: return
            replaceLocked(current.copy(state = FavoriteSyncState.FAILED, message = message))
            persistLocked()
            scheduledKeys.remove(workKey(current))
            bus.tryEmit(FavoriteEvent.Failed(current.request, message))
        }
    }

    fun fail(key: String, message: String) {
        val request = pending.value[key]?.request ?: return
        fail(request, message)
    }

    fun pendingFor(identity: String): FavoritePending? = pending.value.values
        .filter { it.request.identity == identity }.maxByOrNull { it.revision }

    /** 使用应用同步器串行处理请求，并保护会话代次对应的回写。 */
    suspend fun runSync(request: FavoriteRequest, sync: FavoriteSync, isAuthorized: (FavoriteRequest) -> Boolean): Result<Unit> =
        runWorker(request, isAuthorized, sync::reconcile, sync::execute)

    /** 查询当前会话中最近一次确认的收藏状态。 */
    fun confirmedState(identity: String): Boolean? = synchronized(lock) {
        if (restoreFailure != null) return@synchronized null
        records.entries.filter { (key, record) ->
            key.article == identity && activeLocked(key) && record.confirmed != null &&
                record.state != FavoriteSyncState.ISOLATED
        }.maxByOrNull { it.value.revision }?.value?.confirmed
    }

    /** 在同一把锁内读取当前目标和阶段，避免界面把旧回包当成新目标的确认。 */
    internal fun latestRecord(request: FavoriteRequest): FavoritePending? = synchronized(lock) {
        val environment = request.environment.ifBlank { request.baseUrl.ifBlank { session.environment } }
        val key = Identity(environment, session.generation, request.userId, request.identity)
        if (restoreFailure != null || !activeLocked(key)) return@synchronized null
        records[key]?.takeIf { it.desired == request.desired }
    }

    /** 校验工作引用仍指向当前会话的当前目标。 */
    fun isCurrent(request: FavoriteRequest): Boolean = synchronized(lock) { currentLocked(request) != null }

    /** 将旧工作载荷解析为当前会话中可验证的目标引用。 */
    fun resolveWorkerRequest(request: FavoriteRequest): FavoriteRequest? = synchronized(lock) {
        if (request.revision > 1L || request.sessionGeneration > 0L || request.environment.isNotBlank()) {
            request.takeIf { currentLocked(it) != null }
        } else {
            legacyRequest(request) ?: request.takeIf { currentLocked(it) != null }
        }
    }

    override fun resetSession() {
        synchronized(lock) {
            session = session.copy(generation = session.generation + 1, userId = null)
            collectionIds?.clear()
            records.clear()
            invalidateLocked()
            persistLocked()
        }
    }

    suspend fun flush() { writer.flush() }

    suspend fun clear() = changes.withLock {
        synchronized(lock) {
            restoreFailure?.let { throw it }
            session = session.copy(generation = session.generation + 1)
            collectionIds?.clear()
            records.clear()
            invalidateLocked()
            persistLocked()
        }
        flush()
    }

    private fun invalidateLocked() {
        sessionEpoch++
        mutation++
        scheduledKeys.clear()
        publishLocked()
    }

    private fun currentLocked(request: FavoriteRequest): FavoritePending? {
        val key = identity(request)
        if (restoreFailure != null || !activeLocked(key)) return null
        return records[key]?.takeIf {
            request.revision > 0L && it.revision == request.revision && it.desired == request.desired &&
                it.state != FavoriteSyncState.CONFIRMED && it.state != FavoriteSyncState.ISOLATED
        }
    }

    /** 判断请求是否仍属于当前登录会话和服务环境。 */
    fun matchesCurrentSession(request: FavoriteRequest): Boolean = synchronized(lock) {
        activeLocked(identity(request))
    }

    internal fun bindSession(userId: Int?, environment: String): Long {
        val generation = synchronized(lock) {
            restoreFailure?.let { throw it }
            val previous = session
            val changed = sessionInjected && previous.environment != environment
            val next = if (changed) previous.generation + 1 else previous.generation
            bindSession(next, userId, environment)
            next
        }
        pending.value.values.forEach { enqueue(it) }
        return generation
    }

    internal fun legacyRequest(request: FavoriteRequest): FavoriteRequest? = synchronized(lock) {
        // 缺少代次的旧载荷只允许触发初始代次的持久目标。
        if (session.generation != 0L || request.sessionGeneration != 0L) return@synchronized null
        val record = records[identity(request)] ?: return@synchronized null
        record.request.takeIf { it.desired == request.desired && record.revision == 2L }
    }

    private fun activeLocked(key: Identity): Boolean = key.generation == session.generation &&
        (!sessionInjected || key.userId == session.userId) &&
        (session.environment.isBlank() || key.environment == session.environment)

    private fun identity(request: FavoriteRequest) = Identity(
        request.environment.ifBlank { request.baseUrl }, request.sessionGeneration, request.userId, request.identity,
    )

    private fun replaceLocked(record: FavoritePending) {
        records[identity(record.request)] = record
        mutation++
        publishLocked()
    }

    private fun publishLocked() {
        pendingRecords.value = records.filter { (key, record) ->
            activeLocked(key) && record.state != FavoriteSyncState.CONFIRMED
        }.values.associateBy { it.request.idempotencyKey }
    }

    private fun enqueue(record: FavoritePending): Result<Unit> = synchronized(lock) {
        if (currentLocked(record.request) == null) return Result.success(Unit)
        val work = workKey(record)
        if (!scheduledKeys.add(work)) return Result.success(Unit)
        try {
            enqueueOperation(DuskOperationRequest(work, HANDLER_ID, record.request.encode()))
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            scheduledKeys.remove(work)
            throw cancelled
        } catch (error: Exception) {
            fail(record.request, error.message ?: "收藏入队失败")
            Result.failure(error)
        }
    }

    private suspend fun commit(record: FavoritePending, epoch: Long, expectedRevision: Long? = null): Result<Unit> {
        val key = identity(record.request)
        val stale = IllegalStateException("收藏会话已变化")
        val write = synchronized(lock) {
            if (sessionEpoch != epoch || !activeLocked(key)) return Result.failure(stale)
            writer.submit {
                val snapshot = synchronized(lock) {
                    if (sessionEpoch != epoch || (expectedRevision != null && records[key]?.revision != expectedRevision)) throw stale
                    records.toMutableMap().apply { put(key, record) }.values.toList()
                }
                store.write(SESSION_KEY, key.generation.toString())
                store.write(KEY, encodeRecords(snapshot))
                synchronized(lock) {
                    if (sessionEpoch != epoch) throw stale
                    replaceLocked(record)
                }
            }
        }
        return write.await()
    }

    private fun workKey(record: FavoritePending): String {
        val legacy = record.revision <= 1L && record.sessionGeneration == 0L && record.environment.isBlank()
        if (legacy) return record.request.workKey()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest((record.environment + "|" + record.request.identity).toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
            .take(32)
        return "favorite:${record.request.userId}:$digest:r${record.revision}:s${record.sessionGeneration}"
    }
    private fun persistLocked() {
        if (restoreFailure != null) return
        writer.submit {
            val (generation, snapshot) = synchronized(lock) { session.generation to records.values.toList() }
            store.write(SESSION_KEY, generation.toString())
            store.write(KEY, encodeRecords(snapshot))
        }
    }

    private fun encodeRecords(records: List<FavoritePending>): String =
        WanJson.encodeToString(ListSerializer(FavoritePending.serializer()), records)

    companion object {
        const val HANDLER_ID: String = "wan-favorite"
        private const val KEY = "favorite-pending"
        private const val SESSION_KEY = "favorite-session-generation"
        private fun pendingKey(): KeyValueKey<List<FavoritePending>> = wanKey(KEY, ListSerializer(FavoritePending.serializer()))
    }
}

/** 应用接线通过包内适配器调用，示例公开接口保持原样。 */
@JvmName("bindSession")
internal fun bindFavoriteSession(gateway: DuskFavoriteGateway, userId: Int, environment: String): Long =
    gateway.bindSession(userId.takeIf { it > 0 }, environment)

/** 将生产请求交给同一个持久状态机。 */
@JvmName("operationHandler")
internal fun favoriteOperationHandler(
    gateway: DuskFavoriteGateway,
    ids: FavoriteCollectionIds,
    currentClient: () -> WanClient,
    onExpired: suspend (FavoriteRequest) -> Unit,
): DuskOperationHandler = DuskOperationHandler { payload ->
    val original = FavoriteRequest.decode(payload)
    val client = currentClient()
    // 保留环境不匹配的跳过契约，此分支不会确认任何收藏记录。
    if (original.baseUrl.isNotBlank() && original.baseUrl != client.baseUrl) return@DuskOperationHandler Result.success(Unit)
    val request = if (original.revision > 0L) original else gateway.legacyRequest(original)
        ?: return@DuskOperationHandler Result.failure(IllegalStateException("旧收藏工作无法验证会话"))
    val authorized: (FavoriteRequest) -> Boolean = {
        it.userId > 0 && it.userId == client.storage.user.value.id &&
            it.environment.ifBlank { it.baseUrl } == client.baseUrl &&
            (it.baseUrl.isBlank() || it.baseUrl == client.baseUrl)
    }
    val sync = FavoriteSync(client.api, ids)
    val result = gateway.runWorker(request, authorized, sync::reconcile, sync::execute)
    if (result.exceptionOrNull() == WanFailure.LoginRequired) onExpired(request)
    result
}

/** 仅允许仍属于当前会话的授权失败清除凭据。 */
@JvmName("expireSession")
internal fun expireFavoriteSession(
    gateway: DuskFavoriteGateway,
    request: FavoriteRequest,
    storage: WanStorage,
    cookies: com.lzq.dusk.session.DuskCookieJar,
    environment: String,
) {
    if (storage.user.value.id != request.userId || !gateway.matchesCurrentSession(request)) return
    gateway.rotateSession(null, environment)
    cookies.clear()
    storage.saveUser(User())
}
