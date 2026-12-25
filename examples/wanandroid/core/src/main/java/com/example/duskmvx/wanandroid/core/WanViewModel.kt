/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面单向状态与任务编排
 *
 * 状态与一次性效果全部委托给 2.0 的单层 `DuskViewModel` 与组合式 `PageController`；
 * 刷新、追加、附加内容、表单与撤销各自持有任务句柄，按最新获胜、运行中忽略与并行三种策略调度，
 * 过期结果用会话版本与页面版本双重拦截，协程取消继续向上传播。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.DuskViewModel
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.session.DuskCookieJar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 每个页面保存独立四态和版本，重试失败分页不会跳页。 */
data class FeedState(
    val items: List<FeedRow> = emptyList(),
    val started: Boolean = false,
    val loading: Boolean = false,
    val appending: Boolean = false,
    val error: WanFailure? = null,
    val next: Int = 0,
    val over: Boolean = false,
    val revision: Long = 0,
    val retryAppend: Boolean = false,
    val header: CoinInfo? = null,
    val cancelled: Boolean = false,
)

/** 多页面状态保持不可变更新，首页附加内容互相独立。 */
data class WanState(
    val pages: Map<PageKey, FeedState> = emptyMap(),
    val banners: List<Banner> = emptyList(),
    val top: List<Article> = emptyList(),
    val hotkeys: List<HotKey> = emptyList(),
    val popular: List<Article> = emptyList(),
    val coin: CoinInfo = CoinInfo(),
    val unread: Int = 0,
    val collected: Set<Int> = emptySet(),
    val collecting: Set<String> = emptySet(),
    val actionRunning: Boolean = false,
    val favoriteOverrides: Map<String, Boolean> = emptyMap(),
    val favoriteSnapshots: Map<String, Boolean> = emptyMap(),
    val loggingOut: Boolean = false,
    val session: Long = 0,
)

/** 一次性界面事件，携带撤销动作以恢复服务器内容。 */
sealed interface WanEffect {
    /** 可撤销提示。 */
    data class Notice(val text: String, val undo: (suspend () -> Unit)? = null) : WanEffect

    /** 需要登录。 */
    data object Login : WanEffect

    /** 表单保存完成。 */
    data object Saved : WanEffect
}

/** 待消费事件由模型持有，界面重建后继续展示，确认后才移除。 */
data class PendingWanEffect(val id: Long, val effect: WanEffect)

/** 页面任务调度策略。 */
private enum class TaskPolicy {
    /** 新任务取消同键旧任务。 */
    LATEST,

    /** 同键任务运行中直接忽略。 */
    IGNORE_WHILE_RUNNING,

    /** 同键任务并行执行。 */
    PARALLEL,
}

