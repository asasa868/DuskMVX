@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.*
import java.time.format.DateTimeFormatter
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskBottomSheet
import com.lzq.dusk.ui.component.input.DuskTextField
import com.lzq.dusk.ui.component.input.DuskPasswordField
import com.lzq.dusk.ui.token.DuskDensity

/** 登录表单仅在内存持有口令，注册校验在发请求前完成。 */
@Composable
fun LoginSheet(model: WanViewModel, dismiss: ()->Unit) {
    var register by rememberSaveable {mutableStateOf(false)}
    var username by rememberSaveable {mutableStateOf("")}
    var password by remember {mutableStateOf("")}
    var repeated by remember {mutableStateOf("")}
    var error by remember {mutableStateOf("")}
    val state by model.state.collectAsStateWithLifecycle()
    DuskBottomSheet(onDismissRequest={model.dismissLogin();dismiss()}) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
            WanPageHeading(if(register)"让知识与你相伴" else "欢迎回到暮光","收藏、分享与待办，在你的账号中同步。")
            DuskTextField(username,{username=it;error=""},label="用户名",singleLine=true,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.USERNAME))
            DuskPasswordField(password,{password=it;error=""},label="密码",visibleContentDescription="隐藏密码",hiddenContentDescription="显示密码",modifier=Modifier.fillMaxWidth().testTag(WanTestTags.PASSWORD))
            if(register) DuskPasswordField(repeated,{repeated=it;error=""},label="确认密码",visibleContentDescription="隐藏确认密码",hiddenContentDescription="显示确认密码",modifier=Modifier.fillMaxWidth().testTag(WanTestTags.REPEATED))
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("form-error"))
            DuskButton(if(state.actionRunning)"正在连接…" else if(register)"注册" else "登录",{error=when {username.isBlank()||password.isBlank()->"请填写用户名和密码";register&&password!=repeated->"两次密码不一致";else->""};if(error.isBlank())model.login(username,password,if(register)repeated else null,onFailure={error=it}){password="";repeated="";dismiss()}},enabled=!state.actionRunning,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.SUBMIT))
            DuskButton(if(register)"已有账号，去登录" else "第一次来，注册账号",{register=!register;error=""},Modifier.fillMaxWidth().testTag("login-mode"),variant=DuskButtonVariant.TEXT)
        }
    }
}

