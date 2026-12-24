/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:30
 * @version 2.11.0
 * @description 运行观测面板的只读格式化与中文标签映射
 *
 * 仅把已有快照字段转换为可读中文、单位与比例，不改动数据与采样语义；
 * 相对时间与墙钟时刻只在展示层由单调时刻换算。
 */
package com.lzq.dusk.debug.panel

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.debug.observe.PerformanceAlertKind
import com.lzq.dusk.debug.observe.PerformanceAlertSnapshot
import com.lzq.dusk.debug.observe.PerformanceBucketSnapshot
import com.lzq.dusk.debug.observe.PerformanceWindowSnapshot
import com.lzq.dusk.debug.observe.RuntimeSection
import com.lzq.dusk.storage.plugin.LocalDataLoadState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** 60 Hz 帧预算参考线，仅用于趋势图刻度说明。 */
internal const val FRAME_BUDGET_MILLIS: Double = 1000.0 / 60.0

internal fun RuntimeSection.title(): String = when (this) {
    RuntimeSection.PERFORMANCE -> "性能与告警"
    RuntimeSection.CACHE -> "本地缓存"
    RuntimeSection.LOCAL_DATA -> "本地数据"
    RuntimeSection.BACKGROUND -> "后台状态"
}

/** 窄屏分段标签使用两字简称，完整分区名在内容首行展示。 */
internal fun RuntimeSection.tabLabel(): String = when (this) {
    RuntimeSection.PERFORMANCE -> "性能"
    RuntimeSection.CACHE -> "缓存"
    RuntimeSection.LOCAL_DATA -> "本地"
    RuntimeSection.BACKGROUND -> "后台"
}

private fun trimDecimal(value: Double, decimals: Int): String {
    if (decimals <= 0) return String.format(Locale.ROOT, "%.0f", value)
    val text = String.format(Locale.ROOT, "%.${decimals}f", value)
    return if ('.' in text) text.trimEnd('0').trimEnd('.') else text
}

/** 字节按 1024 进制转为 B/KB/MB/GB/TB；未知与负值保持未知。 */
internal fun formatBytes(bytes: Long?): String {
    val value = bytes ?: return "—"
    if (value < 0L) return "—"
    if (value < 1024L) return "$value B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var scaled = value.toDouble()
    var index = -1
    while (scaled >= 1024.0 && index < units.lastIndex) {
        scaled /= 1024.0
        index++
    }
    val decimals = if (scaled >= 100.0) 0 else 1
    return "${trimDecimal(scaled, decimals)} ${units[index]}"
}

/** 毫秒时长转为可读格式：毫秒、秒、分秒或小时分。 */
internal fun formatDuration(millis: Long?): String {
    val value = millis ?: return "—"
    if (value < 0L) return "—"
    return when {
        value < 1_000L -> "$value ms"
        value < 60_000L -> "${trimDecimal(value / 1000.0, 1)} s"
        value < 3_600_000L -> String.format(Locale.ROOT, "%d 分 %02d 秒", value / 60_000L, (value % 60_000L) / 1000L)
        else -> String.format(Locale.ROOT, "%d 小时 %02d 分", value / 3_600_000L, (value % 3_600_000L) / 60_000L)
    }
}

/** 帧率保留一位小数；非有限或负值显示未知。 */
internal fun formatFps(fps: Double?): String =
    if (fps == null || !fps.isFinite() || fps < 0.0) "—" else String.format(Locale.ROOT, "%.1f", fps)

/** 单帧耗时保留一位小数并省略无意义尾零。 */
internal fun formatFrameMillis(value: Double?): String =
    if (value == null || !value.isFinite() || value < 0.0) "—" else "${trimDecimal(value, 1)} ms"

internal fun formatCount(value: Long?): String =
    value?.let { String.format(Locale.ROOT, "%,d", it) } ?: "—"

internal fun formatCount(value: Int?): String = formatCount(value?.toLong())

internal fun formatPercent(ratio: Double?): String =
    if (ratio == null || !ratio.isFinite() || ratio < 0.0) "—" else "${trimDecimal(ratio * 100.0, 1)}%"

