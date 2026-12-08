@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.example.duskmvx.wanandroid.usage

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTheme
import com.lzq.dawn.util.notification.NotificationUtils
import kotlinx.coroutines.*

/** 能力域与执行结果采用同一组合主题，离页取消任务并撤回演示通知。 */
class UsageActivity : ComponentActivity() {
    private var selected by mutableStateOf<String?>(null)
    private val jobs=mutableMapOf<String,Job>()
    private val results=mutableStateMapOf<String,String>()
    private val expanded=mutableStateMapOf<String,Boolean>()
    private var endpoint by mutableStateOf("")
    var lastResult:String=""
        private set
    private var permissionAction:(()->Unit)?=null
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val storage=WanStorage(getSharedPreferences("reader-settings",MODE_PRIVATE))
        setContent {
            val settings by storage.settings.collectAsStateWithLifecycle()
            WanTheme(settings) {
                BackHandler {if(selected==null)finish()else showGroups()}
                Scaffold(topBar={TopAppBar(title={Text(selected?.let{id->UsageCatalog.groups.first{it.id==id}.title}?:"Dawn API 用法")},navigationIcon={TextButton({if(selected==null)finish()else showGroups()}){Text("返回")}})}) {padding->
                    val group=UsageCatalog.groups.firstOrNull{it.id==selected}
                    if(group==null) LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("usage-groups"),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        item {Text("让每个能力，都可以亲手验证",style=MaterialTheme.typography.headlineSmall)}
                        items(UsageCatalog.groups,key={it.id}) {entry->Card(onClick={showGroup(entry.id)},modifier=Modifier.fillMaxWidth().semantics{contentDescription="域:"+entry.id},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow)){Column(Modifier.padding(20.dp)){Text(entry.title,style=MaterialTheme.typography.titleMedium);Text(entry.items.size.toString()+" 个可执行条目",style=MaterialTheme.typography.bodyMedium)}}}
                    }else LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding().testTag("usage-items"),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        stickyHeader {Surface(color=MaterialTheme.colorScheme.surfaceContainer){Text(group.title,Modifier.fillMaxWidth().padding(12.dp),style=MaterialTheme.typography.titleLarge)}}
                        if(group.id in setOf("sse","websocket"))item {OutlinedTextField(endpoint,{endpoint=it},label={Text("自备服务地址，仅流式网络演示使用")},singleLine=true,modifier=Modifier.fillMaxWidth())}
                        items(group.items,key={it.id}) {item->
                            Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                    Text(item.title,style=MaterialTheme.typography.titleMedium);Text(item.description,style=MaterialTheme.typography.bodyMedium)
                                    FilledTonalButton({execute(item)},enabled=results[item.id]!="运行中",modifier=Modifier.semantics{contentDescription="执行:"+item.id}){Text("运行")}
                                    TextButton({expanded[item.id]=expanded[item.id]!=true},Modifier.semantics{contentDescription="代码:"+item.id}){Text(if(expanded[item.id]==true)"收起调用代码" else "查看调用代码")}
                                    AnimatedVisibility(expanded[item.id]==true) {Surface(color=MaterialTheme.colorScheme.surfaceContainerHighest,shape=MaterialTheme.shapes.medium){SelectionContainer {Text("// "+item.description+"\n"+item.code,Modifier.fillMaxWidth().padding(12.dp).semantics{contentDescription="片段:"+item.id},fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall)}}}
                                    SelectionContainer {Text(results[item.id]?:"尚未执行",Modifier.semantics{contentDescription="结果:"+item.id},color=if(results[item.id]?.startsWith("失败：")==true)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodyMedium)}
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    fun showGroups(){cancelJobs();selected=null}
    fun showGroup(id:String){cancelJobs();selected=id;expanded.clear()}
    private fun execute(item:UsageItem) {
        fun run(){if(jobs[item.id]?.isActive==true)return;results[item.id]="运行中";jobs[item.id]=lifecycleScope.launch {
            val value=try {withTimeout(8000){item.action(UsageContext(this@UsageActivity,endpoint))}}
                catch(cancelled:CancellationException){if(cancelled is TimeoutCancellationException)"失败：操作超时，可以重试"else throw cancelled}
                catch(error:Exception){"失败："+(error.message?:error.javaClass.simpleName)}
            results[item.id]=value;lastResult=item.id+":"+value
        }}
        if(item.notificationPermission && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            permissionAction={if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)run()else {val value="需要外部条件：通知权限被拒绝，可重新执行申请";results[item.id]=value;lastResult=item.id+":"+value}}
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),70)
        }else run()
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==70){permissionAction?.invoke();permissionAction=null}}
    private fun cancelJobs(){jobs.values.forEach{it.cancel()};jobs.clear()}
    override fun onDestroy(){cancelJobs();NotificationUtils.cancel(7040);super.onDestroy()}
}
