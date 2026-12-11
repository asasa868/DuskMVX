@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 设置保存后即时生效，自动时段由前台时钟按分钟重算。 */
@Composable
fun SettingsScreen(model: WanViewModel) {
    val value by model.storage.settings.collectAsStateWithLifecycle()
    val context=LocalContext.current
    var time by remember {mutableStateOf<String?>(null)}
    var cache by remember {mutableLongStateOf(0)}
    var revision by remember {mutableIntStateOf(0)}
    LaunchedEffect(revision){cache=withContext(Dispatchers.IO){context.cacheDir.walkTopDown().filter{it.isFile}.sumOf{it.length()}}}
    fun hour(minutes:Int)="%02d:%02d".format(minutes/60,minutes%60)
    LazyColumn(Modifier.fillMaxSize().testTag("settings-list"),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {Text("让阅读更像你",style=MaterialTheme.typography.headlineSmall);Text("每一项选择都会保存在这台设备上。",color=MaterialTheme.colorScheme.onSurfaceVariant)}
        item {Text("外观",style=MaterialTheme.typography.titleMedium)}
        item {Column {listOf("system" to "跟随系统","light" to "浅色","dark" to "深色","auto" to "自动时段").forEach{(mode,title)->Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){RadioButton(value.darkMode==mode,{model.storage.updateSettings{it.copy(darkMode=mode)}},Modifier.testTag(WanTestTags.SETTINGS+mode));Text(title)}}}}
        if(value.darkMode=="auto") item {Row {TextButton({time="start"},Modifier.testTag("night-start")){Text("夜间开始 "+hour(value.nightStart))};TextButton({time="end"},Modifier.testTag("night-end")){Text("夜间结束 "+hour(value.nightEnd))}}}
        item {SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){listOf("twilight" to "暮光紫","coral" to "晚霞珊瑚").forEachIndexed{index,(style,title)->SegmentedButton(value.style==style,{model.storage.updateSettings{it.copy(style=style)}},shape=SegmentedButtonDefaults.itemShape(index,2),modifier=Modifier.testTag(WanTestTags.SETTINGS+style)){Text(title)}}}}
        item {SettingSwitch("动态取色","Android 12 及以上使用壁纸配色",value.dynamic,"dynamic",android.os.Build.VERSION.SDK_INT>=31){enabled->model.storage.updateSettings{it.copy(dynamic=enabled)}}}
        item {HorizontalDivider();Text("阅读",style=MaterialTheme.typography.titleMedium)}
        item {SettingSwitch("无图模式","停止列表图片与轮播图片请求",value.noImages,"images"){enabled->model.storage.updateSettings{it.copy(noImages=enabled)}}}
        // 离线阅读开关同时写入设置与功能开关覆盖：关闭后阅读页回到纯网络模式，并停止读写正文缓存。
        item {SettingSwitch("离线阅读","断网时显示上次缓存的正文",model.offlineReadingEnabled(),"offline-reading"){enabled->model.storage.updateSettings{it.copy(offlineReading=enabled)};model.setOfflineReading(enabled)}}
        item {SettingSwitch("首页显示置顶","收起的置顶分组仍可随时展开",value.showTop,"top"){enabled->model.storage.updateSettings{it.copy(showTop=enabled)}}}
        item {Text("正文字号 "+value.textZoom+"%");Slider(value.textZoom.toFloat(),{zoom->model.storage.previewTextZoom(zoom.toInt())},onValueChangeFinished={model.storage.persistSettings()},valueRange=100f..145f,steps=8,modifier=Modifier.testTag(WanTestTags.SETTINGS+"zoom"))}
        item {MenuRow("清除缓存","当前占用 "+(cache/1024)+" KB",{model.action{withContext(Dispatchers.IO){check(cleanInternalCache(context)){ "缓存清理失败，请重试" }};revision++;model.notice("缓存已清除")}},Modifier.testTag(WanTestTags.SETTINGS+"cache"))}
        item {Text("暮光阅读 · DuskMVX 2.0.0\n接口：玩安卓开放接口\nCompose、AndroidX、Coil 等组件遵循各自开源许可。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
    time?.let {field->val minute=if(field=="start")value.nightStart else value.nightEnd;val picker=rememberTimePickerState(minute/60,minute%60,true)
        VibrantTimePickerDialog({time=null},confirmButton={TextButton({val next=picker.hour*60+picker.minute;model.storage.updateSettings{if(field=="start")it.copy(nightStart=next)else it.copy(nightEnd=next)};time=null}){Text("确定")}},dismissButton={TextButton({time=null}){Text("取消")}}){TimePicker(picker)}
    }
}

/** 设置行文本允许多行，开关保留最小触控区域。 */
@Composable
fun SettingSwitch(title:String, description:String, checked:Boolean, tag:String, enabled:Boolean=true, change:(Boolean)->Unit) {
    Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerLow) {Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Switch(checked,change,enabled=enabled,modifier=Modifier.testTag(WanTestTags.SETTINGS+tag))}}
}
