package com.example.duskmvx.wanandroid.usage

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import com.example.duskmvx.wanandroid.core.*
import com.lzq.dawn.*
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import com.lzq.dawn.util.app.*
import com.lzq.dawn.util.clipboard.ClipboardUtils
import com.lzq.dawn.util.components.acivity.ActivityUtils
import com.lzq.dawn.util.components.intent.IntentUtils
import com.lzq.dawn.util.components.service.ServiceUtils
import com.lzq.dawn.util.components.uri.UriUtils
import com.lzq.dawn.util.convert.ConvertUtils
import com.lzq.dawn.util.device.*
import com.lzq.dawn.util.encode.EncodeUtils
import com.lzq.dawn.util.encrypt.EncryptUtils
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.execution.shell.ShellUtils
import com.lzq.dawn.util.execution.thread.ThreadUtils
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.gson.GsonUtils
import com.lzq.dawn.util.image.ImageUtils
import com.lzq.dawn.util.log.LogUtils
import com.lzq.dawn.util.metaData.MetaDataUtils
import com.lzq.dawn.util.network.*
import com.lzq.dawn.util.notification.NotificationUtils
import com.lzq.dawn.util.reflect.ReflectUtils
import com.lzq.dawn.util.regex.RegexUtils
import com.lzq.dawn.util.resource.ResourceUtils
import com.lzq.dawn.util.size.SizeUtils
import com.lzq.dawn.util.string.StringUtils
import com.lzq.dawn.util.throwable.ThrowableUtils
import com.lzq.dawn.util.time.TimeUtils
import com.lzq.dawn.util.toast.ToastUtils
import com.lzq.dawn.util.view.SystemBarInsets
import com.lzq.dawn.util.zip.ZipUtils
import java.io.File
import java.util.ServiceLoader
import kotlinx.coroutines.*

data class UsageContext(
    val activity: Activity,
    val endpoint: String,
    val requestLocalNetworkPermission: suspend () -> String = { "需要外部条件：未绑定局域网权限请求器" },
)
data class UsageItem(val id: String, val title: String, val description: String, val code: String,
    val notificationPermission: Boolean = false, val action: suspend (UsageContext) -> String)
data class UsageGroup(val id: String, val title: String, val items: List<UsageItem>)

/** 每条记录包含真实公开调用；同一目录模型供界面与逐条设备验收使用。 */
object UsageCatalog {
    private fun item(id: String, title: String, description: String, code: String, permission: Boolean = false,
        action: suspend (UsageContext) -> Any?) = UsageItem(id, title, description, code, permission) { "通过：" + action(it).toString() }

