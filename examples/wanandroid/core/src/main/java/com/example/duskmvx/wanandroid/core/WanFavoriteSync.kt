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

import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.work.operation.DuskOperationRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.jsonObject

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

    /** 最近一次执行失败，框架仍会按退避重试，也可由用户手动重试。 */
    FAILED,
}

/** 一条待同步记录。 */
@Serializable
data class FavoritePending(
    val request: FavoriteRequest,
    val state: FavoriteSyncState = FavoriteSyncState.PENDING,
    val message: String = "",
)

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
    private var lastWrite: Job? = null

    /** 会话代次：清理时自增，用于丢弃清理前发起的在途保存与恢复，防止旧账号编号复活。 */
    @Volatile
    private var generation: Long = 0L

    /** 当前会话代次，供在途收藏请求结束写回编号时核对。 */
    fun session(): Long = generation

    /** 从持久化存储恢复；读取期间若已切换会话则丢弃结果。 */
    suspend fun hydrate() {
        val target = store ?: return
        val session = generation
        // 先等已排队的清理写入落盘，避免读到切换账号前的旧文件。
        flush()
        if (session != generation) return
        val raw = runCatching { target.read(KEY) }.getOrNull() ?: return
        val restored = runCatching { WanJson.decodeFromString(MAP_SERIALIZER, raw) }.getOrDefault(emptyMap())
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
        val job = synchronized(lock) { lastWrite }
        job?.join()
    }

    /** 在临界区内生成快照并按调用顺序串行落盘。 */
    private fun persistLocked() {
        val target = store ?: return
        val writer = scope ?: return
        val text = WanJson.encodeToString(MAP_SERIALIZER, values.value)
        val previous = lastWrite
        lastWrite = writer.launch {
            previous?.join()
            target.write(KEY, text)
        }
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
    suspend fun execute(request: FavoriteRequest): Result<Unit> = runCatching {
        val session = ids.session()
        if (request.desired) collect(request, session) else uncollect(request)
    }

    private suspend fun collect(request: FavoriteRequest, session: Long) {
        val internalId = request.internalArticleId()
        if (internalId != null) {
            api.collect(internalId)
        } else {
            val raw = api.addCollection(request.title, request.author, request.link)
            raw.asObjectOrNull()?.let { ids.save(request.identity, it.int("id"), session) }
        }
    }

    private suspend fun uncollect(request: FavoriteRequest) {
        val internalId = request.internalArticleId()
        when {
            request.collectionEntry || request.originId > 0 ->
                api.uncollect(request.articleId, request.originId.takeIf { it > 0 } ?: -1)
            internalId != null -> api.uncollectOrigin(internalId)
            else -> api.uncollect(externalCollectionId(request), -1)
        }
    }

    /** 站外文章通过收藏夹真实编号取消，不能误用原文章编号。 */
    private suspend fun externalCollectionId(request: FavoriteRequest): Int {
        ids.id(request.identity)?.takeIf { it > 0 }?.let { return it }
        for (page in 0 until MAX_COLLECTION_PAGES) {
            val data = api.collections(page).jsonObject
            data.arrayOrNull("datas")?.firstOrNull { it.jsonObject.text("link") == request.link }?.jsonObject?.let { return it.int("id") }
            // `over` 缺失或类型不符说明接口结构已变化，不能按未到底继续翻页。
            val over = data.booleanOrNull("over") ?: throw WanFailure.Parse
            if (over) throw WanFailure.Business(-1, "收藏记录已变化，请刷新收藏夹")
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
 * 成功移除记录，失败保留原因并按框架退避重试。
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
) : FavoriteGateway {
    private val lock = Any()
    private val records = MutableStateFlow<Map<String, FavoritePending>>(emptyMap())
    private val bus = MutableSharedFlow<FavoriteEvent>(extraBufferCapacity = 32)
    private var lastWrite: Job? = null

    override val pending: StateFlow<Map<String, FavoritePending>> = records.asStateFlow()

    override val events: Flow<FavoriteEvent> = bus.asSharedFlow()

    /**
     * 从持久化存储恢复上次未完成的记录。
     *
     * 读取期间新提交的内存记录优先，落盘快照只补齐缺失键；上次若在落盘后、入队前退出，
     * 恢复出的待同步记录会重新入队，同键任务由框架的 KEEP 策略去重。
     */
    suspend fun hydrate() {
        flush()
        val raw = runCatching { store.read(KEY) }.getOrNull() ?: return
        val saved = runCatching { WanJson.decodeFromString(ListSerializer(FavoritePending.serializer()), raw) }.getOrDefault(emptyList())
        val restored = saved.associateBy { it.request.idempotencyKey }
        val requeue: List<FavoritePending>
        synchronized(lock) {
            val current = records.value
            records.value = restored + current
            requeue = restored.values.filter { it.state == FavoriteSyncState.PENDING && it.request.idempotencyKey !in current }
        }
        requeue.forEach { record ->
            runCatching { enqueueOperation(DuskOperationRequest(record.request.workKey(), HANDLER_ID, record.request.encode())) }
                .onFailure { error -> DuskLog.e("收藏队列恢复入队失败", error.message.orEmpty()) }
        }
    }

    override suspend fun submit(request: FavoriteRequest): Result<Unit> {
        val key = request.idempotencyKey
        val queued = synchronized(lock) {
            val existing = records.value[key]
            if (existing != null && existing.state == FavoriteSyncState.PENDING) {
                false
            } else {
                records.value = records.value + (key to FavoritePending(request))
                persistLocked()
                true
            }
        }
        if (!queued) return Result.success(Unit)
        return runCatching { enqueueOperation(DuskOperationRequest(request.workKey(), HANDLER_ID, request.encode())) }
            .onFailure { fail(key, it.message ?: "收藏入队失败") }
    }

    /** Worker 同步成功：移除记录并通知界面刷新收藏列表。 */
    fun complete(key: String) {
        val record = synchronized(lock) {
            val current = records.value[key] ?: return
            records.value = records.value - key
            persistLocked()
            current
        }
        bus.tryEmit(FavoriteEvent.Synced(record.request))
    }

    /** Worker 同步失败一次：保留记录并暴露原因，后续重试成功会自动清除。 */
    fun fail(key: String, message: String) {
        val record = synchronized(lock) {
            val current = records.value[key] ?: return
            records.value = records.value + (key to current.copy(state = FavoriteSyncState.FAILED, message = message))
            persistLocked()
            current
        }
        bus.tryEmit(FavoriteEvent.Failed(record.request, message))
    }

    /** 读取某篇文章当前的待同步记录。 */
    fun pendingFor(identity: String): FavoritePending? =
        records.value.values.lastOrNull { it.request.identity == identity }

    override fun resetSession() {
        synchronized(lock) {
            records.value = emptyMap()
            persistLocked()
        }
        collectionIds?.clear()
    }

    /** 等待挂起的写入完成。 */
    suspend fun flush() {
        val job = synchronized(lock) { lastWrite }
        job?.join()
    }

    /** 仅测试使用：清空本地记录。 */
    suspend fun clear() {
        synchronized(lock) {
            records.value = emptyMap()
            persistLocked()
        }
        flush()
    }

    /** 在临界区内生成快照并按调用顺序串行落盘，避免旧快照覆盖新状态。 */
    private fun persistLocked() {
        val text = WanJson.encodeToString(ListSerializer(FavoritePending.serializer()), records.value.values.toList())
        val previous = lastWrite
        lastWrite = scope.launch {
            previous?.join()
            store.write(KEY, text)
        }
    }

    companion object {
        /** 处理器标识，与 `WanApplication` 的注册保持一致。 */
        const val HANDLER_ID: String = "wan-favorite"

        /** 待同步记录的持久化键名。 */
        private const val KEY = "favorite-pending"
    }
}