/** 账号列表提供筛选和新增入口，查询条件成为独立页面身份。 */
@Composable
fun AccountFeedScreen(model: WanViewModel, destination: FeedDestination, navigator: WanNavigator, onActive: (PageKey)->Unit = {}) {
    val original=destination.key
    var status by rememberSaveable {mutableIntStateOf(-1)}
    var type by rememberSaveable {mutableIntStateOf(0)}
    var priority by rememberSaveable {mutableIntStateOf(0)}
    var order by rememberSaveable {mutableIntStateOf(4)}
    var read by rememberSaveable {mutableStateOf(false)}
    var mavenQuery by rememberSaveable {mutableStateOf(original.query)}
    var mavenSearch by rememberSaveable {mutableStateOf(original.query)}
    var form by remember {mutableStateOf(false)}
    var fab by remember {mutableStateOf(false)}
    val state by model.state.collectAsStateWithLifecycle()
    val user by model.storage.user.collectAsStateWithLifecycle()
    val canManage=user.id>0 && !state.loggingOut
    LaunchedEffect(state.session,user.id) {form=false;fab=false}
    val key=if(original.feed==Feed.TODOS) original.copy(status=status.takeIf{it>=0},type=type.takeIf{it>0},priority=priority.takeIf{it>0},order=order) else if(original.feed==Feed.UNREAD && read)PageKey(Feed.READ)else if(original.feed==Feed.MAVEN_SEARCH)original.copy(query=mavenSearch)else original
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if(original.feed==Feed.MAVEN_SEARCH) Column(Modifier.padding(horizontal=DuskDensity.page),verticalArrangement=Arrangement.spacedBy(8.dp)){DuskTextField(mavenQuery,{mavenQuery=it},label="分组或 group:artifact",modifier=Modifier.fillMaxWidth(),singleLine=true);DuskButton("查询",{if(mavenQuery.isNotBlank()){mavenSearch=mavenQuery.trim();model.refresh(original.copy(query=mavenSearch))}},variant=DuskButtonVariant.TEXT)}
            if(original.feed==Feed.TODOS) {
                // 固定图标槽宽度，避免选中切换时固有尺寸测量反复取消内容位移动画。
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal=DuskDensity.page)) {listOf(-1 to "全部",0 to "待完成",1 to "已完成").forEachIndexed{index,(value,label)->SegmentedButton(status==value,{status=value},shape=SegmentedButtonDefaults.itemShape(index,3),icon={Icon(Icons.Rounded.Check,null,Modifier.size(18.dp),tint=LocalContentColor.current.copy(alpha=if(status==value)1f else 0f))}){Text(label)}}}
                LazyRow(contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    item {FilterChip(type>0,{type=(type+1)%5},label={Text(if(type==0)"全部类型" else "类型 $type")})}
                    item {FilterChip(priority>0,{priority=(priority+1)%3},label={Text(if(priority==0)"全部优先级" else "优先级 $priority")})}
                    item {FilterChip(true,{order=order%4+1},label={Text(listOf("","完成时间倒序","完成时间正序","创建时间倒序","创建时间正序")[order])})}
                }
            }
            if(original.feed==Feed.UNREAD) PrimaryTabRow(if(read)1 else 0){Tab(!read,{read=false},text={Text("未读消息")});Tab(read,{read=true},text={Text("已读消息")})}
            if(original.feed in setOf(Feed.COINS,Feed.RANKING,Feed.SHARES)) Text("积分 "+state.coin.coinCount+" · 等级 "+state.coin.level+" · 排名 "+state.coin.rank,Modifier.padding(16.dp),style=MaterialTheme.typography.titleMedium)
            if(original.feed==Feed.HISTORY) TextButton({model.storage.clearHistory();model.refresh(key)},Modifier.align(androidx.compose.ui.Alignment.End)){Text("清空浏览记录")}
            FeedScreenV2(model,key,navigator,Modifier.weight(1f),cover=destination.cover,onScrolling={if(it)fab=false},onActive=onActive)
        }
        if(canManage && original.feed==Feed.TODOS) FloatingActionButtonMenu(fab,button={ToggleFloatingActionButton(fab,{fab=it},Modifier.testTag("todo-fab")){Icon(if(fab)Icons.Rounded.Close else Icons.Rounded.Add,"待办菜单")}},modifier=Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(bottom=16.dp)) {
            FloatingActionButtonMenuItem({fab=false;form=true},text={Text("新增待办")},icon={Icon(Icons.Rounded.Edit,null)},modifier=Modifier.testTag(WanTestTags.ADD))
            FloatingActionButtonMenuItem({fab=false;status=0},text={Text("查看待完成")},icon={Icon(Icons.Rounded.Checklist,null)})
        }else if(canManage && original.feed in setOf(Feed.COLLECTIONS,Feed.USER_TOOLS,Feed.SHARES)) FloatingActionButton({form=true},Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(20.dp).testTag(WanTestTags.ADD)){Icon(Icons.Rounded.Add,"新增")}
    }
    if(canManage && form) MutationSheet(model,original.feed,dismiss={form=false},saved={model.refresh(key)})
}

