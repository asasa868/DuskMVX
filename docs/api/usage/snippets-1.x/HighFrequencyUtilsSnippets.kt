/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: 高频工具类用法示例
 *
 * 演示字符串、时间、网络类型、通知与日志等高频工具类的中文用法。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.app.Activity
import android.content.Context
import androidx.core.app.NotificationCompat
import com.google.gson.GsonBuilder
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.app.AndroidVersion
import com.lzq.dawn.util.app.AppUtils
import com.lzq.dawn.util.components.acivity.ActivityUtils
import com.lzq.dawn.util.file.FileIOUtils
import com.lzq.dawn.util.file.FileUtils
import com.lzq.dawn.util.file.PathUtils
import com.lzq.dawn.util.gson.GsonUtils
import com.lzq.dawn.util.log.LogUtils
import com.lzq.dawn.util.network.LocalNetworkPermission
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.util.network.NetworkUtils
import com.lzq.dawn.util.network.OnNetworkStatusChangedListener
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.notification.NotificationUtils
import com.lzq.dawn.util.size.SizeUtils
import com.lzq.dawn.util.string.StringUtils
import com.lzq.dawn.util.throwable.ThrowableUtils
import com.lzq.dawn.util.time.TimeUtils
import com.lzq.dawn.util.toast.ToastUtils
import com.lzq.dawn.util.execution.thread.ThreadUtils
import java.io.File

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: 高频工具类调用方式与平台/初始化失败边界的可编译代码片段
 */

data class DemoModel(val id: Int, val name: String)

// region snippet:utils.log-gson
/** 日志输出、异常格式化与命名隔离型 GsonUtils 用法。 */
fun runLogAndGsonSnippets(): String {
    LogUtils.v("verbose")
    LogUtils.d("debug")
    LogUtils.i("info")
    LogUtils.w("warn")
    LogUtils.e("error")
    LogUtils.a("assert")
    LogUtils.dTag("Snippet", "带标签调试")
    LogUtils.iTag("Snippet", "带标签信息")
    LogUtils.wTag("Snippet", "带标签警告")
    LogUtils.eTag("Snippet", "带标签错误")
    LogUtils.json("{\"ok\":true}")
    LogUtils.xml("<root/>")

    val stack = ThrowableUtils.getFullStackTrace(IllegalStateException("受控异常"))

    // 推荐按模块键隔离注册 Gson，避免 setGsonDelegate 覆盖宿主全局默认实例
    GsonUtils.setGson("snippet_key", GsonBuilder().serializeNulls().create())
    val isolated = GsonUtils.getGson("snippet_key")!!
    val listType = GsonUtils.getListType(DemoModel::class.java)
    val mapType = GsonUtils.getMapType(String::class.java, DemoModel::class.java)
    val setType = GsonUtils.getSetType(String::class.java)
    val arrayType = GsonUtils.getArrayType(DemoModel::class.java)
    val genericType = GsonUtils.getType(Map::class.java, String::class.java, Int::class.javaObjectType)

    val json = GsonUtils.toJson(isolated, listOf(DemoModel(1, "示例")), listType)
    val decoded: List<DemoModel> = GsonUtils.fromJson(isolated, json, listType)
    return "日志=${stack.lines().firstOrNull()}, 反序列化=${decoded.size}, 类型数=${listOf(mapType, setType, arrayType, genericType).size}"
}
// endregion snippet:utils.log-gson

// region snippet:utils.toast-notification
/** ToastUtils 与带渠道配置的 NotificationUtils。 */
fun runToastAndNotificationSnippets(context: Context): Boolean {
    ToastUtils.init(context.applicationContext as android.app.Application)
    ToastUtils.show("操作成功")

    val channel = ChannelConfig("dawn_snippet", "示例通道", NotificationUtils.IMPORTANCE_DEFAULT)
        .setDescription("仅用于用法演示")
    val enabled = NotificationUtils.areNotificationsEnabled()
    if (enabled) {
        NotificationUtils.notify(7041, channel, object : DawnBridge.Consumer<NotificationCompat.Builder?> {
            override fun accept(t: NotificationCompat.Builder?) {
                t?.setContentTitle("同步完成")?.setSmallIcon(android.R.drawable.ic_dialog_info)
            }
        })
        NotificationUtils.cancel(7041)
    }
    return enabled
}
// endregion snippet:utils.toast-notification

