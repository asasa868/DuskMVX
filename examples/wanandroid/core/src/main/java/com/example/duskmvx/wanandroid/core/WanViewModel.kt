package com.example.duskmvx.wanandroid.core

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import com.lzq.dawn.page.*
import com.lzq.dawn.util.log.LogUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 每个页面保存独立四态和版本，重试失败分页不会跳页。 */
data class FeedState(val items: List<JsonObject> = emptyList(), val started: Boolean = false, val loading: Boolean = false, val appending: Boolean = false,
    val error: WanFailure? = null, val next: Int = 0, val over: Boolean = false, val revision: Long = 0, val retryAppend: Boolean = false, val header: JsonObject? = null, val cancelled: Boolean = false)
/** 多页面状态保持不可变更新，首页附加内容互相独立。 */
data class WanState(val pages: Map<PageKey, FeedState> = emptyMap(), val banners: List<Banner> = emptyList(), val top: List<Article> = emptyList(),
    val hotkeys: List<HotKey> = emptyList(), val popular: List<Article> = emptyList(), val coin: CoinInfo = CoinInfo(), val unread: Int = 0,
    val collected: Set<Int> = emptySet(), val collecting: Set<String> = emptySet(), val actionRunning: Boolean = false,
    val favoriteOverrides: Map<String,Boolean> = emptyMap(), val favoriteSnapshots: Map<String,Boolean> = emptyMap(), val loggingOut: Boolean = false, val session: Long = 0)
/** 一次性界面事件，携带撤销动作以恢复服务器内容。 */
sealed interface WanEffect {
    data class Notice(val text: String, val undo: (suspend () -> Unit)? = null) : WanEffect
    data object Login : WanEffect
    data object Saved : WanEffect
}
/** 待消费事件由模型持有，界面重建后继续展示，确认后才移除。 */
data class PendingWanEffect(val id: Long, val effect: WanEffect)

