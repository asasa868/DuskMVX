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

import com.lzq.dusk.work.operation.DuskOperationHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow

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