// region snippet:utils.network-permission
/** 网络连通性监听与 Android 17+ 局域网权限门控。 */
fun runNetworkAndPermissionSnippets(context: Context): String {
    val listener = object : OnNetworkStatusChangedListener {
        override fun onConnected(networkType: NetworkType?) = Unit
        override fun onDisconnected() = Unit
    }
    NetworkUtils.registerNetworkStatusChangedListener(listener)
    val registered = NetworkUtils.isRegisteredNetworkStatusChangedListener(listener)
    val summary = buildString {
        append("已连接=").append(NetworkUtils.isConnected)
        append(", 类型=").append(NetworkUtils.networkType)
        append(", WiFi=").append(NetworkUtils.isWifiConnected)
        append(", 移动=").append(NetworkUtils.isMobileData)
        append(", 已注册=").append(registered)
        append(", 需局域网权限=").append(LocalNetworkPermission.isRequired(context))
        append(", 已授权=").append(LocalNetworkPermission.isGranted(context))
    }
    NetworkUtils.unregisterNetworkStatusChangedListener(listener)
    return summary
}
// endregion snippet:utils.network-permission

// region snippet:utils.thread-app-file-time
/** 线程调度、应用版本、页面栈、尺寸、字符串、私有文件与时间格式化高频集合。 */
fun runThreadAppFileTimeSnippets(activity: Activity): String {
    val onMain = ThreadUtils.isMainThread
    ThreadUtils.runOnUiThread { /* 确保切回主线程更新 UI */ }
    ThreadUtils.runOnUiThreadDelayed({ /* 延时主线程任务 */ }, 50L)

    val pkg = AppUtils.appPackageName
    val ver = "${AppUtils.appVersionName}(${AppUtils.appVersionCode})"
    val appState = "debug=${AppUtils.isAppDebug}, fg=${AppUtils.isAppForeground}, name=${AppUtils.appName}"
    val osFlags = listOf(
        AndroidVersion.isAndroid10(),
        AndroidVersion.isAndroid11(),
        AndroidVersion.isAndroid12(),
        AndroidVersion.isAndroid13(),
        AndroidVersion.isAndroid14(),
    )
    val alive = ActivityUtils.isActivityAlive(activity)
    val top = ActivityUtils.activityList.lastOrNull()?.javaClass?.simpleName
    val stackSize = ActivityUtils.activityList.size

    val px = SizeUtils.dp2px(16f)
    val dp = SizeUtils.px2dp(px.toFloat())
    val spPx = SizeUtils.sp2px(14f)
    val sp = SizeUtils.px2sp(spPx.toFloat())

    val cleanStr = StringUtils.null2Length0(null)
    val eq = StringUtils.equalsIgnoreCase("Dawn", "dawn")
    val emptyFlags = "${StringUtils.isEmpty(cleanStr)}/${StringUtils.isTrimEmpty(" ")}/${StringUtils.isSpace(" \t")}"

    // 文件操作必须在后台线程且限定应用私有目录
    val privateDir = File(PathUtils.internalAppFilesPath, "snippet_io")
    check(FileUtils.createOrExistsDir(privateDir))
    val targetFile = File(privateDir, "sample.txt")
    check(FileUtils.createOrExistsFile(targetFile))
    check(FileIOUtils.writeFileFromString(targetFile, "hello", false))
    val content = FileIOUtils.readFile2String(targetFile)
    val size = FileUtils.getLength(targetFile)
    val exists = FileUtils.isFileExists(targetFile)
    FileUtils.delete(targetFile)

    val nowMs = TimeUtils.nowMills
    val nowStr = TimeUtils.millis2String(nowMs)
    val parsedMs = TimeUtils.string2Millis(nowStr)
    val today = TimeUtils.isToday(nowMs)
    val friendly = TimeUtils.getFriendlyTimeSpanByNow(nowMs)

    return "$onMain|$pkg|$ver|$appState|os=${osFlags.count { it }}|alive=$alive|top=$top($stackSize)|dp=$dp/$sp|$eq/$emptyFlags|io=$content($size,$exists)|time=$parsedMs/$today/$friendly"
}
// endregion snippet:utils.thread-app-file-time

// region snippet:utils.failure-boundaries
/** 失败边界：空白 Toast 静默忽略、DawnBridge 初始化状态与 LogUtils.Config 隔离说明。 */
fun verifyUtilBoundaries(context: Context): String {
    // 1. ToastUtils 未初始化或传空串不抛异常，直接静默忽略
    ToastUtils.show("")
    ToastUtils.show("   ")

    // 2. 脱离 DuskMVX.initialize 单独构造 LogUtils.Config 不会改变全局单例内部配置
    val standaloneConfig = LogUtils.Config()
        .setLogSwitch(true)
        .setConsoleSwitch(true)
        .setGlobalTag("Snippet")
        .setLog2FileSwitch(false)
    check(standaloneConfig.isLogSwitch && standaloneConfig.isLog2ConsoleSwitch && !standaloneConfig.isLog2FileSwitch)

    // 3. 公网请求严禁触发 LocalNetworkPermission.PERMISSION 权限请求；仅确认其常量标识
    val permName = LocalNetworkPermission.PERMISSION
    return "perm=$permName, appInit=${DawnBridge.app == context.applicationContext}, debug=${DawnBridge.isDebug}"
}
// endregion snippet:utils.failure-boundaries