/** 计算部分占总量比例；总量未知、非正或部分为负时返回空，不冒充零。 */
internal fun ratio(part: Long?, total: Long?): Double? {
    if (part == null || total == null || total <= 0L || part < 0L) return null
    return part.toDouble() / total.toDouble()
}

/** 面板换算相对时间与墙钟时刻所用的当前时刻；由组合层注入，测试可固定输入。 */
internal data class RuntimeClock(val nowElapsedMillis: Long, val nowWallClockMillis: Long)

/** 相对时间不足该毫秒数时显示「刚刚」。 */
internal const val JUST_NOW_MILLIS: Long = 2_000L

/** 相对时间文案的刷新步长；只更新文字，不读取任何数据。 */
internal const val CLOCK_TICK_MILLIS: Long = 1_000L

/** 告警距今超过该时长时只显示时刻，不再附「多久以前」。 */
internal const val RELATIVE_AGE_LIMIT_MILLIS: Long = 3_600_000L

private const val MILLIS_PER_MINUTE: Long = 60_000L
private const val MILLIS_PER_HOUR: Long = 3_600_000L
private const val MILLIS_PER_DAY: Long = 86_400_000L

/** 距离现在多久：刚刚、N 秒前、N 分钟前或 N 小时前；负值按刚刚处理。 */
internal fun formatRelativeAge(ageMillis: Long): String {
    val age = ageMillis.coerceAtLeast(0L)
    return when {
        age < JUST_NOW_MILLIS -> "刚刚"
        age < MILLIS_PER_MINUTE -> "${age / 1000L} 秒前"
        age < MILLIS_PER_HOUR -> "${age / MILLIS_PER_MINUTE} 分钟前"
        else -> "${age / MILLIS_PER_HOUR} 小时前"
    }
}

/**
 * 头部更新时间只描述「距离现在多久」。
 * 快照时间戳是开机以来的单调毫秒，直接当时长展示会被读成「运行了很久」，因此必须与当前单调时刻相减。
 */
internal fun formatUpdateMeta(asOfElapsedMillis: Long, clock: RuntimeClock, paused: Boolean): String {
    if (asOfElapsedMillis <= 0L) return if (paused) "已暂停 · 尚未更新" else "尚未更新"
    val age = formatRelativeAge(clock.nowElapsedMillis - asOfElapsedMillis)
    return when {
        paused && age == "刚刚" -> "已暂停 · 刚刚更新"
        paused -> "已暂停 · 最后更新 $age"
        else -> "${age}更新"
    }
}

/** 单调时刻换算为墙钟毫秒；时刻未知或换算结果非正时返回空，不伪造时间。 */
internal fun elapsedToWallClock(atElapsedMillis: Long, clock: RuntimeClock): Long? {
    if (atElapsedMillis <= 0L) return null
    return (clock.nowWallClockMillis - clock.nowElapsedMillis + atElapsedMillis).takeIf { it > 0L }
}

/** 当天时刻 HH:mm:ss，使用设备本地时区，与日志时间戳一致，便于对照。 */
internal fun formatClockTime(epochMillis: Long?): String {
    if (epochMillis == null || epochMillis <= 0L) return "—"
    val shifted = epochMillis + TimeZone.getDefault().getOffset(epochMillis)
    val localOfDay = ((shifted % MILLIS_PER_DAY) + MILLIS_PER_DAY) % MILLIS_PER_DAY
    return String.format(
        Locale.ROOT,
        "%02d:%02d:%02d",
        localOfDay / MILLIS_PER_HOUR,
        localOfDay % MILLIS_PER_HOUR / MILLIS_PER_MINUTE,
        localOfDay % MILLIS_PER_MINUTE / 1000L,
    )
}

/** 功能开关最近刷新时刻的墙钟日期；该字段本身就是墙钟毫秒，无需换算。 */
internal fun formatWallClock(millis: Long?): String {
    if (millis == null || millis <= 0L) return "从未刷新"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
}

internal fun niceAxisMax(value: Double): Double {
    if (!value.isFinite() || value <= 0.0) return 20.0
    val exponent = floor(log10(value)).toInt()
    val magnitude = 10.0.pow(exponent)
    val normalized = value / magnitude
    val step = when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 3.0 -> 3.0
        normalized <= 4.0 -> 4.0
        normalized <= 5.0 -> 5.0
        normalized <= 6.0 -> 6.0
        normalized <= 8.0 -> 8.0
        else -> 10.0
    }
    return step * magnitude
}

