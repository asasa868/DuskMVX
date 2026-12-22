/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:09
 * @version 2.7.0
 * @description: 晨读模板与整页替换入口
 *
 * 每个路由都有独立页面槽，切换身份后重新打开对应的私有数据分区。
 */
package com.example.dusk.starter

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lzq.dusk.ui.component.button.DuskButton
import com.example.duskmvx.wanandroid.ui.modules.account.*
import com.example.duskmvx.wanandroid.ui.modules.favorite.*
import com.example.duskmvx.wanandroid.ui.modules.history.*
import com.example.duskmvx.wanandroid.ui.modules.message.*
import com.example.duskmvx.wanandroid.ui.modules.search.*
import com.example.duskmvx.wanandroid.ui.modules.settings.*
import com.example.duskmvx.wanandroid.ui.modules.store.*
import com.lzq.dusk.ui.theme.DuskTheme
import com.lzq.dusk.ui.token.DuskSpacing

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Starter(application as StarterApplication) }
    }
}

internal enum class Page { ACCOUNT, BOOKS, ARTICLE, FAVORITES, HISTORY, SEARCH, MESSAGES, SETTINGS, ABOUT, AGREEMENT, FEEDBACK }
internal typealias Replacement = @Composable ((Page) -> Unit) -> Unit

private val books = listOf(Record("river", "河畔清晨"), Record("mountain", "山间小路"))
private val accountLabels = AccountLabels(
    "晨读 · 演示账号", "账号", "密码", "显示密码", "隐藏密码", "登录", "注册并登录", "验证码", "获取验证码",
    "演示验证码为 270000，仅限本次使用", "使用系统保存的密码", "游客阅读", "切换至", "退出当前账号", "操作失败，请检查账号或凭据",
)

@Composable
private fun Link(text: String, click: () -> Unit) {
    DuskButton(text, click, Modifier.fillMaxWidth().heightIn(min = 48.dp))
}

// region snippet:starter.routes
@Composable
internal fun Starter(app: StarterApplication, replacements: Map<Page, Replacement> = emptyMap()) {
    val sessions by app.accounts.sessions.collectAsState()
    val settings by app.settings.items.collectAsState()
    val receive = settings.first { it.id == "push" }.checked
    LaunchedEffect(receive) {
        if (receive) app.inbox.collectFrom(StarterPush())
    }
    DuskTheme(darkTheme = settings.first { it.id == "dark" }.checked) {
        Surface(Modifier.fillMaxSize()) {
            key(sessions.current?.id) {
                Reader(app, sessions.current, replacements)
            }
        }
    }
}
// endregion snippet:starter.routes

@Composable
private fun Reader(app: StarterApplication, user: Account?, replacements: Map<Page, Replacement>) {
    var page by remember { mutableStateOf(if (user == null) Page.ACCOUNT else Page.BOOKS) }
    var book by remember { mutableStateOf(books.first()) }
    val navigate: (Page) -> Unit = { page = it }
    val parent = when (page) {
        Page.BOOKS -> null
        Page.ACCOUNT -> if (user == null) null else Page.BOOKS
        Page.ABOUT, Page.AGREEMENT, Page.FEEDBACK -> Page.SETTINGS
        else -> Page.BOOKS
    }
    BackHandler(parent != null) { parent?.let(navigate) }
    Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = DuskSpacing.md)) {
        if (parent != null) TextButton(onClick = { navigate(parent) }) { Text("返回") }
        val alternate = replacements[page]
        if (alternate != null) {
            alternate(navigate)
        } else if (page == Page.ACCOUNT || user == null) {
            AccountPage(app.accounts, accountLabels) { navigate(Page.BOOKS) }
        } else {
            val library by produceState<Library?>(null, user.id) { value = openLibrary(app, user.id) }
            val data = library
            if (data == null) Text("正在打开书房") else {
                val open: (Record) -> Unit = {
                    data.history.visit(it)
                    book = it
                    navigate(Page.ARTICLE)
                }
                when (page) {
                    Page.BOOKS -> Column(Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(DuskSpacing.sm)) {
                        Text(user.name + "的书房", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                        books.forEach { item -> Link(item.title) { open(item) } }
                        Link("搜索") { navigate(Page.SEARCH) }
                        Link("收藏夹") { navigate(Page.FAVORITES) }
                        Link("浏览历史") { navigate(Page.HISTORY) }
                        Link("消息中心") { navigate(Page.MESSAGES) }
                        Link("设置") { navigate(Page.SETTINGS) }
                        Link("账号管理") { navigate(Page.ACCOUNT) }
                    }
                    Page.ARTICLE -> Article(book, data.favorites)
                    Page.FAVORITES -> FavoritesPage(data.favorites, "收藏夹", "暂无收藏", "移除", onOpen = open)
                    Page.HISTORY -> HistoryPage(data.history, "浏览历史", "暂无历史", "清空历史", onOpen = open)
                    Page.SEARCH -> SearchPage(data.search, SearchLabels("搜索", "关键词", "查找", "最近搜索",
                        "清空记录", "没有找到文章", "搜索失败，请重试", "正在查找"), onOpen = open)
                    Page.MESSAGES -> MessagePage(app.inbox, MessageLabels("消息中心", "暂无消息", "已读", "未读",
                        "标记为已读", "标记为未读", "全部已读"))
                    Page.SETTINGS -> SettingsPage(app.settings, "设置") {
                        Link("关于") { navigate(Page.ABOUT) }
                        Link("使用协议") { navigate(Page.AGREEMENT) }
                        Link("反馈") { navigate(Page.FEEDBACK) }
                    }
                    Page.ABOUT -> AboutPage("关于", "晨读", "1.0", "在设备上阅读两篇短文，体验收藏、历史和搜索。")
                    Page.AGREEMENT -> AgreementPage("使用协议", "账号仅供本次演示。收藏与历史保存在本机，请勿输入真实密码。")
                    Page.FEEDBACK -> FeedbackPage(app.feedback, "反馈", "想法仅保存至本次运行", "提交", "已保存到本机内存", "提交失败")
                    Page.ACCOUNT -> Unit
                }
            }
        }
    }
}

private class Library(val favorites: Favorites, val history: History, val search: Search)

// region snippet:starter.store
private suspend fun openLibrary(app: StarterApplication, id: String) = Library(
    Favorites(preferenceRecords(app, "favorites/$id")),
    History(preferenceRecords(app, "history/$id")),
    Search(preferenceRecords(app, "search/$id"), LocalSearch(books)),
)
// endregion snippet:starter.store

@Composable
private fun Article(book: Record, favorites: Favorites) {
    val items by favorites.items.collectAsState()
    val saved = items.any { it.id == book.id }
    Link(if (saved) "取消收藏" else "加入收藏") {
        if (saved) favorites.remove(book.id) else favorites.add(book)
    }
    val paragraph = if (book == books.first()) "晨光从柳叶间落下，水面泛起细小的波纹。" else "沿着青石小路向上，风中有松针的气息。"
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context -> WebView(context).apply {
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            contentDescription = book.title
            loadDataWithBaseURL(null, """
                <!doctype html><html lang="zh"><meta name="viewport" content="width=device-width">
                <article><h1>${book.title}</h1><p>$paragraph</p></article></html>
            """.trimIndent(), "text/html", "UTF-8", null)
        } },
        onRelease = { it.destroy() },
    )
}
