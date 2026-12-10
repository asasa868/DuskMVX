# 高频工具集（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

日常业务开发中高频调用日志、异常处理、JSON 序列化、Toast、通知、网络监听、局域网权限、线程调度、Activity 栈、应用信息、尺寸与私有文件/时间工具的宿主开发者。

> **专项余量参考**：完整文件与路径工具边界见 [文件工具余量中文用法](file-remaining.zh-CN.md)，124 项加解密与时间格式化矩阵见 [加密与时间 API 用法](public-encrypt-time.zh-CN.md)，`DawnBridge` 余量门面详见 [DawnBridge 余量用法](bridge-extras.zh-CN.md)。

## 覆盖公开成员清单

- 日志与异常：`LogUtils`（`v/d/i/w/e/a/*Tag/json/xml/file`）、`LogUtils.Config`、`ThrowableUtils.getFullStackTrace`
- 序列化、提示与通知：`GsonUtils`（`toJson`/`fromJson`/`getListType`/`getMapType`/`getSetType`/`getArrayType`/`getType`/`setGson`/`getGson`/`setGsonDelegate`）、`ToastUtils`（`init`/`show`）、`NotificationUtils`（`notify`/`cancel`/`cancelAll`/`areNotificationsEnabled`）、`ChannelConfig`
- 网络与 Android 17 权限：`NetworkUtils`（`isConnected`/`networkType`/`isWifiConnected`/`isMobileData`/`registerNetworkStatusChangedListener`/`unregisterNetworkStatusChangedListener`/`isRegisteredNetworkStatusChangedListener`）、`NetworkType`、`OnNetworkStatusChangedListener`、`LocalNetworkPermission`（`PERMISSION`/`isRequired`/`isGranted`）
- 线程、组件、应用、尺寸、字符串、文件与时间高频入口：`ThreadUtils`、`ActivityUtils`、`AppUtils`、`AndroidVersion`、`SizeUtils`、`StringUtils`、`FileIOUtils`、`FileUtils`、`PathUtils`、`TimeUtils`、`DawnBridge.{init,app,isDebug}`

## 1. 日志、异常与隔离型 `GsonUtils`

<!-- snippet:begin id=utils.log-gson source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/HighFrequencyUtilsSnippets.kt -->
```kotlin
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
```
<!-- snippet:end id=utils.log-gson -->

## 2. `ToastUtils` 与 `NotificationUtils` 渠道通知

<!-- snippet:begin id=utils.toast-notification source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/HighFrequencyUtilsSnippets.kt -->
```kotlin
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
```
<!-- snippet:end id=utils.toast-notification -->

## 3. 网络状态监听与 Android 17 局域网权限门控

<!-- snippet:begin id=utils.network-permission source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/HighFrequencyUtilsSnippets.kt -->
```kotlin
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
```
<!-- snippet:end id=utils.network-permission -->

## 4. 线程、应用版本、页面栈、尺寸、私有文件与时间

<!-- snippet:begin id=utils.thread-app-file-time source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/HighFrequencyUtilsSnippets.kt -->
```kotlin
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
```
<!-- snippet:end id=utils.thread-app-file-time -->

## 5. 失败边界、平台限制与不推荐类型说明

<!-- snippet:begin id=utils.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/HighFrequencyUtilsSnippets.kt -->
```kotlin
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
```
<!-- snippet:end id=utils.failure-boundaries -->

1. **`ToastUtils` 静默忽略与 `DawnBridge.init` 首次早返回**：`ToastUtils.show` 在未调用 `init` 或入参为空白时静默返回且不抛异常；旧入口 `DawnBridge.init(app)` 首次调用仅保存宿主上下文、初始化 `ToastUtils` 与生命周期监听后提前返回，**不初始化 `LogUtils` 与 `CrashUtils`**（新项目应走 [Kotlin 插件式初始化](plugin-initialization.zh-CN.md)）。
2. **`LogUtils.Config` 作用域边界**：`LogUtils` 内部 `config` 属性为 `private` 且 `init()` 为 `internal`，宿主即使新建 `LogUtils.Config()` 实例也无法在外部通过公开 API 替换内部日志配置，日志总开关请通过 `DuskMVX.initialize { install(Logging) { enabled = ... } }` 控制。
3. **`NotificationUtils.notify` 权限门控**：在 Android 13（API 33+）宿主未获 `POST_NOTIFICATIONS` 权限时，`notify` 会静默返回，调用前须先检查授权。
4. **Android 17+（`targetSdk >= 37`）平台边界**：`LocalNetworkPermission` 仅在发起真实局域网连接、组播或本地发现前触发，**公网请求严禁弹出该权限框**；无前台资格时系统可能静默忽略 `VolumeUtils.setVolume()`；`ReflectUtils.field()` 修改 `static final` 常量可能抛出 `ReflectException`。
5. **后台线程与沙箱目录**：`FileIOUtils`、`FileUtils`、`ZipUtils` 均为同步阻塞实现，严禁放在主线程；示例与默认接入只访问 `PathUtils.internalAppFilesPath` 等应用私有目录，不申请全盘存储权限。
6. **2.0 清理候选池提示（不推荐直接使用）**：`com.lzq.dawn.MainKt`（遗留草稿）、`EncryptUtils` 中的过时算法（MD2/MD5/SHA-1/DES/3DES）、`ReflectUtils`、`ShellUtils`、`PhoneUtils` 及 `DawnBridge` 中重复转发的工具余量方法均不推荐作为新业务首选（已列入内部清单 L3 及 2.0 清理候选池）。