internal fun formatAxisTick(value: Double): String {
    if (!value.isFinite() || value <= 0.0) return "0"
    return if (value >= 10.0) String.format(Locale.ROOT, "%.0f", value) else trimDecimal(value, 1)
}

/** 趋势图上的一个有效点：所在采样桶下标与该桶平均帧耗时。 */
internal data class TrendPoint(val index: Int, val averageFrameMillis: Double)

/** 把采样桶切成连续折线段：无帧的桶处断开留空，不把空桶画成零。 */
internal fun trendSegments(buckets: List<PerformanceBucketSnapshot>): List<List<TrendPoint>> {
    val segments = mutableListOf<List<TrendPoint>>()
    var current = mutableListOf<TrendPoint>()
    buckets.forEachIndexed { index, bucket ->
        val average = bucket.averageFrameMillis
        if (average == null || !average.isFinite() || average < 0.0) {
            if (current.isNotEmpty()) {
                segments += current
                current = mutableListOf()
            }
        } else {
            current += TrendPoint(index, average)
        }
    }
    if (current.isNotEmpty()) segments += current
    return segments
}

/** 图例使用的当前平均：最新桶有帧取最新桶，否则回退到最近一个有帧的桶。 */
internal fun latestFrameAverage(segments: List<List<TrendPoint>>): Double? = segments.lastOrNull()?.lastOrNull()?.averageFrameMillis

/** 窗口内帧样本是否足以判断流畅度。 */
internal enum class FrameSampleQuality { NONE, LOW, NORMAL }

/** 窗口帧数低于该值时不足以判断流畅度。 */
internal const val LOW_SAMPLE_MIN_FRAMES: Long = 10L

/** 平均帧率低于 60 Hz 参考的一半时视为画面基本静止，帧率与卡顿率不代表流畅度。 */
internal const val LOW_SAMPLE_MAX_FPS: Double = 30.0

/** 500 ms 采样桶内平均帧数低于该值时，趋势图以圆点标出零散样本。 */
internal const val SPARSE_BUCKET_FRAMES: Double = 5.0

/**
 * 画面静止时应用几乎不出帧，窗口里只剩面板自身刷新产生的零星帧。
 * 这类样本的帧率与卡顿率不代表流畅度，展示层据此改用中性色与提示，采集口径不变。
 */
internal fun frameSampleQuality(sample: PerformanceWindowSnapshot): FrameSampleQuality {
    val fps = sample.fps
    return when {
        sample.frames <= 0L -> FrameSampleQuality.NONE
        sample.frames < LOW_SAMPLE_MIN_FRAMES -> FrameSampleQuality.LOW
        fps == null || !fps.isFinite() || fps < LOW_SAMPLE_MAX_FPS -> FrameSampleQuality.LOW
        else -> FrameSampleQuality.NORMAL
    }
}

internal fun alertTitle(kind: PerformanceAlertKind): String = when (kind) {
    PerformanceAlertKind.SLOW_FRAME -> "慢帧告警"
    PerformanceAlertKind.MAIN_STALL -> "主线程阻塞"
}

internal fun alertSeverityLabel(kind: PerformanceAlertKind): String = when (kind) {
    PerformanceAlertKind.SLOW_FRAME -> "警告"
    PerformanceAlertKind.MAIN_STALL -> "严重"
}

internal fun formatAlertDuration(alert: PerformanceAlertSnapshot): String =
    "持续 ${formatDuration(alert.durationMillis)} · 阈值 ${formatDuration(alert.thresholdMillis)}"

/** 告警发生的当天时刻，便于对照日志；单调时刻是开机以来的毫秒，单独展示没有含义。 */
internal fun formatAlertClock(atElapsedMillis: Long, clock: RuntimeClock): String =
    elapsedToWallClock(atElapsedMillis, clock)?.let(::formatClockTime) ?: "时刻未知"

