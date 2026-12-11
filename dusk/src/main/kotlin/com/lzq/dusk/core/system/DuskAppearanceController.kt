/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:30
 * @version 2.0.0
 * @description: 主题与语言外观控制中心
 *
 * 只维护宿主意图（跟随系统 / 明 / 暗）与语言标签两类状态，不引入 `AppCompatDelegate`；
 * 逐应用语言在 API 33 及以上走官方 `LocaleManager`，低版本退化到进程默认语言。
 */
package com.lzq.dusk.core.system

import android.app.Application
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import com.lzq.dusk.core.ui.DuskThemeMode

/**
 * 全局外观状态控制器。
 *
 * @param initialThemeMode 宿主期望的主题模式，默认跟随系统。
 * @param initialLocaleTag 宿主期望的 BCP 47 语言标签，空值表示跟随系统。
 */
class DuskAppearanceController(
    initialThemeMode: DuskThemeMode = DuskThemeMode.SYSTEM,
    initialLocaleTag: String? = null,
) {
    private val themeFlow = MutableStateFlow(initialThemeMode)
    private val localeFlow = MutableStateFlow(initialLocaleTag)
    private val systemDarkFlow = MutableStateFlow(false)
    private val systemLocaleFlow = MutableStateFlow(Locale.getDefault().toLanguageTag())

    /** 宿主期望的主题模式。 */
    val themeMode: StateFlow<DuskThemeMode> = themeFlow.asStateFlow()

    /** 宿主期望的语言标签，空值表示跟随系统。 */
    val localeTag: StateFlow<String?> = localeFlow.asStateFlow()

    /** 系统当前是否处于深色模式，供界面层在跟随系统时决定配色。 */
    val systemDark: StateFlow<Boolean> = systemDarkFlow.asStateFlow()

    /** 系统当前语言标签。 */
    val systemLocaleTag: StateFlow<String> = systemLocaleFlow.asStateFlow()

    @Volatile
    private var application: Application? = null

    /** 绑定宿主应用，绑定后才能通过官方接口写入逐应用语言。 */
    internal fun attach(application: Application) {
        this.application = application
        systemDarkFlow.value = (application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        systemLocaleFlow.value = application.resources.configuration.locales.takeIf { it.size() > 0 }?.get(0)
            ?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
    }

    /** 解绑宿主应用，回滚时调用。 */
    internal fun detach() {
        application = null
    }

    /** 设置主题模式，仅记录宿主意图，实际配色由界面层读取。 */
    fun setThemeMode(mode: DuskThemeMode) {
        themeFlow.value = mode
    }

    /**
     * 设置逐应用语言。
     *
     * @param tag BCP 47 语言标签；传空值表示恢复跟随系统。
     */
    fun setLocale(tag: String?) {
        localeFlow.value = tag
        val target = tag?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
        val host = application
        if (host != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val manager = host.getSystemService(android.app.LocaleManager::class.java)
                manager?.applicationLocales =
                    if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            }
        }
        Locale.setDefault(target)
    }

    /**
     * 同步系统配置变化。
     *
     * 只更新「系统当前状态」，不改写宿主显式设置的主题模式与语言标签。
     */
    fun onConfigurationChanged(configuration: Configuration) {
        systemDarkFlow.value = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val current = configuration.locales.takeIf { it.size() > 0 }?.get(0)
        if (current != null) systemLocaleFlow.value = current.toLanguageTag()
    }

    /** 恢复初始状态，供容器重置时保证测试隔离。 */
    internal fun reset() {
        themeFlow.value = DuskThemeMode.SYSTEM
        localeFlow.value = null
        systemDarkFlow.value = false
        systemLocaleFlow.value = Locale.getDefault().toLanguageTag()
        application = null
    }
}
