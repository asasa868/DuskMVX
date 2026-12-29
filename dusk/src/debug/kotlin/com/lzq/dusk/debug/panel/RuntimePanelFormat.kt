/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:30
 * @version 2.11.0
 * @description 运行观测面板的只读格式化与本地化标签映射
 *
 * 仅把已有快照字段转换为当前语言的标签、单位与比例，不改动数据与采样语义；
 * 相对时间与墙钟时刻只在展示层由单调时刻换算。
 */
package com.lzq.dusk.debug.panel

import android.content.res.Resources
import com.lzq.dusk.R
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

internal fun RuntimeSection.titleRes(): Int = when (this) {
    RuntimeSection.PERFORMANCE -> R.string.dusk_debug_text_section_performance_title
    RuntimeSection.CACHE -> R.string.dusk_debug_text_section_cache_title
    RuntimeSection.LOCAL_DATA -> R.string.dusk_debug_text_section_local_data_title
    RuntimeSection.BACKGROUND -> R.string.dusk_debug_text_section_background_title
}

internal fun RuntimeSection.title(resources: Resources): String = resources.getString(titleRes())

/** 窄屏分段标签使用两字简称，完整分区名在内容首行展示。 */
internal fun RuntimeSection.tabLabelRes(): Int = when (this) {
    RuntimeSection.PERFORMANCE -> R.string.dusk_debug_text_section_performance_tab
    RuntimeSection.CACHE -> R.string.dusk_debug_text_section_cache_tab
    RuntimeSection.LOCAL_DATA -> R.string.dusk_debug_text_section_local_data_tab
    RuntimeSection.BACKGROUND -> R.string.dusk_debug_text_section_background_tab
}