/** 可编辑条目共用滑动删除、显式操作和服务器撤销。 */
@Composable
fun ManagedEntry(model: WanViewModel, key: PageKey, row: FeedRow, navigator: WanNavigator, content: @Composable ()->Unit) {
    var editing by remember {mutableStateOf(false)}
    val user by model.storage.user.collectAsStateWithLifecycle()
    val manageable=key.feed in setOf(Feed.COLLECTIONS,Feed.USER_TOOLS,Feed.TODOS) || (key.feed==Feed.SHARES && key.id==user.id)
    if(!manageable) {content();return}
    val id = row.editId() ?: return content()
    fun remove() {
        if (key.feed == Feed.COLLECTIONS && row is Article) {
            model.favorite(row)
            return
        }
        model.action {
            val api = model.client.api
            when (row) {
                is Todo -> api.deleteTodo(id)
                is Friend -> api.deleteTool(id)
                is Article -> api.deleteShare(id)
                else -> return@action
            }.wanValue()
            model.refresh(key)
            model.notice("已删除", undo = {
                when (row) {
                    is Todo -> {
                        val date = row.dateStr.ifBlank { LocalDate.now().toString() }
                        val restored = api.addTodo(row.title, row.content, date, row.type, row.priority).wanValue()
                        currentCoroutineContext().ensureActive()
                        if (row.status == 1) api.doneTodo(restored.id, 1).wanValue()
                    }
                    is Friend -> api.addTool(row.name, row.link).wanValue()
                    is Article -> api.addShare(row.title, row.link).wanValue()
                }
                currentCoroutineContext().ensureActive()
                model.refresh(key)
            })
        }
    }
    // Material3 1.5 的 onDismiss 在滑到停靠位后触发；回弹期间重组可能重启回调，用 dismissing 保证一次滑动只删除一次。
    val scope=rememberCoroutineScope()
    var dismissing by remember {mutableStateOf(false)}
    val dismiss=rememberSwipeToDismissBoxState()
    SwipeToDismissBox(dismiss,modifier=Modifier.testTag("managed-"+id),backgroundContent={Surface(color=MaterialTheme.colorScheme.errorContainer,modifier=Modifier.fillMaxSize(),shape=MaterialTheme.shapes.large){Box(Modifier.padding(20.dp),contentAlignment=androidx.compose.ui.Alignment.CenterEnd){Icon(Icons.Rounded.Delete,"删除")}}},enableDismissFromStartToEnd=false,onDismiss={direction->
        if(direction==SwipeToDismissBoxValue.EndToStart && !dismissing) {
            dismissing=true
            remove()
            scope.launch { try { dismiss.reset() } finally { dismissing=false } }
        }
    }) {
        Column {
            content()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                if(row is Todo) TextButton({model.action{model.client.api.doneTodo(id,if(row.status==0)1 else 0).wanValue();model.refresh(key)}},Modifier.testTag(WanTestTags.DONE+id)){Text(if(row.status==0)"完成" else "恢复")}
                if(key.feed!=Feed.SHARES && (key.feed!=Feed.COLLECTIONS || row is Article && row.originId == -1)) TextButton({editing=true},Modifier.testTag(WanTestTags.EDIT+id)){Text("编辑")}
                TextButton(::remove,Modifier.testTag(WanTestTags.DELETE+id)){Text("删除")}
            }
        }
    }
    if(editing) MutationSheet(model,key.feed,row,{editing=false},{model.refresh(key)})
}

private fun FeedRow.editId(): Int? = when (this) {
    is Todo -> id
    is Article -> id
    is Friend -> id
    else -> null
}