    val groups = listOf(
        UsageGroup("init", "初始化与插件配置", listOf(
            item("init.snapshot", "读取初始化结果", "读取应用已安装的核心与日志配置。", "DuskMVX.snapshot()") { DuskMVX.snapshot() },
            item("init.repeat", "同配置重复初始化", "相同应用及配置再次调用，查看幂等结果。", "DuskMVX.initialize(activity.application, configuration)") {
                val configuration = requireNotNull(DuskMVX.snapshot().committedConfiguration)
                DuskMVX.initialize(it.activity.application, configuration)
            },
            item("init.ksp", "发现模块服务", "通过公开同坐标处理器生成的服务资源发现模块。", "ServiceLoader.load(BaseApplicationLifecycle::class.java).toList()") {
                ServiceLoader.load(BaseApplicationLifecycle::class.java).toList().map { it.javaClass.name }.also { names ->
                    check(names.any { it.endsWith("UsageLifecycle") }) { "模块服务未被发现" }
                }
            }
        )),
        UsageGroup("log", "日志", listOf(
            item("log.info", "输出日志", "调用公开日志；调试包输出，压缩包根据插件配置关闭。", "LogUtils.i(\"用法演示\")") { LogUtils.i("用法演示"); "日志调用完成" },
            item("log.format", "异常格式", "只格式化受控异常，不使应用崩溃。", "ThrowableUtils.getFullStackTrace(IllegalStateException(\"演示\"))") { ThrowableUtils.getFullStackTrace(IllegalStateException("演示")) }
        )),
        UsageGroup("network", "网络与响应信封", listOf(
            item("network.home", "读取首页", "通过网络封装将业务信封映射成文章分页。", "WanRepository(WanService().getApiService()).page(Channel.HOME, 0, null)") { withContext(Dispatchers.IO) { WanRepository().page(Channel.HOME, 0, null).let { "文章 ${it.items.size} 篇，下一页 ${it.nextPage}" } } },
            item("network.status", "读取连接状态", "网络已连接不代表互联网或业务接口可达。", "NetworkUtils.isConnected") { NetworkUtils.isConnected }
        )),
        UsageGroup("sse", "服务器事件流", listOf(
            item("sse.connect", "连接事件流", "内置回环事件流：观察连接状态并读取两条事件；填写外部地址时改连你的服务端。", "SseClient.withClient(SseConfig(url, maxRetry = 0), client, callback).connect().collect { event -> /* 展示事件 */ }") { sseConnect(it) },
            item("sse.reconnect", "断线续传", "内置服务端首帧后中断连接，客户端带 Last-Event-ID 重连并收到续传事件。", "SseClient.withClient(SseConfig(url, maxRetry = 2, retryDelayMillis = 300), client, callback).connect()") { sseReconnect(it) },
            item("sse.error", "错误响应分支", "服务端返回 503 与非事件流媒体类型时以异常结束，不当作普通事件。", "runCatching { SseClient.withClient(SseConfig(url, maxRetry = 0), client).connect().collect { } }") { sseError(it) }
        )),
        UsageGroup("websocket", "双向消息", listOf(
            item("websocket.connect", "连接并收发消息", "内置回环回声服务：发送文本并读取文本与二进制回声；填写外部地址时改连你的服务端。", "WebSocketClient.withClient(url, client, config, strategy).sendMessage(\"暮光阅读\")") { webSocketConnect(it) },
            item("websocket.reconnect", "握手失败后重连", "内置服务端首次握手返回 503，客户端按重试配置重连成功后完成回声。", "WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(retryInterval = 300, maxRetries = 1))") { webSocketReconnect(it) },
            item("websocket.server_close", "服务端主动关闭", "回声后服务端发送关闭帧，客户端收到关闭码与原因。", "strategy.handleClosing(webSocket, code, reason)") { webSocketServerClose(it) },
            item("websocket.error", "协议错误分支", "服务端发送掩码帧触发协议错误，客户端进入失败回调且不重连。", "strategy.handleFailure(webSocket, t, response)") { webSocketError(it) }
        )),
        UsageGroup("page", "页面状态与任务", listOf(
            item("page.latest", "最新任务获胜", "连续两次提交同键任务，只保留最后结果。", "controller.launchTask(\"demo\", TaskPolicy.LATEST, failure, task)") { policyDemo(com.lzq.dawn.page.TaskPolicy.LATEST) },
            item("page.ignore", "运行中忽略重复", "运行中连续点击仅接受一次请求。", "controller.launchTask(\"demo\", TaskPolicy.IGNORE_WHILE_RUNNING, failure, task)") { policyDemo(com.lzq.dawn.page.TaskPolicy.IGNORE_WHILE_RUNNING) },
            item("page.parallel", "同键并行任务", "两次提交分别执行，显示完成数量。", "controller.launchTask(\"demo\", TaskPolicy.PARALLEL, failure, task)") { policyDemo(com.lzq.dawn.page.TaskPolicy.PARALLEL) },
            item("page.effect", "一次性效果", "当前收集者收到一次效果，晚到的收集者不重放。", "task.emitEffect(\"已完成\")") { effectDemo() },
            item("page.list.indexed", "页码分页列表", "页码模式下演练首载去重、追加失败不跳页重试与最新刷新覆盖。", "PageListController.indexed(scope, startPage = 0, itemKey = { it }) { page -> PageResult(items, nextPage) }") { pageListIndexedDemo() },
            item("page.list.cursor", "游标分页列表", "游标模式下演练空初始游标首载、翻页推进及空下页游标终止。", "PageListController.cursor<String, String>(scope) { cursor -> PageResult(items, nextCursor) }") { pageListCursorDemo() }
        )),
        UsageGroup("architecture", "既有双向与单向模型", listOf(
            item("architecture.mvvm", "双向模型回调", "公开模型基类收集数据流并回调结果。", "model.launchCallBackFlow(flowOf(7), OnSuccess { value -> /* 展示结果 */ })") { mvvmDemo() },
            item("architecture.mvi", "单向意图输出", "公开模型接收意图，输出加载、结果和成功状态。", "model.inputIntent(DemoIntent())") { mviDemo() }
        )),
        UsageGroup("compose", "组合界面渐进接入", listOf(
            item("compose.state", "状态源共享", "通过公开页面状态源更新状态；阅读首页可以切换两种界面。", "PageController<Int, String>(0, scope).updateState { it + 1 }") { stateDemo() }
        )),
        UsageGroup("database", "数据库", listOf(
            item("database.roundtrip", "内存数据库读写", "公开数据库门面注册内存库，写入读回后关闭。", """DawnRoom.register<UsageDatabase> { name = "usage"; inMemory = true }; DawnRoom.get<UsageDatabase>("usage")""") { databaseDemo() }
        )),
        UsageGroup("events", "事件与加载界面", listOf(
            item("events.delivery", "发送事件", "注册接收者，发送一次事件并在结束时注销。", "EventBusUtils.register(receiver); EventBusUtils.postEvent(event); EventBusUtils.unRegister(receiver)") { eventDemo() },
            item("events.loading", "显示加载效果", "显示公开加载弹窗后自动关闭，不阻断页面。", """ShapeLoadingDialog.Builder(activity).loadText("演示加载").build().show()""") { loadingDemo(it.activity) }
        )),
        UsageGroup("app", "应用信息与版本", listOf(
            item("app.info", "应用与系统版本", "查询当前应用与系统，不需要危险权限。", "AppUtils.appPackageName; AndroidVersion.isAndroid14()") { AppUtils.appPackageName + " / " + AppUtils.appVersionName + " / 安卓十四=" + AndroidVersion.isAndroid14() },
            item("app.crash", "配置崩溃记录", "在私有目录初始化记录器，不触发崩溃。", "CrashUtils.init(File(activity.filesDir, \"crash\"))") { CrashUtils.init(File(it.activity.filesDir, "crash")); "崩溃记录器已配置" }
        )),
        UsageGroup("device", "设备与系统", listOf(
            item("device.info", "设备型号与系统", "只读取不受限的设备信息。", "DeviceUtils.model; RomUtils.romInfo") { DeviceUtils.manufacturer + " / " + DeviceUtils.model + " / " + RomUtils.romInfo },
            item("device.language", "语言", "只读取语言，不重启或改变应用。", "LanguageUtils.systemLanguage") { LanguageUtils.systemLanguage },
            item("device.phone", "电话能力", "只判断电话能力，不读取受限标识或拨号。", "PhoneUtils.isPhone; PhoneUtils.isSimCardReady") { "电话=" + PhoneUtils.isPhone + "，卡就绪=" + PhoneUtils.isSimCardReady },
            item("device.volume", "音量与窗口亮度", "读取媒体音量和当前窗口亮度，不修改系统设置。", "VolumeUtils.getVolume(AudioManager.STREAM_MUSIC); BrightnessUtils.getWindowBrightness(activity.window)") { "音量=" + VolumeUtils.getVolume(AudioManager.STREAM_MUSIC) + "，亮度=" + BrightnessUtils.getWindowBrightness(it.activity.window) },
            item("device.vibrate", "短振动", "清单声明振动权限；模拟器不具备可感知硬件。", "VibrateUtils.vibrate(60); VibrateUtils.cancel()") { VibrateUtils.vibrate(60); delay(80); VibrateUtils.cancel(); "振动调用完成；模拟器无触觉反馈" }
        )),
        UsageGroup("connectivity", "网络状态与权限", listOf(
            item("connectivity.type", "网络类型", "查询当前连接类型和无线连接状态。", "NetworkUtils.networkType; NetworkUtils.isWifiConnected") { NetworkUtils.networkType.toString() + "，无线连接=" + NetworkUtils.isWifiConnected },
            item("connectivity.permission", "局域网权限规则", "根据系统与目标版本读取是否需要局域网权限。", "LocalNetworkPermission.isRequired(activity); LocalNetworkPermission.isGranted(activity)") { "需要=" + LocalNetworkPermission.isRequired(it.activity) + "，已授予=" + LocalNetworkPermission.isGranted(it.activity) },
            UsageItem("connectivity.permission.request", "请求局域网权限", "通过预注册权限请求器发起局域网授权：旧系统直通不弹窗，Android 17 走系统弹窗并在永久拒绝时提供设置入口。", "registerPermissionRequester(onRationale = { it.proceed() }) { if (it.hasPermanentlyDenied) PermissionSettings.openAppDetails(activity) }.request(LocalNetworkPermission.PERMISSION)") { it.requestLocalNetworkPermission() }
        )),
        UsageGroup("file", "文件与存储", listOf(
            item("file.roundtrip", "私有文件读写", "在应用私有目录写入并读取，不需存储权限。", "FileIOUtils.writeFileFromString(file, \"暮光阅读\"); FileIOUtils.readFile2String(file)") { withContext(Dispatchers.IO) {
                val file = File(it.activity.filesDir, "usage.txt")
                check(FileUtils.createOrExistsFile(file)); check(FileIOUtils.writeFileFromString(file, "暮光阅读", false)); FileIOUtils.readFile2String(file)
            } },
            item("file.path", "路径和容量", "读取应用目录与内部容量，不申请全盘权限。", "PathUtils.internalAppFilesPath; SDCardUtils.internalAvailableSize") { PathUtils.internalAppFilesPath + "，可用字节=" + SDCardUtils.internalAvailableSize }
        )),
        UsageGroup("time", "时间", listOf(item("time.now", "格式化时间", "显示设备当前时间。", "TimeUtils.nowString") { TimeUtils.nowString })),
        UsageGroup("clipboard", "剪贴板", listOf(item("clipboard.copy", "复制并读取", "在前台写入并读取演示文本。", "ClipboardUtils.copyText(\"暮光阅读\"); ClipboardUtils.text") { ClipboardUtils.copyText("暮光阅读"); ClipboardUtils.text })),
        UsageGroup("toast", "短提示", listOf(item("toast.show", "显示短提示", "公开提示入口产生实际界面效果。", "ToastUtils.show(\"暮光阅读：提示已显示\")") { ToastUtils.show("暮光阅读：提示已显示"); "提示调用完成" })),
        UsageGroup("notification", "通知", listOf(
            item("notification.show", "发送演示通知", "安卓十三及以上先申请通知权限，拒绝后可重试。", """NotificationUtils.notify(7040, object : DawnBridge.Consumer<NotificationCompat.Builder?> {
    override fun accept(t: NotificationCompat.Builder?) {
        t?.setContentTitle("暮光阅读")?.setSmallIcon(android.R.drawable.ic_dialog_info)
    }
})""", true) {
                NotificationUtils.notify(7040, object : DawnBridge.Consumer<androidx.core.app.NotificationCompat.Builder?> {
                    override fun accept(t: androidx.core.app.NotificationCompat.Builder?) {
                        t?.setContentTitle("暮光阅读")?.setContentText("公开通知接口演示")?.setSmallIcon(android.R.drawable.ic_dialog_info)
                    }
                })
                "通知已调用，系统开关=" + NotificationUtils.areNotificationsEnabled()
            },
            item("notification.cancel", "撤回演示通知", "只撤回本示例发出的通知。", "NotificationUtils.cancel(7040)") { NotificationUtils.cancel(7040); "演示通知已撤回" }
        )),
        UsageGroup("thread", "线程与进程", listOf(
            item("thread.main", "线程调度", "调用主线程调度并显示所在进程。", "ThreadUtils.runOnUiThread { /* 更新界面 */ }; ProcessUtils.currentProcessName") { ThreadUtils.runOnUiThread { }; "主线程=" + ThreadUtils.isMainThread + "，进程=" + ProcessUtils.currentProcessName },
            item("thread.shell", "只读命令", "后台执行固定的系统版本查询，不接受用户命令。", "ShellUtils.execCmd(\"getprop ro.build.version.sdk\", false)") { withContext(Dispatchers.IO) { ShellUtils.execCmd("getprop ro.build.version.sdk", false).toString() } }
        )),
        UsageGroup("regex", "正则", listOf(item("regex.email", "校验邮件地址", "同屏展示有效和无效输入结果。", "RegexUtils.isEmail(\"demo@example.com\"); RegexUtils.isEmail(\"无效\")") { "有效=" + RegexUtils.isEmail("demo@example.com") + "，无效=" + RegexUtils.isEmail("无效") })),
        UsageGroup("encode", "编解码与摘要", listOf(
            item("encode.base64", "文本编解码", "编码后解码，核对中文往返结果。", "EncodeUtils.base64Decode(EncodeUtils.base64Encode2String(bytes))") { String(EncodeUtils.base64Decode(EncodeUtils.base64Encode2String("暮光".toByteArray())), Charsets.UTF_8) },
            item("encode.hash", "计算摘要", "计算固定文本的摘要，不演示过时密码算法。", "EncryptUtils.encryptSHA256ToString(\"暮光\")") { EncryptUtils.encryptSHA256ToString("暮光") }
        )),
        UsageGroup("reflect", "反射", listOf(item("reflect.length", "调用公开方法", "仅反射平台公开方法，不依赖框架内部实现。", "ReflectUtils.reflect(\"暮光\" as Any).method(\"length\").get(Int::class.javaObjectType)") { ReflectUtils.reflect("暮光" as Any).method("length").get(Int::class.javaObjectType) })),
        UsageGroup("string", "字符串与转换", listOf(
            item("string.reverse", "中文反转", "显示公开字符串工具的返回值。", "StringUtils.reverse(\"暮光阅读\")") { StringUtils.reverse("暮光阅读") },
            item("string.convert", "字节与十六进制", "将固定文本转换为十六进制。", "ConvertUtils.bytes2HexString(\"Dusk\".toByteArray())") { ConvertUtils.bytes2HexString("Dusk".toByteArray()) }
        )),
        UsageGroup("json", "数据序列化", listOf(item("json.roundtrip", "结构序列化", "调用公开序列化工具输出对象。", "GsonUtils.toJson(mapOf(\"标题\" to \"暮光阅读\"))") { GsonUtils.toJson(mapOf("标题" to "暮光阅读")) })),
        UsageGroup("components", "界面与组件", listOf(
            item("components.activity", "界面状态", "读取活动数量并判断当前界面是否存活。", "ActivityUtils.isActivityAlive(activity); ActivityUtils.activityList") { "存活=" + ActivityUtils.isActivityAlive(it.activity) + "，活动数=" + ActivityUtils.activityList.size },
            item("components.intent", "生成分享意图", "只构造分享意图并显示，不唤起外部应用。", "IntentUtils.getShareTextIntent(\"暮光阅读\")") { IntentUtils.getShareTextIntent("暮光阅读").action },
            item("components.service", "服务状态", "判断当前应用的演示服务是否运行。", "ServiceUtils.isServiceRunning(DemoService::class.java)") { ServiceUtils.isServiceRunning(DemoService::class.java) },
            item("components.uri", "资源地址", "将应用资源转换成资源地址。", "UriUtils.res2Uri(\"android/\" + android.R.drawable.ic_dialog_info)") { UriUtils.res2Uri("android/" + android.R.drawable.ic_dialog_info) }
        )),
        UsageGroup("resource", "资源与元数据", listOf(
            item("resource.asset", "读取资源文本", "读取模块自带资源，不依赖服务器。", "ResourceUtils.readAssets2String(\"usage.txt\")") { ResourceUtils.readAssets2String("usage.txt") },
            item("resource.metadata", "读取应用元数据", "读取宿主清单声明的演示渠道。", "MetaDataUtils.getMetaDataInApp(\"sample.channel\")") { MetaDataUtils.getMetaDataInApp("sample.channel") }
        )),
        UsageGroup("view", "尺寸与系统边距", listOf(
            item("view.size", "尺寸换算", "将逻辑尺寸转换成物理像素。", "SizeUtils.dp2px(16f)") { "十六逻辑像素=" + SizeUtils.dp2px(16f) + "物理像素" },
            item("view.insets", "系统边距", "应用公开边距适配，并显示是否成功登记。", "SystemBarInsets.applyTo(activity.window.decorView)") { SystemBarInsets.applyTo(it.activity.window.decorView) }
        )),
        UsageGroup("image", "图像", listOf(item("image.gray", "图像灰度处理", "创建微型位图，转换后读取像素并释放。", "ImageUtils.toGray(bitmap)") {
            val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            val gray = requireNotNull(ImageUtils.toGray(bitmap)) { "图像转换失败" }
            val result = "灰度像素=" + gray.getPixel(0, 0)
            if (gray !== bitmap) gray.recycle(); bitmap.recycle(); result
        })),
        UsageGroup("zip", "压缩与缓存清理", listOf(
            item("zip.archive", "创建压缩包", "仅在私有目录压缩演示文件并列出归档条目。", "ZipUtils.zipFile(source, archive); ZipUtils.getFilesPath(archive)") { withContext(Dispatchers.IO) {
                val source = File(it.activity.filesDir, "zip-source.txt"); check(FileIOUtils.writeFileFromString(source, "演示", false))
                val archive = File(it.activity.filesDir, "demo.zip"); check(ZipUtils.zipFile(source, archive)); ZipUtils.getFilesPath(archive)
            } },
            item("zip.clean", "不存在路径的清理", "仅对已确认不存在的演示路径调用，展示边界结果，不清理现存文件。", "check(!target.exists()); CleanUtils.cleanCustomDir(target.absolutePath)") {
                val target = File(it.activity.cacheDir, "usage-absent-clean-target")
                check(!target.exists()) { "路径已存在，请使用独立演示环境" }
                "不存在路径的清理结果=" + CleanUtils.cleanCustomDir(target.absolutePath)
            }
        ))
    )
}

/** 服务状态查询的未启动目标，不持有后台任务。 */
class DemoService : android.app.Service() { override fun onBind(intent: android.content.Intent?) = null }