internal fun RuntimeSection.tabLabel(resources: Resources): String = resources.getString(tabLabelRes())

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
internal fun formatDuration(millis: Long?, resources: Resources): String {
    val value = millis ?: return "—"
    if (value < 0L) return "—"
    return when {
        value < 1_000L -> "$value ms"
        value < 60_000L -> "${trimDecimal(value / 1000.0, 1)} s"
        value < 3_600_000L -> resources.getString(
            R.string.dusk_debug_text_duration_minutes_seconds,
            value / 60_000L,
            (value % 60_000L) / 1000L,
        )
        else -> resources.getString(
            R.string.dusk_debug_text_duration_hours_minutes,
            value / 3_600_000L,
            (value % 3_600_000L) / 60_000L,
        )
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
internal fun formatRelativeAge(ageMillis: Long, resources: Resources): String {
    val age = ageMillis.coerceAtLeast(0L)
    return when {
        age < JUST_NOW_MILLIS -> resources.getString(R.string.dusk_debug_text_time_just_now)
        age < MILLIS_PER_MINUTE -> resources.getString(R.string.dusk_debug_text_time_seconds_ago, age / 1000L)
        age < MILLIS_PER_HOUR -> resources.getString(R.string.dusk_debug_text_time_minutes_ago, age / MILLIS_PER_MINUTE)
        else -> resources.getString(R.string.dusk_debug_text_time_hours_ago, age / MILLIS_PER_HOUR)
    }
}

/**
 * 头部更新时间只描述「距离现在多久」。
 * 快照时间戳是开机以来的单调毫秒，直接当时长展示会被读成「运行了很久」，因此必须与当前单调时刻相减。
 */
internal fun formatUpdateMeta(
    asOfElapsedMillis: Long,
    clock: RuntimeClock,
    paused: Boolean,
    resources: Resources,
): String {
    if (asOfElapsedMillis <= 0L) {
        return resources.getString(
            if (paused) R.string.dusk_debug_text_update_paused_never else R.string.dusk_debug_text_update_never,
        )
    }
    val ageMillis = (clock.nowElapsedMillis - asOfElapsedMillis).coerceAtLeast(0L)
    val age = formatRelativeAge(ageMillis, resources)
    return when {
        paused && ageMillis < JUST_NOW_MILLIS -> resources.getString(R.string.dusk_debug_text_update_paused_just_now)
        paused -> resources.getString(R.string.dusk_debug_text_update_paused_last, age)
        else -> resources.getString(R.string.dusk_debug_text_update_ago, age)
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
internal fun formatWallClock(millis: Long?, resources: Resources): String {
    if (millis == null || millis <= 0L) return resources.getString(R.string.dusk_debug_text_time_never_refreshed)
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

internal fun alertTitleRes(kind: PerformanceAlertKind): Int = when (kind) {
    PerformanceAlertKind.SLOW_FRAME -> R.string.dusk_debug_text_alert_slow_frame_title
    PerformanceAlertKind.MAIN_STALL -> R.string.dusk_debug_text_alert_main_stall_title
}

internal fun alertTitle(kind: PerformanceAlertKind, resources: Resources): String =
    resources.getString(alertTitleRes(kind))

internal fun alertSeverityLabelRes(kind: PerformanceAlertKind): Int = when (kind) {
    PerformanceAlertKind.SLOW_FRAME -> R.string.dusk_debug_text_alert_severity_warning
    PerformanceAlertKind.MAIN_STALL -> R.string.dusk_debug_text_alert_severity_critical
}

internal fun alertSeverityLabel(kind: PerformanceAlertKind, resources: Resources): String =
    resources.getString(alertSeverityLabelRes(kind))

internal fun formatAlertDuration(alert: PerformanceAlertSnapshot, resources: Resources): String =
    resources.getString(
        R.string.dusk_debug_text_alert_duration_threshold,
        formatDuration(alert.durationMillis, resources),
        formatDuration(alert.thresholdMillis, resources),
    )

/** 告警发生的当天时刻，便于对照日志；单调时刻是开机以来的毫秒，单独展示没有含义。 */
internal fun formatAlertClock(atElapsedMillis: Long, clock: RuntimeClock, resources: Resources): String =
    elapsedToWallClock(atElapsedMillis, clock)?.let(::formatClockTime)
        ?: resources.getString(R.string.dusk_debug_text_alert_time_unknown)

/** 告警距今多久；刚发生或距今超过一小时时返回空，只展示时刻。 */
internal fun formatAlertRelative(atElapsedMillis: Long, clock: RuntimeClock, resources: Resources): String? {
    val age = clock.nowElapsedMillis - atElapsedMillis
    if (atElapsedMillis <= 0L || age !in 1000L until RELATIVE_AGE_LIMIT_MILLIS) return null
    return formatRelativeAge(age, resources)
}

/** 汇总里的「最近一次告警」：当天时刻，后跟括注的相对时间。 */
internal fun formatAlertMoment(atElapsedMillis: Long, clock: RuntimeClock, resources: Resources): String {
    val clockText = formatAlertClock(atElapsedMillis, clock, resources)
    val relative = formatAlertRelative(atElapsedMillis, clock, resources)?.let {
        resources.getString(R.string.dusk_debug_text_alert_moment_with_relative, clockText, it)
    }
    return relative ?: clockText
}

internal fun localDataStateLabelRes(state: LocalDataLoadState): Int = when (state) {
    LocalDataLoadState.AVAILABLE -> R.string.dusk_debug_text_state_available
    LocalDataLoadState.DISABLED -> R.string.dusk_debug_text_state_disabled
    LocalDataLoadState.NOT_INSTALLED -> R.string.dusk_debug_text_state_not_installed
    LocalDataLoadState.NOT_INITIALIZED -> R.string.dusk_debug_text_state_not_initialized
    LocalDataLoadState.NOT_PROVIDED -> R.string.dusk_debug_text_state_not_provided
    LocalDataLoadState.UNSUPPORTED -> R.string.dusk_debug_text_state_unsupported
    LocalDataLoadState.LOADING -> R.string.dusk_debug_text_state_loading
    LocalDataLoadState.ERROR -> R.string.dusk_debug_text_state_error
    LocalDataLoadState.PARTIAL -> R.string.dusk_debug_text_state_partial
}

internal fun localDataStateLabel(state: LocalDataLoadState, resources: Resources): String =
    resources.getString(localDataStateLabelRes(state))

/** 暂停期间刷新按钮不可用：凡引导「点击刷新」的文案，暂停时改说继续采样后重试。 */
internal fun retryActionRes(paused: Boolean): Int =
    if (paused) R.string.dusk_debug_text_retry_after_resume else R.string.dusk_debug_text_retry_tap_refresh

internal fun retryAction(paused: Boolean, resources: Resources): String =
    resources.getString(retryActionRes(paused))

internal fun runtimeFailureLabelRes(classification: String?): Int = when (classification) {
    "TIMEOUT" -> R.string.dusk_debug_text_failure_timeout
    else -> R.string.dusk_debug_text_state_error
}

internal fun runtimeFailureLabel(classification: String?, resources: Resources): String =
    resources.getString(runtimeFailureLabelRes(classification))

internal fun localDataFailureLabelRes(classification: String?): Int = when (classification) {
    "NOT_OPEN" -> R.string.dusk_debug_text_local_data_failure_not_open
    "UNSUPPORTED_DRIVER" -> R.string.dusk_debug_text_local_data_failure_unsupported_driver
    "COLUMN_LIMIT" -> R.string.dusk_debug_text_local_data_failure_column_limit
    "INVALID_ORDER" -> R.string.dusk_debug_text_local_data_failure_invalid_order
    "NO_PRIMARY_KEY" -> R.string.dusk_debug_text_local_data_failure_no_primary_key
    "TIMEOUT" -> R.string.dusk_debug_text_failure_timeout
    "BUSY" -> R.string.dusk_debug_text_local_data_failure_busy
    "EMPTY_FLOW" -> R.string.dusk_debug_text_local_data_failure_empty_flow
    "IO" -> R.string.dusk_debug_text_local_data_failure_io
    "DATABASE" -> R.string.dusk_debug_text_local_data_failure_database
    "CLOSED" -> R.string.dusk_debug_text_local_data_failure_closed
    "UNSUPPORTED" -> R.string.dusk_debug_text_local_data_failure_unsupported
    else -> R.string.dusk_debug_text_state_error
}

internal fun localDataFailureLabel(classification: String?, resources: Resources): String =
    resources.getString(localDataFailureLabelRes(classification))

internal fun pluginStateLabelRes(raw: String): Int? = when (raw) {
    "INSTALLED" -> R.string.dusk_debug_text_state_installed
    "PENDING_DEFERRED" -> R.string.dusk_debug_text_plugin_state_pending_deferred
    "SKIPPED_PROCESS" -> R.string.dusk_debug_text_plugin_state_skipped_process
    "ROLLED_BACK" -> R.string.dusk_debug_text_plugin_state_rolled_back
    "DISABLED" -> R.string.dusk_debug_text_plugin_state_disabled
    else -> null
}

internal fun pluginStateLabel(raw: String, resources: Resources): String =
    pluginStateLabelRes(raw)?.let(resources::getString) ?: raw.take(32)

internal fun pluginStageLabelRes(raw: String): Int? = when (raw) {
    "STARTUP" -> R.string.dusk_debug_text_plugin_stage_startup
    "DEFERRED" -> R.string.dusk_debug_text_plugin_stage_deferred
    else -> null
}

internal fun pluginStageLabel(raw: String, resources: Resources): String =
    pluginStageLabelRes(raw)?.let(resources::getString) ?: raw.take(32)

/** 内置插件标识对应的显示名；宿主自定义或未知标识保留原值。 */
internal fun pluginDisplayNameRes(id: String): Int? = when (id) {
    BuiltInPluginIds.CORE -> R.string.dusk_debug_text_plugin_name_core
    BuiltInPluginIds.LOGGING -> R.string.dusk_debug_text_plugin_name_logging
    BuiltInPluginIds.CRASH -> R.string.dusk_debug_text_plugin_name_crash
    BuiltInPluginIds.NETWORK -> R.string.dusk_debug_text_plugin_name_network
    BuiltInPluginIds.STORAGE -> R.string.dusk_debug_text_plugin_name_storage
    BuiltInPluginIds.WEBVIEW -> R.string.dusk_debug_text_plugin_name_webview
    BuiltInPluginIds.WORK -> R.string.dusk_debug_text_plugin_name_work
    BuiltInPluginIds.NAVIGATION -> R.string.dusk_debug_text_plugin_name_navigation
    BuiltInPluginIds.AUTH -> R.string.dusk_debug_text_plugin_name_auth
    BuiltInPluginIds.MEDIA -> R.string.dusk_debug_text_plugin_name_media
    BuiltInPluginIds.CAMERA -> R.string.dusk_debug_text_plugin_name_camera
    BuiltInPluginIds.TELEMETRY -> R.string.dusk_debug_text_plugin_name_telemetry
    BuiltInPluginIds.PUSH -> R.string.dusk_debug_text_plugin_name_push
    BuiltInPluginIds.DEBUG -> R.string.dusk_debug_text_plugin_name_debug
    else -> null
}

internal fun pluginDisplayName(id: String, resources: Resources): String =
    pluginDisplayNameRes(id)?.let(resources::getString) ?: id.take(128)