/** 告警距今多久；刚发生或距今超过一小时时返回空，只展示时刻。 */
internal fun formatAlertRelative(atElapsedMillis: Long, clock: RuntimeClock): String? {
    val age = clock.nowElapsedMillis - atElapsedMillis
    if (atElapsedMillis <= 0L || age !in 1000L until RELATIVE_AGE_LIMIT_MILLIS) return null
    return formatRelativeAge(age)
}

/** 汇总里的「最近一次告警」：当天时刻，后跟括注的相对时间。 */
internal fun formatAlertMoment(atElapsedMillis: Long, clock: RuntimeClock): String {
    val relative = formatAlertRelative(atElapsedMillis, clock)?.let { "（$it）" }.orEmpty()
    return formatAlertClock(atElapsedMillis, clock) + relative
}

internal fun localDataStateLabel(state: LocalDataLoadState): String = when (state) {
    LocalDataLoadState.AVAILABLE -> "可用"
    LocalDataLoadState.DISABLED -> "未启用"
    LocalDataLoadState.NOT_INSTALLED -> "未安装"
    LocalDataLoadState.NOT_INITIALIZED -> "未初始化"
    LocalDataLoadState.NOT_PROVIDED -> "未提供"
    LocalDataLoadState.UNSUPPORTED -> "不支持"
    LocalDataLoadState.LOADING -> "加载中"
    LocalDataLoadState.ERROR -> "读取失败"
    LocalDataLoadState.PARTIAL -> "部分可用"
}

/** 暂停期间刷新按钮不可用：凡引导「点击刷新」的文案，暂停时改说继续采样后重试。 */
internal fun retryAction(paused: Boolean): String =
    if (paused) "继续采样后自动重试" else "可点击刷新重试"

internal fun runtimeFailureLabel(classification: String?): String = when (classification) {
    "TIMEOUT" -> "读取超时"
    "READ_FAILED" -> "读取失败"
    else -> "读取失败"
}

internal fun localDataFailureLabel(classification: String?): String = when (classification) {
    "NOT_OPEN" -> "数据库尚未打开"
    "UNSUPPORTED_DRIVER" -> "当前驱动不支持只读预览"
    "COLUMN_LIMIT" -> "表列数超过预览上限"
    "INVALID_ORDER" -> "登记的排序列不存在"
    "NO_PRIMARY_KEY" -> "表缺少稳定主键次序"
    "TIMEOUT" -> "读取超时"
    "BUSY" -> "数据库正忙"
    "EMPTY_FLOW" -> "数据流尚未产生首帧"
    "IO" -> "读写失败"
    "DATABASE" -> "数据库读取失败"
    "CLOSED" -> "实例已关闭"
    "UNSUPPORTED" -> "当前结构不支持预览"
    else -> "读取失败"
}

internal fun pluginStateLabel(raw: String): String = when (raw) {
    "INSTALLED" -> "已安装"
    "PENDING_DEFERRED" -> "等待延迟激活"
    "SKIPPED_PROCESS" -> "本进程跳过"
    "ROLLED_BACK" -> "已回滚"
    "DISABLED" -> "已禁用"
    else -> raw.take(32)
}

internal fun pluginStageLabel(raw: String): String = when (raw) {
    "STARTUP" -> "启动阶段"
    "DEFERRED" -> "延迟阶段"
    else -> raw.take(32)
}

/** 内置插件标识对应的中文名；宿主自定义或未知标识保留原值。 */
internal fun pluginDisplayName(id: String): String = when (id) {
    BuiltInPluginIds.CORE -> "核心"
    BuiltInPluginIds.LOGGING -> "日志"
    BuiltInPluginIds.CRASH -> "崩溃监控"
    BuiltInPluginIds.NETWORK -> "网络"
    BuiltInPluginIds.STORAGE -> "存储"
    BuiltInPluginIds.WEBVIEW -> "网页容器"
    BuiltInPluginIds.WORK -> "后台任务"
    BuiltInPluginIds.NAVIGATION -> "导航"
    BuiltInPluginIds.AUTH -> "认证"
    BuiltInPluginIds.MEDIA -> "媒体"
    BuiltInPluginIds.CAMERA -> "相机"
    BuiltInPluginIds.TELEMETRY -> "遥测"
    BuiltInPluginIds.PUSH -> "推送"
    BuiltInPluginIds.DEBUG -> "调试"
    else -> id.take(128)
}
