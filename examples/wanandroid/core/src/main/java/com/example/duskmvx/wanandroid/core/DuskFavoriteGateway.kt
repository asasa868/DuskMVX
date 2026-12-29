/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:07"
 * @version 2.11.5
 * @description 基于 DuskWork 的收藏持久队列状态机
 *
 * 入队即返回成功，界面先乐观生效；Worker 在满足网络约束后执行，
 * 会话代次、修订号、写盘顺序与任务重放的不变量保持不变。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueDecodeException
import com.lzq.dusk.storage.keyvalue.KeyValueKey
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.keyvalue.read
import com.lzq.dusk.work.operation.DuskOperationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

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