/** 所有写操作由用户提交触发，表单失败保持输入可重试。 */
@Composable
fun MutationSheet(model: WanViewModel, feed: Feed, row: FeedRow? = null, dismiss: ()->Unit, saved: ()->Unit = {}) {
    val id = row?.editId() ?: 0
    val todo = row as? Todo
    val article = row as? Article
    val friend = row as? Friend
    var title by rememberSaveable { mutableStateOf(todo?.title ?: article?.title ?: friend?.name.orEmpty()) }
    var link by rememberSaveable { mutableStateOf(article?.link ?: friend?.link.orEmpty()) }
    var author by rememberSaveable { mutableStateOf(article?.author.orEmpty()) }
    var content by rememberSaveable { mutableStateOf(todo?.content.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(todo?.dateStr.orEmpty().ifBlank { LocalDate.now().toString() }) }
    var type by rememberSaveable { mutableIntStateOf(todo?.type ?: 1) }
    var priority by rememberSaveable { mutableIntStateOf(todo?.priority ?: 1) }
    var error by remember {mutableStateOf("")}
    var pickDate by remember {mutableStateOf(false)}
    val state by model.state.collectAsStateWithLifecycle()
    DuskBottomSheet(onDismissRequest=dismiss) {Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        Text((if(id>0)"编辑" else "新增")+when(feed){Feed.TODOS->"待办";Feed.USER_TOOLS->"收藏网站";Feed.COLLECTIONS->"收藏文章";else->"分享文章"},style=MaterialTheme.typography.headlineSmall)
        DuskTextField(title,{title=it;error=""},label=if(feed==Feed.USER_TOOLS)"名称" else "标题",singleLine=false,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.TITLE))
        if(feed==Feed.TODOS) {
            DuskTextField(content,{content=it;error=""},label="内容",singleLine=false,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.CONTENT))
            TextButton({pickDate=true},Modifier.testTag("todo-date")){Text("日期：$date")}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(true,{type=type%4+1},label={Text("类型 $type")},modifier=Modifier.heightIn(min=DuskDensity.touch));FilterChip(true,{priority=priority%2+1},label={Text("优先级 $priority")},modifier=Modifier.heightIn(min=DuskDensity.touch))}
        }else {
            DuskTextField(link,{link=it;error=""},label="网页链接",singleLine=true,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.LINK))
            if(feed==Feed.COLLECTIONS) DuskTextField(author,{author=it;error=""},label="作者",singleLine=false,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.AUTHOR))
        }
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("form-error"))
        DuskButton(if(state.actionRunning)"正在保存…" else "保存",{
            error=when{title.isBlank()->"请填写标题或名称";feed!=Feed.TODOS && !safeWebUrl(link)->"请填写有效的网页链接";else->""}
            if(error.isBlank())model.action(onFailure={error=it}) {
                when(feed) {
                    Feed.TODOS->if(id>0)model.client.api.updateTodo(id,title,content,date,todo?.status ?: 0,type,priority)else model.client.api.addTodo(title,content,date,type,priority)
                    Feed.USER_TOOLS->if(id>0)model.client.api.updateTool(id,title,link)else model.client.api.addTool(title,link)
                    Feed.COLLECTIONS->if(id>0)model.client.api.updateCollection(id,title,author,link)else model.client.api.addCollection(title,author,link)
                    else->model.client.api.addShare(title,link)
                }.wanValue()
                saved();dismiss();model.notice("已保存")
            }
        },enabled=!state.actionRunning,modifier=Modifier.fillMaxWidth().testTag(WanTestTags.SUBMIT))
    }}
    if(pickDate) {val picker=rememberDatePickerState(initialSelectedDateMillis=LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());DatePickerDialog({pickDate=false},confirmButton={TextButton({picker.selectedDateMillis?.let{date=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()};pickDate=false}){Text("确定")}},dismissButton={TextButton({pickDate=false}){Text("取消")}}){DatePicker(picker)}}
}

/** 积分、消息、待办等结构化数据不会被误当成文章导航。 */
@Composable
fun AccountRow(model: WanViewModel, key: PageKey, row: FeedRow, navigator: WanNavigator, modifier: Modifier = Modifier) {
    when (row) {
        is Todo -> Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(DuskDensity.panel), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(plainText(row.title), style = MaterialTheme.typography.titleMedium)
                Text(plainText(row.content))
                Text(row.dateStr + " · 类型 " + row.type + " · 优先级 " + row.priority, style = MaterialTheme.typography.labelMedium)
            }
        }
        is CoinInfo -> MenuRow(row.username.orEmpty(), "积分 " + row.coinCount + " · 排名 " + row.rank.orEmpty(), {
            navigator.feed(FeedDestination(PageKey(Feed.SHARES, id = row.userId), row.username.orEmpty()))
        }, modifier)
        is CoinRecord -> MenuRow(row.reason.orEmpty(), row.desc.orEmpty() + " · " + row.coinCount, {}, modifier)
        is Message -> Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(DuskDensity.panel), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(plainText(row.title.orEmpty()), style = MaterialTheme.typography.titleMedium)
                Text(plainText(row.content.orEmpty()))
                Text(row.niceDate.orEmpty(), style = MaterialTheme.typography.labelSmall)
            }
        }
        is Friend if key.feed == Feed.USER_TOOLS -> MenuRow(row.name, row.link, {
            navigator.article(ReaderDestination(row.readerArticle()))
        }, modifier)
        else -> CatalogRow(model, key, row, navigator, modifier)
    }
}
