/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 14:10
 * @version 1.7.0
 * @description: 工具类覆盖示例
 *
 * 覆盖粘性事件、线程任务、文件路径、日志、Gson、通知、文本与时间等工具。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import android.app.Activity
import android.app.NotificationManager
import com.google.gson.GsonBuilder
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.util.components.acivity.ActivityUtils
import com.lzq.dawn.util.execution.thread.SimpleTask
import com.lzq.dawn.util.execution.thread.ThreadUtils
import com.lzq.dawn.util.file.FileIOUtils
import com.lzq.dawn.util.file.FileUtils
import com.lzq.dawn.util.file.PathUtils
import com.lzq.dawn.util.gson.GsonUtils
import com.lzq.dawn.util.log.LogUtils
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.util.notification.ChannelConfig
import com.lzq.dawn.util.notification.NotificationUtils
import com.lzq.dawn.util.string.StringUtils
import com.lzq.dawn.util.time.TimeUtils
import java.io.ByteArrayInputStream
import java.io.File

/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 15:05
 * @version 1.7.0
 * @description: 高频工具集补充片段：粘性事件、页面调度、文件、日志、通知与时间
 *
 * 只调用公开入口，不触发真实跳转与系统设置修改；参数由调用方传入，
 * 便于在设备上按需执行或仅编译校验。
 */

data class SnippetStickyEvent(val payload: String)

// region snippet:coverage.events-activity
/** 粘性事件：发送后可重复读取，读取后按类型移除。 */
fun stickyEventSurface(): String {
    EventBusUtils.postStickyEvent(SnippetStickyEvent("粘性"))
    val latest = EventBusUtils.getStickyEvent(SnippetStickyEvent::class.java)
    check(latest.payload == "粘性")
    val removed = EventBusUtils.removeStickyEvent(SnippetStickyEvent::class.java)
    check(removed.payload == "粘性")
    return latest.payload
}

/** 页面调度：按类启动、结束单个页面，或统一结束全部页面。 */
fun activityUtilsSurface(target: Class<out Activity>) {
    ActivityUtils.startActivity(target)
    ActivityUtils.finishActivity(target)
    ActivityUtils.finishAllActivities()
}
// endregion snippet:coverage.events-activity

// region snippet:coverage.thread
/** 线程调度：I/O 与 CPU 两种任务池都接收同一个 Task 契约。 */
fun threadUtilsSurface() {
    val task = object : SimpleTask<Int>() {
        override fun doInBackground(): Int = 1
        override fun onSuccess(result: Int) = Unit
    }
    ThreadUtils.executeByIo(task)
    ThreadUtils.executeByCpu(task)
}
// endregion snippet:coverage.thread

// region snippet:coverage.file
/** 文件读写：流与字节数组两种写入，按流与按行读取。 */
fun fileReadWriteSurface(path: String) {
    FileIOUtils.writeFileFromBytesByStream(path, byteArrayOf(1, 2, 3))
    FileIOUtils.writeFileFromIS(path, ByteArrayInputStream(byteArrayOf(4)))
    FileIOUtils.readFile2BytesByStream(path)
    FileIOUtils.readFile2List(path)
}

/** 文件管理：重命名、移动、列目录、取长度与清空目录。 */
fun fileManageSurface(source: String, target: String) {
    FileUtils.rename(source, "renamed.txt")
    FileUtils.move(source, target)
    FileUtils.listFilesInDir(source)
    FileUtils.getFileLength(source)
    FileUtils.deleteAllInDir(source)
}

/** 路径：内部缓存、外部缓存、外部文件与内部数据库目录。 */
fun pathSurface(): String {
    check(PathUtils.internalAppCachePath.isNotEmpty())
    check(PathUtils.externalAppCachePath.isNotEmpty())
    check(PathUtils.externalAppFilesPath.isNotEmpty())
    check(PathUtils.getInternalAppDbPath("coverage.db").isNotEmpty())
    return PathUtils.internalAppCachePath
}
// endregion snippet:coverage.file

// region snippet:coverage.log-notification
/** 日志配置：文件目录与前缀都可改写，再交给初始化使用。 */
fun logConfigSurface(directory: File): LogUtils.Config {
    val config = LogUtils.Config()
    config.setDir(directory)
    config.setFilePrefix("DawnUsage")
    return config
}

/** Gson 委托：日志专用的美化实例可直接读取，也可替换全局默认实例。 */
fun gsonSurface(): String {
    GsonUtils.setGsonDelegate(GsonBuilder().serializeNulls().create())
    val pretty = GsonUtils.gson4LogUtils
    return if (pretty == null) "无日志实例" else "日志实例可用"
}

/** 通知：默认渠道重要性可按需调整，取消全部通知不影响其他应用。 */
fun notificationSurface(): String {
    val channel = ChannelConfig.DEFAULT_CHANNEL_CONFIG
    channel.setImportance(NotificationManager.IMPORTANCE_DEFAULT)
    NotificationUtils.cancelAll()
    return "通知渠道与取消调用完成"
}
// endregion snippet:coverage.log-notification

// region snippet:coverage.text-time
/** 文本与时间：格式化字符串、读取当前时间并双向转换。 */
fun textTimeSurface(): String {
    val formatted = StringUtils.format("%s-%d", "demo", 1)
    val now = TimeUtils.nowDate
    val text = TimeUtils.date2String(now, "yyyy-MM-dd")
    val parsed = TimeUtils.string2Date(text, "yyyy-MM-dd")
    check(formatted != null && parsed != null)
    return text ?: ""
}

/** 网络类型：全部公开取值都要能在界面分支中处理。 */
fun networkTypeSurface(type: NetworkType): String = when (type) {
    NetworkType.NETWORK_ETHERNET,
    NetworkType.NETWORK_WIFI,
    NetworkType.NETWORK_5G,
    NetworkType.NETWORK_4G,
    NetworkType.NETWORK_3G,
    NetworkType.NETWORK_2G,
    NetworkType.NETWORK_UNKNOWN,
    NetworkType.NETWORK_NO,
    -> type.name
}
// endregion snippet:coverage.text-time
