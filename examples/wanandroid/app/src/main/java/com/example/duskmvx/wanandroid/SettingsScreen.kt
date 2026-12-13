@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.example.duskmvx.wanandroid

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.duskmvx.wanandroid.core.*
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.example.duskmvx.wanandroid.data.WanDemoLocalData
import com.lzq.dusk.Dusk
import com.lzq.dusk.auth.model.DuskAuthResult
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import com.lzq.dusk.compose.media.DuskPhotoPicker
import com.lzq.dusk.core.share.DuskShare
import com.lzq.dusk.debug.DuskDebug
import com.lzq.dusk.media.image.DuskImageCompressOptions
import com.lzq.dusk.media.image.DuskImages
import com.lzq.dusk.telemetry.compose.duskExposure
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 设置保存后即时生效，自动时段由前台时钟按分钟重算。 */
@Composable
fun SettingsScreen(
    model: WanViewModel,
    onOpenHelp: () -> Unit = {},
    onOpenExternal: () -> Unit = {},
    onOpenDebugPanel: () -> Unit = {},
) {
    val value by model.storage.settings.collectAsStateWithLifecycle()
    val context=LocalContext.current
    var time by remember {mutableStateOf<String?>(null)}
    var cache by remember {mutableLongStateOf(0)}
    var revision by remember {mutableIntStateOf(0)}
    var authText by remember { mutableStateOf("未开始") }
    var biometric by remember { mutableStateOf("") }
    var picked by remember { mutableIntStateOf(-1) }
    val locales by Dusk.appLocales.collectAsStateWithLifecycle()
    val consent by Dusk.telemetry().consent.collectAsStateWithLifecycle()
    val telemetryEvents by TelemetryDemo.events.collectAsStateWithLifecycle()
    val pushMessages by PushDemo.messages.collectAsStateWithLifecycle()
    val pushClicks by PushDemo.clicks.collectAsStateWithLifecycle()
    var pushStatus by remember { mutableStateOf("未注册") }
    var imageResult by remember { mutableStateOf("未开始") }
    val scope = rememberCoroutineScope()
    val app = remember { context.applicationContext as WanApplication }
    var sessionCount by remember { mutableIntStateOf(SessionDemo.count(app.cookies)) }
    var roomRows by remember { mutableIntStateOf(0) }
    var shareStatus by remember { mutableStateOf("未开始") }
    val pickSingle = DuskPhotoPicker.rememberLauncher(maxItems = 1) { picked = it.size }
    val pickMultiple = DuskPhotoPicker.rememberLauncher(maxItems = 3) { picked = it.size }
    LaunchedEffect(Unit) { biometric = Dusk.biometric().canAuthenticate().name }
    LaunchedEffect(Unit) { sessionCount = SessionDemo.count(app.cookies); roomRows = withContext(Dispatchers.IO) { app.demoDatabase.readingNotes().count() } }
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
        item {HorizontalDivider();Text("平台能力示例",style=MaterialTheme.typography.titleMedium);Text("导航、认证、选图、图片与逐应用语言均来自 DuskMVX 2.4.0。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        // 埋点默认 DEFERRED 且同意关闭：开关打开后事件与曝光才真正进入 Sink。
        item {Box(Modifier.duskExposure("settings.telemetry")){SettingSwitch("埋点同意","同意前不发送事件与掉帧数据",consent,"telemetry-consent"){Dusk.telemetry().setConsent(it)}}}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({Dusk.telemetry().track("demo.settings.tap",mapOf("source" to "settings"))},Modifier.testTag(WanTestTags.SETTINGS+"telemetry-send")){Text("发送测试埋点")};Text("事件 "+telemetryEvents.size,Modifier.testTag(WanTestTags.SETTINGS+"telemetry-count"),style=MaterialTheme.typography.bodyMedium)}}
        item {Text(if(telemetryEvents.isEmpty())"最近事件：无" else "最近事件："+telemetryEvents.takeLast(3).joinToString{it.name},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({
            scope.launch {
                imageResult = runCatching {
                    withContext(Dispatchers.IO) {
                        val source = WanImageDemo.createDemoImage(context)
                        val output = DuskImages.compress(context, Uri.fromFile(source), DuskImageCompressOptions(maxDimension = 200))
                        val compressed = File(requireNotNull(output.path))
                        "压缩完成 " + source.length() / 1024 + "KB -> " + compressed.length() / 1024 + "KB"
                    }
                }.getOrElse { "压缩失败：" + it.message }
            }
        },Modifier.testTag(WanTestTags.SETTINGS+"image-compress")){Text("图片压缩示例")};TextButton({
            scope.launch {
                imageResult = runCatching {
                    withContext(Dispatchers.IO) {
                        WanImageDemo.formatExif(DuskImages.readExif(context, Uri.fromFile(WanImageDemo.createDemoImage(context))))
                    }
                }.getOrElse { "EXIF 读取失败：" + it.message }
            }
        },Modifier.testTag(WanTestTags.SETTINGS+"image-exif")){Text("读取 EXIF")};Text(imageResult,Modifier.testTag(WanTestTags.SETTINGS+"image-compress-result"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
        item {HorizontalDivider();Text("2.4 运行时能力",style=MaterialTheme.typography.titleMedium);Text("加密会话、本地数据面板、通用文件分享与图片 EXIF 均来自 DuskMVX 2.4.0。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({SessionDemo.seed(app.cookies);sessionCount=SessionDemo.count(app.cookies)},Modifier.testTag(WanTestTags.SETTINGS+"session-seed")){Text("写入示例 Cookie")};TextButton({SessionDemo.clear(app.cookies);sessionCount=0},Modifier.testTag(WanTestTags.SETTINGS+"session-clear")){Text("清空会话")};Text("会话 "+sessionCount+" 条",Modifier.testTag(WanTestTags.SETTINGS+"session-count"),style=MaterialTheme.typography.bodyMedium)}}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({scope.launch{roomRows=withContext(Dispatchers.IO){WanDemoLocalData.append(app.demoDatabase)}}},Modifier.testTag(WanTestTags.SETTINGS+"room-append")){Text("写入示例行")};Text("本地数据：wanandroid / "+roomRows+" 行",Modifier.testTag(WanTestTags.SETTINGS+"room-count"),style=MaterialTheme.typography.bodyMedium)}}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({shareStatus=runCatching{val directory=DuskShare.cacheDirectory(context).apply{mkdirs()};val file=File(directory,"dusk-share-demo.txt").apply{writeText("暮光阅读 2.4 分享示例")};context.startActivity(DuskShare.intent(context,listOf(file),"text/plain","分享暮光示例"));"已打开分享面板"}.getOrElse{"分享失败："+it.message}},Modifier.testTag(WanTestTags.SETTINGS+"share-file")){Text("分享示例文件")};Text(shareStatus,Modifier.testTag(WanTestTags.SETTINGS+"share-state"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
        item {HorizontalDivider();Text("推送演示",style=MaterialTheme.typography.titleMedium);Text("厂商无关通道：注册后发透传消息，点击 dusk://article/3 直达文章页。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({pushStatus=runCatching{PushDemo.register()}.fold({"已注册"},{"不可用"})},Modifier.testTag(WanTestTags.SETTINGS+"push-register")){Text("注册通道")};TextButton({pushStatus=runCatching{PushDemo.unregister()}.fold({"已注销"},{"不可用"})},Modifier.testTag(WanTestTags.SETTINGS+"push-unregister")){Text("注销")};Text(pushStatus,Modifier.testTag(WanTestTags.SETTINGS+"push-state"),style=MaterialTheme.typography.bodyMedium)}}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){TextButton({PushDemo.sendMessage()},Modifier.testTag(WanTestTags.SETTINGS+"push-send")){Text("发透传消息")};TextButton({PushDemo.sendClick(3)},Modifier.testTag(WanTestTags.SETTINGS+"push-click")){Text("模拟点击")};Text("消息 "+pushMessages.size+" / 点击 "+pushClicks.size,Modifier.testTag(WanTestTags.SETTINGS+"push-events"),style=MaterialTheme.typography.bodyMedium)}}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){TextButton({Dusk.setAppLocales(listOf("zh-CN"))},Modifier.testTag("locale-zh")){Text("中文")};TextButton({Dusk.setAppLocales(listOf("en"))},Modifier.testTag("locale-en")){Text("English")};TextButton({Dusk.setAppLocales(listOf("ar"))},Modifier.testTag("locale-ar")){Text("العربية")};Text(locales.joinToString(","),Modifier.testTag("locale-state"))}}
        item {Text(stringResource(R.string.dusk_demo_locale_sample),Modifier.testTag("locale-sample"),style=MaterialTheme.typography.bodyLarge)}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){TextButton({scope.launch{authText=Dusk.auth().signIn(DuskSignInRequest(kind=DuskCredentialKind.PASSKEY,requestJson="{}")).label()}},Modifier.testTag("auth-signin")){Text("无密登录")};Text(authText,Modifier.testTag("auth-result"),style=MaterialTheme.typography.bodyMedium)}}
        item {Text("生物识别：" + biometric,Modifier.testTag("biometric-state"),style=MaterialTheme.typography.bodyMedium)}
        item {Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){TextButton({pickSingle.launch()},Modifier.testTag("pick-single")){Text("选择图片")};TextButton({pickMultiple.launch()},Modifier.testTag("pick-multi")){Text("选择多张")};Text("已选 " + picked,Modifier.testTag("pick-result"),style=MaterialTheme.typography.bodyMedium)}}
        if (DuskDebug.enabled) item {MenuRow("调试面板","抓包、插件、依赖与开关覆盖",onOpenDebugPanel,Modifier.testTag(WanTestTags.SETTINGS+"debug-panel"))}
        if (WanLinks.helpUrl != null) item {MenuRow("帮助与反馈","H5 容器页，可回跳原生文章",onOpenHelp,Modifier.testTag("open-help"))}
        if (BuildConfig.DEBUG) item {MenuRow("打开站外页面","验证 H5 白名单拒绝域外地址",onOpenExternal,Modifier.testTag("open-external"))}
        item {Text("暮光阅读 · DuskMVX 2.4.0\n接口：玩安卓开放接口\nCompose、AndroidX、Coil 等组件遵循各自开源许可。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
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

/** 登录结果转为可读文案，模拟器没有凭据提供方时也能平稳展示。 */
private fun DuskAuthResult.label(): String = when (this) {
    is DuskAuthResult.Success -> "已取得凭据：" + credential.type
    DuskAuthResult.Canceled -> "已取消"
    DuskAuthResult.NoCredential -> "无可用凭据"
    DuskAuthResult.Unavailable -> "系统不支持或无凭据提供方"
    is DuskAuthResult.Failed -> "失败：" + reason.name
}