/** 页面任务统一使用公开控制器，网络不在构造函数内启动。 */
class WanViewModel(val client: WanClient, private val cookies: PersistentCookieJar) : ViewModel() {
    private val controller = PageController<WanState, WanEffect>(WanState(collected=client.storage.user.value.collectIds.orEmpty().toSet()), viewModelScope)
    private val handles = mutableMapOf<String, TaskHandle>()
    private var afterLogin: (() -> Unit)? = null
    private val externalCollections = mutableMapOf<String,Int>()
    private var sessionRevision = 0L
    private var loggingOut = false
    private val extrasStarted = mutableSetOf<String>()
    private var hotkeysStarted = false
    private var effectSequence = 0L
    private var undoSequence = 0L
    private val undoMutex = Mutex()
    private val pending = MutableStateFlow<List<PendingWanEffect>>(emptyList())
    val pendingEffects = pending.asStateFlow()
    val state = controller.state
    val tasks = controller.tasks
    val effects = controller.effects
    val storage get() = client.storage
    /** 首次进入页面时请求，重复进入复用已有状态。 */
    fun enter(key: PageKey) { if (state.value.pages[key]?.started != true) refresh(key,forceExtras=false) else if(key.feed==Feed.HOME)homeExtras() }
    /** 刷新取消追加任务，跨键版本阻止旧分页回写。 */
    fun refresh(key: PageKey, forceExtras: Boolean = true) {
        if(key.feed.requiresLogin && (storage.user.value.id==0 || loggingOut)){updatePage(key){FeedState(started=true,error=WanFailure.LoginRequired)};return}
        handles["append:${key.taskKey}"]?.cancel()
        val revision = (state.value.pages[key]?.revision ?: 0) + 1
        val session=sessionRevision
        updatePage(key) { it.copy(started=true, loading=true, appending=false, error=null, revision=revision, retryAppend=false, cancelled=false) }
        if(key.feed==Feed.HOME)homeExtras(force=forceExtras)
        val handle = controller.launchTask("refresh:${key.taskKey}", TaskPolicy.LATEST, failure(key, revision, false), PageTask { task ->
            val result = client.page(key, key.feed.start)
            task.updateState { old -> if (session!=sessionRevision || old.pages[key]?.revision != revision) old else old.copy(pages=old.pages + (key to FeedState(result.items.distinctBy(::rowKey), true, next=result.next, over=result.over, revision=revision, header=result.header)),favoriteSnapshots=replaceFavoriteLinks(old.favoriteSnapshots,key,result.items)) }
            if (key.feed == Feed.UNREAD) task.updateState { it.copy(unread=0) }
        })
        handles["refresh:${key.taskKey}"] = handle
    }
    /** 追加运行中忽略重复，失败保留原页码和已有内容。 */
    fun append(key: PageKey) {
        if(key.feed.requiresLogin && (storage.user.value.id==0 || loggingOut))return
        val current = state.value.pages[key] ?: return
        if (current.loading || current.over || current.error != null || current.appending) return
        updatePage(key) { it.copy(appending=true) }
        val handle = controller.launchTask("append:${key.taskKey}", TaskPolicy.IGNORE_WHILE_RUNNING, failure(key, current.revision, true), PageTask { task ->
            val result = client.page(key, current.next)
            task.updateState { old ->
                val value = old.pages[key]
                if (value == null || value.revision != current.revision) old else old.copy(
                    pages=old.pages + (key to value.copy(items=(value.items+result.items).distinctBy(::rowKey), next=result.next, over=result.over, appending=false, error=null,retryAppend=false,cancelled=false)),
                    favoriteSnapshots=replaceFavoriteLinks(old.favoriteSnapshots,key,result.items))
            }
        })
        handles["append:${key.taskKey}"] = handle
    }
    /** 根据失败位置重试，禁止失败分页被误当作刷新。 */
    fun retry(key: PageKey) { val append = state.value.pages[key]?.retryAppend == true; if (append) { updatePage(key) { it.copy(error=null) }; this.append(key) } else refresh(key) }
    /** 用户主动取消保持内容，不产生失败事件。 */
    fun cancel(key: PageKey) { handles["refresh:${key.taskKey}"]?.cancel(); handles["append:${key.taskKey}"]?.cancel(); updatePage(key) { it.copy(loading=false, appending=false, cancelled=true) } }
    /** 首页四类附加数据独立并行，某项失败不会抹掉文章。 */
    fun homeExtras(force: Boolean = false) {
        hotkeys(force)
        val session=sessionRevision
        listOf("banners","top","popular").forEach { name ->
            if(!force && name in extrasStarted)return@forEach
            extrasStarted+=name
            handles["extra:$name"]=controller.launchTask("extra:$name",TaskPolicy.LATEST,TaskFailure { _, error ->
                if(session==sessionRevision)extrasStarted-=name
                LogUtils.e("首页附加内容",wanFailure(error).message.orEmpty())
            },PageTask { task ->
                if(name=="banners") {
                    val value=client.decode<List<Banner>>(client.api.banners())
                    task.updateState {if(session==sessionRevision)it.copy(banners=value)else it}
                }else {
                    val value=(if(name=="top")client.api.top()else client.api.popularQuestions()).asJsonArray.map {client.article(it.asJsonObject)}
                    task.updateState { old ->
                        if(session!=sessionRevision)old else {
                            val snapshots=old.favoriteSnapshots+value.associate{it.link to it.collect}
                            if(name=="top")old.copy(top=value,favoriteSnapshots=snapshots)else old.copy(popular=value,favoriteSnapshots=snapshots)
                        }
                    }
                }
            })
        }
    }
    /** 搜索页只请求热词，重复进入复用当前会话结果。 */
    fun hotkeys(force: Boolean = false) {
        if(hotkeysStarted && !force)return
        hotkeysStarted=true
        val session=sessionRevision
        handles["hotkeys"]=controller.launchTask("hotkeys",TaskPolicy.LATEST,TaskFailure { _, error -> if(session==sessionRevision)hotkeysStarted=false;LogUtils.e("热门搜索",wanFailure(error).message.orEmpty()) },PageTask { task ->
            val values=client.decode<List<HotKey>>(client.api.hotkeys());task.updateState { if(session==sessionRevision)it.copy(hotkeys=values)else it }
        })
    }
    /** 个人页进入和登录成功后同步用户、积分和消息数。 */
    fun account() {
        if (storage.user.value.id == 0 || loggingOut) return
        val session=sessionRevision
        handles["account"]=controller.launchTask("account", TaskPolicy.LATEST, TaskFailure { _, error -> if (session==sessionRevision && wanFailure(error) == WanFailure.LoginRequired) { expireSession(); emit(WanEffect.Login) }else LogUtils.e("用户信息读取失败",wanFailure(error).message.orEmpty()) }, PageTask { task ->
            val info = client.decode<UserInfo>(client.api.userInfo()); if(session!=sessionRevision)return@PageTask
            storage.saveUser(info.userInfo)
            task.updateState { if(session!=sessionRevision)it else it.copy(collected=info.userInfo.collectIds.orEmpty().toSet()) }
            try {
                val coin=client.decode<CoinInfo>(client.api.coinInfo())
                task.updateState {if(session!=sessionRevision)it else it.copy(coin=coin)}
            }catch(error:Exception){if(wanFailure(error)==WanFailure.LoginRequired)throw error;LogUtils.e("积分读取失败",wanFailure(error).message.orEmpty())}
            if(session!=sessionRevision)return@PageTask
            try {
                val unread=client.api.unreadCount().asInt
                task.updateState {if(session!=sessionRevision)it else it.copy(unread=unread)}
            }catch(error:Exception){if(wanFailure(error)==WanFailure.LoginRequired)throw error;LogUtils.e("未读消息读取失败",wanFailure(error).message.orEmpty())}
        })
    }
    /** 需要登录的动作保留一次重试入口，登录成功后继续。 */
    fun authenticated(action: () -> Unit) {
        if(loggingOut){notice("正在退出登录，请稍候");return}
        if (storage.user.value.id > 0) action() else { afterLogin=action; emit(WanEffect.Login) }
    }
    /** 登录弹层关闭的事件入口。 */
    fun dismissLogin() { afterLogin=null }
    /** 登录或注册由用户提交触发，口令不会写入状态或日志。 */
    fun login(username: String, password: String, repeated: String?, onFailure: (String)->Unit = {}, onSuccess: () -> Unit) = action(onFailure) {
        require(username.isNotBlank() && password.isNotBlank()) { "请填写用户名和密码" }
        if (repeated != null) require(password == repeated) { "两次密码不一致" }
        val raw = if (repeated == null) client.api.login(username.trim(), password) else client.api.register(username.trim(), password, repeated)
        val pendingAction=afterLogin
        resetSessionState(cancelAction=false); storage.saveUser(client.user(raw)); onSuccess(); account(); pendingAction?.invoke()
    }
    /** 退出后清理会话和服务器收藏状态，浏览记录与个性化保留。 */
    fun logout() {
        if(state.value.actionRunning){notice("操作正在进行，请稍后重试");return}
        resetSessionState();loggingOut=true
        controller.updateState { it.copy(loggingOut=true) }
        action {
            try { client.api.logout() }
            catch(error: Exception){if(error is CancellationException)throw error;LogUtils.e("服务器退出未确认，本机会话已结束",error.javaClass.simpleName)}
            finally {cookies.clear();storage.saveUser(User());loggingOut=false;controller.updateState {it.copy(loggingOut=false)}}
        }
    }
    /** 链接身份优先于服务端旧快照，取消后不会因旧收藏标志再次选中。 */
    fun isFavorite(article: Article): Boolean = storage.user.value.id>0 && (state.value.favoriteOverrides[article.link]
        ?: state.value.favoriteSnapshots[article.link] ?: (internalArticleId(article)?.let{it in state.value.collected}==true || sessionRevision==0L && article.collect))
    /** 收藏切换成功后提交界面状态，失败不会留下乐观脏状态。 */
    fun favorite(article: Article): Unit = setFavorite(article,!isFavorite(article))
    private fun setFavorite(article: Article, desired: Boolean): Unit = authenticated {
        val identity = article.link
        if (identity in state.value.collecting) return@authenticated
        val internalId = internalArticleId(article)
        val session=sessionRevision
        val selected = !desired
        controller.updateState { it.copy(collecting=it.collecting+identity) }
        handles["favorite:$identity"]=controller.launchTask("favorite:$identity", TaskPolicy.IGNORE_WHILE_RUNNING, TaskFailure { task, error ->
            if(session!=sessionRevision)return@TaskFailure
            task.updateState { it.copy(collecting=it.collecting-identity) };if(wanFailure(error)==WanFailure.LoginRequired){expireSession();afterLogin={setFavorite(article,desired)};emit(WanEffect.Login)}else emit(WanEffect.Notice(wanFailure(error).message.orEmpty()))
        }, PageTask { task ->
            if (selected) {
                if (article.collectionEntry || article.originId>0) client.api.uncollect(article.id, article.originId.takeIf{it>0} ?: -1)
                else if (internalId != null) client.api.uncollectOrigin(internalId)
                else client.api.uncollect(externalCollectionId(article), -1)
            } else { if (internalId != null) client.api.collect(internalId) else {val result=client.api.addCollection(article.title, article.author, article.link);if(result.isJsonObject)externalCollections[identity]=result.asJsonObject.int("id")} }
            if(session!=sessionRevision)return@PageTask
            val addedCollectionId=externalCollections[identity]
            task.updateState { it.copy(collected=if(internalId==null)it.collected else if(selected)it.collected-internalId else it.collected+internalId, collecting=it.collecting-identity,favoriteOverrides=it.favoriteOverrides+(identity to desired)) }
            if(state.value.pages.containsKey(PageKey(Feed.COLLECTIONS)))refresh(PageKey(Feed.COLLECTIONS))
            emit(WanEffect.Notice(if(selected) "已取消收藏" else "已加入收藏", undo=undo@{
                if(session!=sessionRevision)throw WanFailure.Business(-1,"账号已切换，无法撤销旧操作")
                if(selected) { if(internalId != null) client.api.collect(internalId) else {val raw=client.api.addCollection(article.title,article.author,article.link);if(session==sessionRevision && raw.isJsonObject)externalCollections[identity]=raw.asJsonObject.int("id")} }
                else { if(internalId != null) client.api.uncollectOrigin(internalId) else client.api.uncollect(addedCollectionId ?: externalCollectionId(article),-1) }
                if(session!=sessionRevision)return@undo
                controller.updateState {it.copy(favoriteOverrides=it.favoriteOverrides+(identity to selected),collected=if(internalId==null)it.collected else if(selected)it.collected+internalId else it.collected-internalId)}
                account(); refresh(PageKey(Feed.COLLECTIONS))
            }))
        })
    }
    /** 站外文章通过收藏夹真实编号取消，不能误用原文章编号。 */
    private suspend fun externalCollectionId(article: Article): Int {
        externalCollections[article.link]?.takeIf{it>0}?.let{return it}
        if(article.collectionEntry && article.id>0)return article.id
        var page=0
        while(true) {
            val data=client.api.collections(page).asJsonObject
            data.getAsJsonArray("datas").firstOrNull{it.asJsonObject.text("link")==article.link}?.asJsonObject?.let{return it.int("id")}
            if(data.bool("over"))throw WanFailure.Business(-1,"收藏记录已变化，请刷新收藏夹")
            page++
        }
    }
    /** 表单与删除共用任务策略和错误契约，成功后发出单次事件。 */
    fun action(onFailure: (String)->Unit = {}, work: suspend () -> Unit) {
        if (state.value.actionRunning) {val message="操作正在进行，请稍后重试";onFailure(message);notice(message);return}
        val session=sessionRevision
        controller.updateState { it.copy(actionRunning=true) }
        handles["action"]=controller.launchTask("action", TaskPolicy.IGNORE_WHILE_RUNNING, TaskFailure { task, error ->
            if(session!=sessionRevision)return@TaskFailure
            val failure=wanFailure(error);task.updateState { it.copy(actionRunning=false) };onFailure(failure.message.orEmpty())
            if(failure==WanFailure.LoginRequired){expireSession();emit(WanEffect.Login)}else emit(WanEffect.Notice(failure.message.orEmpty()))
        }, PageTask { task -> work(); if(session==sessionRevision){task.updateState { it.copy(actionRunning=false) }; emit(WanEffect.Saved)} })
    }
    /** 撤销独立排队，不被表单动作丢弃；会话切换取消执行与排队。 */
    fun undo(work: suspend () -> Unit) {
        val session=sessionRevision
        val key="undo:${++undoSequence}"
        handles[key]=controller.launchTask(key,TaskPolicy.PARALLEL,TaskFailure { _,error->
            if(session!=sessionRevision)return@TaskFailure
            val failure=wanFailure(error)
            if(failure==WanFailure.LoginRequired){expireSession();emit(WanEffect.Login)}else notice(failure.message.orEmpty())
        },PageTask {
            undoMutex.withLock {if(session==sessionRevision)work()}
        })
    }
    /** 显示可撤销的一次性提示。 */
    fun notice(text: String, undo: (suspend () -> Unit)? = null) = emit(WanEffect.Notice(text, undo))
    /** 界面完成展示或执行撤销后确认事件，重建取消展示不会误确认。 */
    fun acknowledgeEffect(id: Long) {pending.value=pending.value.filterNot { it.id==id }}
    private fun emit(effect: WanEffect) {
        if(effect!=WanEffect.Saved)pending.value=pending.value+PendingWanEffect(++effectSequence,effect)
        controller.launchTask("effect",TaskPolicy.PARALLEL,TaskFailure { _, _ -> },PageTask { it.emitEffect(effect) })
    }
    private fun updatePage(key: PageKey, reducer: (FeedState) -> FeedState) { controller.updateState { it.copy(pages=it.pages+(key to reducer(it.pages[key] ?: FeedState(next=key.feed.start)))) } }
    private fun failure(key: PageKey, revision: Long, append: Boolean) = TaskFailure<WanState,WanEffect> { task, error ->
        val failure=wanFailure(error); LogUtils.e("页面请求失败", key.feed.name, failure.message.orEmpty(),error.javaClass.simpleName,error.message.orEmpty())
        task.updateState { old -> val current=old.pages[key]; if(current?.revision != revision) old else old.copy(pages=old.pages+(key to current.copy(loading=false,appending=false,error=failure,retryAppend=append))) }
        if(failure==WanFailure.LoginRequired && state.value.pages[key]?.revision==revision) { expireSession();afterLogin={refresh(key)};emit(WanEffect.Login) }
    }
    /** 新会话不会继承旧账号的任务、收藏映射和服务端快照。 */
    private fun resetSessionState(cancelAction: Boolean = true) {
        sessionRevision++
        handles.filterKeys{cancelAction || it!="action"}.values.forEach {it.cancel()};handles.clear()
        afterLogin=null;externalCollections.clear();pending.value=emptyList();extrasStarted.clear();hotkeysStarted=false
        controller.updateState { old ->
            // 登录弹层可能覆盖当前列表，保留公开正文以免关闭弹层后只剩永久加载态。
            val publicPages=old.pages.filter { (key,page)->!key.feed.requiresLogin && !(page.loading && page.items.isEmpty()) }.mapValues {(_,page)->page.copy(started=false,loading=false,appending=false,error=null,retryAppend=false,cancelled=false)}
            WanState(pages=publicPages,banners=old.banners,top=old.top.map{article->article.copy(collect=false)},hotkeys=old.hotkeys,popular=old.popular.map{article->article.copy(collect=false)},session=sessionRevision)
        }
    }
    private fun expireSession() {resetSessionState();cookies.clear();storage.saveUser(User())}
    private fun favoriteLinks(key:PageKey,rows:List<JsonObject>):Map<String,Boolean> = if(key.feed==Feed.HISTORY || storage.user.value.id==0)emptyMap()else rows.filter{it.text("link").isNotBlank()}.associate{it.text("link") to (key.feed==Feed.COLLECTIONS || it.bool("collect"))}
    private fun replaceFavoriteLinks(before:Map<String,Boolean>,key:PageKey,rows:List<JsonObject>):Map<String,Boolean> = before+favoriteLinks(key,rows)
    private fun rowKey(row: JsonObject) = rowIdentity(row)
    override fun onCleared() { controller.close() }
}

/** 章节分段属于条目身份，不能因共享章节编号丢掉不同分组。 */
fun rowIdentity(row:JsonObject):String {
    row.text("section").takeIf{it.isNotBlank()}?.let{return it+":"+row.text("id")}
    val articleId=if(row.bool("collectionEntry"))row.int("originId",-1)else row.int("id")
    return if(articleId>0 && !row.bool("linkOnly"))"article:$articleId" else row.text("link").ifBlank{row.toString()}
}
