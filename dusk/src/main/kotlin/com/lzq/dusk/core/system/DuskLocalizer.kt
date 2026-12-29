/**
 * @projectName com.lzq.dusk.core.system
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:37
 * @version 2.8.0
 * @description 按界面资源的语言格式化数量、日期与数字
 *
 * 界面内直接传入当前主题提供的资源，界面外通过外观控制器获取同一语言的资源。
 * 格式化器按调用创建，避免跨线程共享可变状态或切换语言后复用旧格式。
 */
package com.lzq.dusk.core.system

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.AnyThread
import androidx.annotation.PluralsRes
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * 使用 [resources] 的首选语言，保留系统的资源回退与书写方向。
 * 界面重组时传入最新资源，避免持有已失效的语言配置。
 */
@AnyThread
class DuskLocalizer(private val resources: Resources) {
    private val locale: Locale
        get() = resources.configuration.locales[0] ?: Locale.getDefault()

    /**
     * 由系统按 [count] 选择 [id] 对应的复数分支，首个格式参数自动填入数量。
     * [args] 从第二个参数起依次填入，例如下载日期与文件大小，译文可按序号调整语序。
     * 找不到资源或参数不匹配时保留平台异常。
     */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        resources.getQuantityString(id, count, count, *args)

    /** 按当地分组符、小数点和默认精度展示 [value]，仅用于界面显示。 */
    fun number(value: Number): String = NumberFormat.getNumberInstance(locale).format(value)

    /** 把时间戳 [epochMillis] 换算为 [zone] 当地日期，再按 [style] 和资源语言排版。 */
    fun date(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        style: FormatStyle = FormatStyle.MEDIUM,
    ): String = DateTimeFormatter.ofLocalizedDate(style).withLocale(locale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(zone))
}

/**
 * 在界面外按当前应用语言列表创建格式化器。跟随系统时直接使用 [context] 的资源。
 * 更换应用语言后重新调用，配置副本会同步书写方向，不改动宿主上下文和进程语言。
 */
@AnyThread
fun DuskAppearanceController.localizer(context: Context): DuskLocalizer {
    val tags = appLocales.value
    if (tags.isEmpty()) return DuskLocalizer(context.resources)
    val configuration = Configuration(context.resources.configuration).apply {
        setLocales(LocaleList.forLanguageTags(tags.joinToString(",")))
    }
    return DuskLocalizer(context.createConfigurationContext(configuration).resources)
}