/** 页面任务统一使用公开控制器，网络不在构造函数内启动。 */
class WanViewModel(
    val client: WanClient,
    private val cookies: DuskCookieJar,
    private val favorites: FavoriteGateway = ImmediateFavoriteGateway(client.api),
    private val flags: WanFeatureFlags = WanFeatureFlags.inMemory(),
) : DuskViewModel<WanState, WanEffect>(WanState(collected = client.storage.user.value.collectIds.orEmpty().toSet())) {
    private val handles = mutableMapOf<String, Job>()
    private var afterLogin: (() -> Unit)? = null
    private var syncWatching = false
    private var sessionRevision = 0L
    private var loggingOut = false
    private val extrasStarted = mutableSetOf<String>()
    private var hotkeysStarted = false
    private var effectSequence = 0L
    private var undoSequence = 0L
    private val undoMutex = Mutex()
    private val pending = MutableStateFlow<List<PendingWanEffect>>(emptyList())

    /** 当前页面状态。 */
    val state: StateFlow<WanState> get() = uiState

    /** 待确认的一次性事件。 */
    val pendingEffects = pending.asStateFlow()

    /** 本地存储。 */
    val storage: WanStorage get() = client.storage

    /** 待同步的收藏记录，键为幂等键。 */
    val favoritePending: StateFlow<Map<String, FavoritePending>> get() = favorites.pending

    /** 当前生效的功能开关快照。 */
    val featureValues: StateFlow<Map<String, String>> get() = flags.values

    /** 离线阅读是否开启；关闭后阅读页回到纯网络模式。 */
    fun offlineReadingEnabled(snapshot: Map<String, String> = flags.values.value): Boolean = flags.offlineReading(snapshot)

    /** 设置页切换离线阅读开关，写入调试覆盖并立即生效。 */
    fun setOfflineReading(enabled: Boolean) {
        flags.setOfflineReading(enabled)
    }

    /** 判断指定页面在当前会话是否尚未启动首次加载。 */
    fun needsEnter(key: PageKey): Boolean = state.value.pages[key] == null

    /** 首次进入页面时请求，重复进入复用已有状态。 */
    fun enter(key: PageKey) {
        if (state.value.pages[key]?.started != true) refresh(key, forceExtras = false) else if (key.feed == Feed.HOME) homeExtras()
    }

    /** 刷新取消追加任务，重复刷新以最后一次为准。 */
    fun refresh(key: PageKey, forceExtras: Boolean = true) {
        if (key.feed.requiresLogin && (storage.user.value.id == 0 || loggingOut)) {
            updatePage(key) { FeedState(started = true, error = WanFailure.LoginRequired) }
            return
        }
        handles["append:${key.taskKey}"]?.cancel()
        val revision = (state.value.pages[key]?.revision ?: 0) + 1
        val session = sessionRevision
        updatePage(key) { it.copy(started = true, loading = true, appending = false, error = null, revision = revision, retryAppend = false, cancelled = false) }
        if (key.feed == Feed.HOME) homeExtras(force = forceExtras)
        launchTask("refresh:${key.taskKey}", TaskPolicy.LATEST, failure(key, revision, false)) {
            val result = client.page(key, key.feed.start)
            // 取消后即使底层请求不可中断，也不能再把结果写回页面。
            currentCoroutineContext().ensureActive()
            updateState { old ->
                if (session != sessionRevision || old.pages[key]?.revision != revision) {
                    old
                } else {
                    old.copy(
                        pages = old.pages + (key to FeedState(result.items.distinctBy(::rowKey), true, next = result.next, over = result.over, revision = revision, header = result.header)),
                        favoriteSnapshots = replaceFavoriteLinks(old.favoriteSnapshots, key, result.items),
                    )
                }
            }
            if (key.feed == Feed.UNREAD) updateState { it.copy(unread = 0) }
        }
    }

    /** 追加运行中忽略重复，失败保留原页码和已有内容。 */
    fun append(key: PageKey) {
        if (key.feed.requiresLogin && (storage.user.value.id == 0 || loggingOut)) return
        val current = state.value.pages[key] ?: return
        if (current.loading || current.over || current.error != null || current.appending) return
        updatePage(key) { it.copy(appending = true) }
        launchTask("append:${key.taskKey}", TaskPolicy.IGNORE_WHILE_RUNNING, failure(key, current.revision, true)) {
            val result = client.page(key, current.next)
            currentCoroutineContext().ensureActive()
            updateState { old ->
                val value = old.pages[key]
                if (value == null || value.revision != current.revision) {
                    old
                } else {
                    old.copy(
                        pages = old.pages + (key to value.copy(
                            items = (value.items + result.items).distinctBy(::rowKey),
                            next = result.next,
                            over = result.over,
                            appending = false,
                            error = null,
                            retryAppend = false,
                            cancelled = false,
                        )),
                        favoriteSnapshots = replaceFavoriteLinks(old.favoriteSnapshots, key, result.items),
                    )
                }
            }
        }
    }

    /** 根据失败位置重试，禁止失败分页被误当作刷新。 */
    fun retry(key: PageKey) {
        val append = state.value.pages[key]?.retryAppend == true
        if (append) {
            updatePage(key) { it.copy(error = null) }
            this.append(key)
        } else {
            refresh(key)
        }
    }

    /** 用户主动取消保持内容，不产生失败事件。 */
    fun cancel(key: PageKey) {
        handles["refresh:${key.taskKey}"]?.cancel()
        handles["append:${key.taskKey}"]?.cancel()
        updatePage(key) { it.copy(loading = false, appending = false, cancelled = true) }
    }

    /** 首页四类附加数据独立并行，某项失败不会抹掉文章。 */
    fun homeExtras(force: Boolean = false) {
        hotkeys(force)
        val session = sessionRevision
        listOf("banners", "top", "popular").forEach { name ->
            if (!force && name in extrasStarted) return@forEach
            extrasStarted += name
            launchTask("extra:$name", TaskPolicy.LATEST, { _, error ->
                if (session == sessionRevision) extrasStarted -= name
                DuskLog.e("首页附加内容", wanFailure(error).message.orEmpty())
            }) {
                if (name == "banners") {
                    val value = client.api.banners().wanValue()
                    updateState { if (session == sessionRevision) it.copy(banners = value) else it }
                } else {
                    val result = if (name == "top") client.api.top() else client.api.popularQuestions()
                    val value = result.wanValue()
                    updateState { old ->
                        if (session != sessionRevision) {
                            old
                        } else {
                            val snapshots = old.favoriteSnapshots + value.associate { it.link to it.collect }
                            if (name == "top") old.copy(top = value, favoriteSnapshots = snapshots) else old.copy(popular = value, favoriteSnapshots = snapshots)
                        }
                    }
                }
            }
        }
    }

    /** 搜索页只请求热词，重复进入复用当前会话结果。 */
    fun hotkeys(force: Boolean = false) {
        if (hotkeysStarted && !force) return
        hotkeysStarted = true
        val session = sessionRevision
        launchTask("hotkeys", TaskPolicy.LATEST, { _, error ->
            if (session == sessionRevision) hotkeysStarted = false
            DuskLog.e("热门搜索", wanFailure(error).message.orEmpty())
        }) {
            val values = client.api.hotkeys().wanValue()
            updateState { if (session == sessionRevision) it.copy(hotkeys = values) else it }
        }
    }

    /** 个人页进入和登录成功后同步用户、积分和消息数。 */
    fun account() {
        if (storage.user.value.id == 0 || loggingOut) return
        val session = sessionRevision
        launchTask("account", TaskPolicy.LATEST, { _, error ->
            if (session == sessionRevision && wanFailure(error) == WanFailure.LoginRequired) {
                expireSession()
                emit(WanEffect.Login)
            } else {
                DuskLog.e("用户信息读取失败", wanFailure(error).message.orEmpty())
            }
        }) {
            val info = client.api.userInfo().wanValue()
            if (session != sessionRevision) return@launchTask
            storage.saveUser(info.userInfo)
            updateState { if (session != sessionRevision) it else it.copy(collected = info.userInfo.collectIds.orEmpty().toSet()) }
            try {
                val coin = client.api.coinInfo().wanValue()
                updateState { if (session != sessionRevision) it else it.copy(coin = coin) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (wanFailure(error) == WanFailure.LoginRequired) throw error
                DuskLog.e("积分读取失败", wanFailure(error).message.orEmpty())
            }
            if (session != sessionRevision) return@launchTask
            try {
                val unread = client.api.unreadCount().wanValue()
                updateState { if (session != sessionRevision) it else it.copy(unread = unread) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (wanFailure(error) == WanFailure.LoginRequired) throw error
                DuskLog.e("未读消息读取失败", wanFailure(error).message.orEmpty())
            }
        }
    }

    /** 需要登录的动作保留一次重试入口，登录成功后继续。 */
    fun authenticated(action: () -> Unit) {
        if (loggingOut) {
            notice("正在退出登录，请稍候")
            return
        }
        if (storage.user.value.id > 0) action() else {
            afterLogin = action
            emit(WanEffect.Login)
        }
    }

    /** 登录弹层关闭的事件入口。 */
    fun dismissLogin() {
        afterLogin = null
    }

    /** 登录或注册由用户提交触发，口令不会写入状态或日志。 */
    fun login(username: String, password: String, repeated: String?, onFailure: (String) -> Unit = {}, onSuccess: () -> Unit) = action(onFailure) {
        require(username.isNotBlank() && password.isNotBlank()) { "请填写用户名和密码" }
        if (repeated != null) require(password == repeated) { "两次密码不一致" }
        val user = if (repeated == null) {
            client.api.login(username.trim(), password)
        } else {
            client.api.register(username.trim(), password, repeated)
        }.wanValue()
        val pendingAction = afterLogin
        resetSessionState(cancelAction = false)
        storage.saveUser(user)
        onSuccess()
        account()
        pendingAction?.invoke()
    }

    /** 退出后清理会话和服务器收藏状态，浏览记录与个性化保留。 */
    fun logout() {
        if (state.value.actionRunning) {
            notice("操作正在进行，请稍后重试")
            return
        }
        resetSessionState()
        loggingOut = true
        updateState { it.copy(loggingOut = true) }
        action {
            try {
                client.api.logout().wanValue()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                DuskLog.e("服务器退出未确认，本机会话已结束", error.javaClass.simpleName)
            } finally {
                cookies.clear()
                storage.saveUser(User())
                loggingOut = false
                updateState { it.copy(loggingOut = false) }
            }
        }
    }

    /** 链接身份优先于服务端旧快照，取消后不会因旧收藏标志再次选中。 */
    fun isFavorite(article: Article): Boolean = storage.user.value.id > 0 && (
        state.value.favoriteOverrides[article.link]
            ?: state.value.favoriteSnapshots[article.link]
            ?: (internalArticleId(article)?.let { it in state.value.collected } == true || sessionRevision == 0L && article.collect)
        )

    /** 收藏切换：本地先乐观生效，再由收藏队列同步到服务端。 */
    fun favorite(article: Article): Unit = setFavorite(article, !isFavorite(article))

    /**
     * 收藏或取消收藏。
     *
     * 本地立即乐观生效并持久化待同步项：在线路径同步完成，断网时由后台队列在恢复网络后重放，
     * 同步失败会撤销本次乐观值并按框架退避重试。
     */
    private fun setFavorite(article: Article, desired: Boolean): Unit = authenticated {
        val identity = article.link
        if (identity in state.value.collecting) return@authenticated
        val internalId = internalArticleId(article)
        val session = sessionRevision
        val selected = !desired
        val previous = state.value.favoriteOverrides[identity]
        updateState {
            it.copy(
                collecting = it.collecting + identity,
                favoriteOverrides = it.favoriteOverrides + (identity to desired),
            )
        }
        launchTask("favorite:$identity", TaskPolicy.IGNORE_WHILE_RUNNING, { task, error ->
            if (session != sessionRevision) return@launchTask
            // 同步失败时撤销本次乐观值，回到操作前的选中状态。
            task.updateState {
                it.copy(
                    collecting = it.collecting - identity,
                    favoriteOverrides = if (previous == null) it.favoriteOverrides - identity else it.favoriteOverrides + (identity to previous),
                )
            }
            if (wanFailure(error) == WanFailure.LoginRequired) {
                expireSession()
                afterLogin = { setFavorite(article, desired) }
                emit(WanEffect.Login)
            } else {
                emit(WanEffect.Notice(wanFailure(error).message.orEmpty()))
            }
        }) {
            favorites.submit(favoriteRequestOf(article, storage.user.value.id, desired, client.baseUrl)).getOrThrow()
            if (session != sessionRevision) return@launchTask
            updateState {
                it.copy(
                    collecting = it.collecting - identity,
                    favoriteOverrides = it.favoriteOverrides + (identity to desired),
                    collected = if (internalId == null) it.collected else if (selected) it.collected - internalId else it.collected + internalId,
                )
            }
            if (state.value.pages.containsKey(PageKey(Feed.COLLECTIONS))) refresh(PageKey(Feed.COLLECTIONS))
            emit(
                WanEffect.Notice(
                    if (selected) "已取消收藏" else "已加入收藏",
                    undo = undo@{
                        if (session != sessionRevision) throw WanFailure.Business(-1, "账号已切换，无法撤销旧操作")
                        favorites.submit(favoriteRequestOf(article, storage.user.value.id, !desired, client.baseUrl)).getOrThrow()
                        if (session != sessionRevision) return@undo
                        updateState {
                            it.copy(
                                favoriteOverrides = it.favoriteOverrides + (identity to selected),
                                collected = if (internalId == null) it.collected else if (selected) it.collected + internalId else it.collected - internalId,
                            )
                        }
                        account()
                        refresh(PageKey(Feed.COLLECTIONS))
                    },
                ),
            )
        }
    }

    /** 手动重试一条失败的收藏变更。 */
    fun retryFavorite(article: Article) {
        val identity = articleIdentity(article)
        val record = favorites.pending.value.values.lastOrNull { it.request.identity == identity && it.state == FavoriteSyncState.FAILED } ?: return
        authenticated {
            launchTask("favorite-retry:$identity", TaskPolicy.IGNORE_WHILE_RUNNING, { _, error ->
                emit(WanEffect.Notice(wanFailure(error).message.orEmpty()))
            }) {
                favorites.submit(record.request).getOrThrow()
            }
        }
    }

    /**
     * 订阅收藏队列的完成事件。
     *
     * 重复调用只注册一次；队列成功同步后刷新收藏夹，失败时提示原因，登录失效则回到登录入口。
     */
    fun watchFavoriteSync() {
        if (syncWatching) return
        syncWatching = true
        launchTask(SYNC_TASK, TaskPolicy.PARALLEL) {
            favorites.events.collect { event ->
                when (event) {
                    is FavoriteEvent.Synced -> if (state.value.pages.containsKey(PageKey(Feed.COLLECTIONS))) refresh(PageKey(Feed.COLLECTIONS))
                    is FavoriteEvent.Failed -> if (event.message == WanFailure.LoginRequired.message) {
                        expireSession()
                        emit(WanEffect.Login)
                    } else {
                        notice(event.message.ifBlank { "收藏同步失败，联网后会自动重试" })
                    }
                }
            }
        }
    }

    /** 取回指定文章的正文离线资源。 */
    fun articleResource(article: Article): OfflineFirstResource<CachedArticle> = client.articleResource(article)

    /**
     * 按开关启动正文加载；关闭离线阅读时不读缓存也不写缓存。
     *
     * 加载任务挂在 ViewModel 作用域，离开阅读页不会主动取消，以便在后台完成缓存刷新与落盘；
     * 同一链接已有加载任务时重复调用直接忽略。
     */
    fun loadArticle(article: Article) {
        if (!offlineReadingEnabled()) return
        launchTask("reader:" + article.link, TaskPolicy.IGNORE_WHILE_RUNNING) {
            articleResource(article).start(kotlinx.coroutines.CoroutineScope(currentCoroutineContext()))
        }
    }

    /** 表单与删除共用任务策略和错误契约，成功后发出单次事件。 */
    fun action(onFailure: (String) -> Unit = {}, work: suspend () -> Unit) {
        if (state.value.actionRunning) {
            val message = "操作正在进行，请稍后重试"
            onFailure(message)
            notice(message)
            return
        }
        val session = sessionRevision
        updateState { it.copy(actionRunning = true) }
        launchTask("action", TaskPolicy.IGNORE_WHILE_RUNNING, { task, error ->
            if (session != sessionRevision) return@launchTask
            val failure = wanFailure(error)
            task.updateState { it.copy(actionRunning = false) }
            onFailure(failure.message.orEmpty())
            if (failure == WanFailure.LoginRequired) {
                expireSession()
                emit(WanEffect.Login)
            } else {
                emit(WanEffect.Notice(failure.message.orEmpty()))
            }
        }) {
            work()
            if (session == sessionRevision) {
                updateState { it.copy(actionRunning = false) }
                emit(WanEffect.Saved)
            }
        }
    }

    /** 撤销独立排队，不被表单动作丢弃；会话切换取消执行与排队。 */
    fun undo(work: suspend () -> Unit) {
        val session = sessionRevision
        val key = "undo:${++undoSequence}"
        launchTask(key, TaskPolicy.PARALLEL, { _, error ->
            if (session != sessionRevision) return@launchTask
            val failure = wanFailure(error)
            if (failure == WanFailure.LoginRequired) {
                expireSession()
                emit(WanEffect.Login)
            } else {
                notice(failure.message.orEmpty())
            }
        }) {
            undoMutex.withLock { if (session == sessionRevision) work() }
        }
    }

    /** 显示可撤销的一次性提示。 */
    fun notice(text: String, undo: (suspend () -> Unit)? = null) = emit(WanEffect.Notice(text, undo))

    /** 界面完成展示或执行撤销后确认事件，重建取消展示不会误确认。 */
    fun acknowledgeEffect(id: Long) {
        pending.value = pending.value.filterNot { it.id == id }
    }

    private fun emit(effect: WanEffect) {
        if (effect != WanEffect.Saved) pending.value = pending.value + PendingWanEffect(++effectSequence, effect)
        launchTask("effect", TaskPolicy.PARALLEL) { emitEffect(effect) }
    }

    private fun updatePage(key: PageKey, reducer: (FeedState) -> FeedState) {
        updateState { it.copy(pages = it.pages + (key to reducer(it.pages[key] ?: FeedState(next = key.feed.start)))) }
    }

    private fun failure(key: PageKey, revision: Long, append: Boolean): (TaskContext, Throwable) -> Unit {
        val session = sessionRevision
        return { task, error ->
            val failure = wanFailure(error)
            DuskLog.e("页面请求失败", key.feed.name + " " + failure.message.orEmpty() + " " + error.javaClass.simpleName + " " + error.message.orEmpty())
            task.updateState { old ->
                val current = old.pages[key]
                // 旧会话的失败即使页码碰巧相同，也不能污染新会话。
                if (current?.revision != revision || session != sessionRevision) {
                    old
                } else {
                    old.copy(pages = old.pages + (key to current.copy(loading = false, appending = false, error = failure, retryAppend = append)))
                }
            }
            if (failure == WanFailure.LoginRequired && session == sessionRevision && state.value.pages[key]?.revision == revision) {
                expireSession()
                afterLogin = { refresh(key) }
                emit(WanEffect.Login)
            }
        }
    }

    /** 新会话不会继承旧账号的任务、收藏映射和服务端快照。 */
    private fun resetSessionState(cancelAction: Boolean = true) {
        sessionRevision++
        // 收藏同步的订阅与页面任务生命周期不同，账号切换后仍需继续接收队列事件；
        // 登录中的动作也不在这次会话切换中取消。两者保留在句柄表里继续受追踪，
        // 其余任务先移出句柄表再取消，避免取消回调改写表时漏删或误删。
        val retained = handles.keys.filter { key -> key == SYNC_TASK || (!cancelAction && key == "action") }.toSet()
        handles.filterKeys { key -> key !in retained }.toList().forEach { (name, job) ->
            handles.remove(name)
            job.cancel()
        }
        afterLogin = null
        favorites.resetSession()
        pending.value = emptyList()
        extrasStarted.clear()
        hotkeysStarted = false
        updateState { old ->
            // 登录弹层可能覆盖当前列表，保留公开正文以免关闭弹层后只剩永久加载态。
            val publicPages = old.pages
                .filter { (key, page) -> !key.feed.requiresLogin && !(page.loading && page.items.isEmpty()) }
                .mapValues { (_, page) -> page.copy(started = false, loading = false, appending = false, error = null, retryAppend = false, cancelled = false) }
            WanState(
                pages = publicPages,
                banners = old.banners,
                top = old.top.map { article -> article.copy(collect = false) },
                hotkeys = old.hotkeys,
                popular = old.popular.map { article -> article.copy(collect = false) },
                session = sessionRevision,
            )
        }
    }

    private fun expireSession() {
        resetSessionState()
        cookies.clear()
        storage.saveUser(User())
    }

    private fun favoriteLinks(key: PageKey, rows: List<FeedRow>): Map<String, Boolean> =
        if (key.feed == Feed.HISTORY || storage.user.value.id == 0) {
            emptyMap()
        } else {
            rows.filterIsInstance<Article>().filter { it.link.isNotBlank() }.associate { it.link to it.collect }
        }

    private fun replaceFavoriteLinks(before: Map<String, Boolean>, key: PageKey, rows: List<FeedRow>): Map<String, Boolean> =
        before + favoriteLinks(key, rows)

    private fun rowKey(row: FeedRow) = rowIdentity(row)

    override fun onCleared() {
        // 取消未启动的任务会同步触发完成回调，回调会改写 handles，必须先取快照再取消。
        handles.values.toList().forEach { it.cancel() }
        handles.clear()
        super.onCleared()
    }

    private companion object {
        /** 收藏同步订阅的任务键，账号切换时不取消。 */
        const val SYNC_TASK = "favorite-sync"
    }

    /** 任务上下文：与公开控制器保持同一个状态与效果通道。 */
    private inner class TaskContext(val name: String) {
        /** 以归约函数更新页面状态。 */
        fun updateState(reducer: (WanState) -> WanState) = this@WanViewModel.updateState(reducer)

        /** 投递一次性效果。 */
        suspend fun emitEffect(effect: WanEffect) = this@WanViewModel.emitEffect(effect)
    }

    /** 按策略调度任务，并把最新句柄登记到同一张表。 */
    private fun launchTask(
        name: String,
        policy: TaskPolicy,
        onFailure: (TaskContext, Throwable) -> Unit = { _, _ -> },
        block: suspend TaskContext.() -> Unit,
    ) {
        val existing = handles[name]
        if (policy == TaskPolicy.LATEST) existing?.cancel()
        if (policy == TaskPolicy.IGNORE_WHILE_RUNNING && existing?.isActive == true) return
        val context = TaskContext(name)
        val job = controller.launchTask(onError = { error -> onFailure(context, error) }) { context.block() }
        handles[name] = job
        job.invokeOnCompletion { if (handles[name] === job) handles.remove(name) }
    }
}

/** 章节分段属于条目身份，不能因共享章节编号丢掉不同分组。 */
fun rowIdentity(row: FeedRow): String = when (row) {
    is HarmonySection -> "${row.name}:${row.chapter.id}"
    is Article -> {
        val id = if (row.collectionEntry) row.originId else row.id
        if (id > 0 && !row.linkOnly) "article:$id" else row.link.ifBlank { row.toString() }
    }
    is Chapter -> "chapter:${row.id}"
    is WxChapter -> "wx:${row.id}"
    is NaviGroup -> "nav:${row.cid}"
    is CoinInfo -> "user:${row.userId}"
    is Friend -> "friend:${row.id}:${row.link}"
    is Tool -> "tool:${row.id}:${row.link}"
    is Todo -> "todo:${row.id}"
    is CoinRecord -> "coin:${row.id}"
    is Message -> "message:${row.id}"
    is Comment -> "comment:${row.id}"
    is MavenPackage -> row.name
    is MavenVersion -> "${row.group}:${row.artifact}:${row.version}"
}
