/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:30
 * @version 2.2.0
 * @description: 主题与语言外观控制中心
 *
 * 只维护宿主意图（跟随系统 / 明 / 暗）与语言偏好两类状态，不引入 `AppCompatDelegate`。
 * 逐应用语言在 API 33 及以上写入官方 `LocaleManager`；持久化由核心包自带的
 * `SharedPreferences` 完成，进程重建后在 `attach` 阶段恢复。API 26–32 没有系统级逐应用语言，
 * 由进程默认语言与 `DuskAppTheme` 的本地化上下文生效，行为与 2.1.0 保持一致。
 */
package com.lzq.dusk.core.system

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import androidx.core.content.edit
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
    private val appLocalesFlow = MutableStateFlow(normalizeTags(listOfNotNull(initialLocaleTag)))
    private val localeFlow = MutableStateFlow(appLocalesFlow.value.firstOrNull())
    private val systemDarkFlow = MutableStateFlow(false)
    private val systemLocaleFlow = MutableStateFlow(Locale.getDefault().toLanguageTag())

    /** 宿主期望的主题模式。 */
    @get:AnyThread
    val themeMode: StateFlow<DuskThemeMode> = themeFlow.asStateFlow()

    /** 宿主期望的语言列表，空列表表示跟随系统；第一个元素是界面主语言。 */
    @get:AnyThread
    val appLocales: StateFlow<List<String>> = appLocalesFlow.asStateFlow()

    /** 主语言标签，空值表示跟随系统；等价于 [appLocales] 的第一个元素。 */
    @get:AnyThread
    val localeTag: StateFlow<String?> = localeFlow.asStateFlow()

    /** 系统当前是否处于深色模式，供界面层在跟随系统时决定配色。 */
    @get:AnyThread
    val systemDark: StateFlow<Boolean> = systemDarkFlow.asStateFlow()

    /** 系统当前语言标签。 */
    @get:AnyThread
    val systemLocaleTag: StateFlow<String> = systemLocaleFlow.asStateFlow()

    @Volatile
    private var application: Application? = null

    /** 未设置逐应用语言时的系统默认语言，清空偏好后用它恢复 `Locale.setDefault`。 */
    @Volatile
    private var systemDefaultTag: String? = null

    /**
     * 绑定宿主应用，绑定后恢复持久化的语言偏好并同步系统逐应用语言。
     *
     * 只做内存与 `SharedPreferences` 读写，不阻塞主线程，也不触发界面重建。
     */
    internal fun attach(application: Application) {
        this.application = application
        systemDarkFlow.value = (application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        // 设备系统默认语言优先从系统资源配置读取，避免 API 33+ 把应用覆盖语言误当成系统默认语言。
        val systemTag = readDeviceSystemLocaleTag(application)
        systemLocaleFlow.value = systemTag
        systemDefaultTag = systemTag
        // 没有任何语言偏好时保持宿主进程现有的默认语言，只在需要恢复或清理偏好时才改写。
        restoredLocales(application)?.let { applyLocales(it, application, persist = false) }
    }

    /** 解绑宿主应用，回滚时调用。 */
    internal fun detach() {
        application = null
    }

    /** 设置主题模式，仅记录宿主意图，实际配色由界面层读取。 */
    @MainThread
    fun setThemeMode(mode: DuskThemeMode) {
        themeFlow.value = mode
    }

    /**
     * 设置逐应用语言。
     *
     * @param tag BCP 47 语言标签；传空值表示恢复跟随系统。
     */
    @MainThread
    fun setLocale(tag: String?) {
        setAppLocales(if (tag.isNullOrBlank()) emptyList() else listOf(tag))
    }

    /**
     * 设置逐应用语言列表。
     *
     * 第一个元素是界面主语言；API 33 及以上会把整个列表写入 `LocaleManager`，
     * 低版本只用第一个元素设置进程默认语言，其余语言由界面层的本地化上下文处理。
     *
     * @param tags BCP 47 语言标签列表；空列表表示恢复跟随系统。
     */
    @MainThread
    fun setAppLocales(tags: List<String>) {
        val normalized = normalizeTags(tags)
        val host = application
        applyLocales(normalized, host, persist = host != null)
    }

    /**
     * 同步系统配置变化。
     *
     * 只更新「系统当前状态」，不改写宿主显式设置的主题模式与语言偏好。
     * 系统默认语言始终跟随系统更新：自定义语言期间系统语言也可能变化，
     * 清空偏好时必须恢复到最新的系统语言，而不是设置自定义语言之前的旧值。
     */
    @MainThread
    fun onConfigurationChanged(configuration: Configuration) {
        systemDarkFlow.value = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val current = configuration.locales.takeIf { it.size() > 0 }?.get(0) ?: return
        val tag = normalizeTags(listOf(current.toLanguageTag())).firstOrNull() ?: return
        val override = appLocalesFlow.value.firstOrNull()
        if (override == null) {
            // 跟随系统时同步进程默认语言，避免系统语言变化后 Locale.setDefault 停留在旧值。
            systemLocaleFlow.value = tag
            systemDefaultTag = tag
            Locale.setDefault(Locale.forLanguageTag(tag))
        } else if (tag != override) {
            // 应用语言覆盖期间收到的配置通常仍是覆盖值，只有不同于覆盖值时才视为系统默认语言变化。
            systemLocaleFlow.value = tag
            systemDefaultTag = tag
        }
    }

    /** 恢复初始状态，供容器重置时保证测试隔离。 */
    internal fun reset() {
        themeFlow.value = DuskThemeMode.SYSTEM
        appLocalesFlow.value = emptyList()
        localeFlow.value = null
        systemDarkFlow.value = false
        systemLocaleFlow.value = Locale.getDefault().toLanguageTag()
        systemDefaultTag = null
        application = null
    }

    private fun applyLocales(tags: List<String>, host: Application?, persist: Boolean) {
        appLocalesFlow.value = tags
        localeFlow.value = tags.firstOrNull()
        if (host != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val _ = runCatching {
                val manager = host.getSystemService(LocaleManager::class.java)
                val target = tags.joinToString(SEPARATOR)
                // 与系统现值相同时跳过写入，避免冷启动恢复触发多余的语言变更重建。
                if (manager != null && manager.applicationLocales.toLanguageTags() != target) {
                    manager.applicationLocales =
                        if (tags.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(target)
                }
            }
        }
        Locale.setDefault(tags.firstOrNull()?.let(Locale::forLanguageTag) ?: systemDefaultLocale())
        if (persist && host != null) persistTags(host, tags)
    }

    private fun systemDefaultLocale(): Locale =
        (systemDefaultTag ?: systemLocaleFlow.value).takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag)
            ?: Locale.getDefault()

    /**
     * 计算绑定时要恢复的语言偏好。
     *
     * @return 空值表示没有任何偏好需要恢复或清理；非空列表（可为空列表）表示需要显式应用到进程与系统。
     */
    private fun restoredLocales(host: Application): List<String>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val systemLocales = readSystemLocales(host)
            if (systemLocales.isNotEmpty()) return systemLocales
            if (readPersistedTags(host).isNotEmpty()) {
                // 系统侧逐应用语言已被清空（用户在系统设置恢复跟随系统），以系统为准并清理过期本地偏好。
                persistTags(host, emptyList())
                return emptyList()
            }
            return appLocalesFlow.value.ifEmpty { null }
        }
        return readPersistedTags(host).ifEmpty { appLocalesFlow.value }.ifEmpty { null }
    }

    /** 读取设备系统默认语言；API 33+ 应用资源配置可能已被逐应用语言覆盖，不能直接采信。 */
    private fun readDeviceSystemLocaleTag(host: Application): String {
        val systemLocales = runCatching { Resources.getSystem().configuration.locales }.getOrNull()
        val systemTag = systemLocales?.takeIf { it.size() > 0 }?.get(0)?.toLanguageTag()
        if (!systemTag.isNullOrBlank()) return systemTag
        val hostTag = host.resources.configuration.locales.takeIf { it.size() > 0 }?.get(0)?.toLanguageTag()
        if (!hostTag.isNullOrBlank()) return hostTag
        return Locale.getDefault().toLanguageTag()
    }

    private fun readPersistedTags(host: Application): List<String> =
        preferences(host).getString(KEY_APP_LOCALES, null)?.split(SEPARATOR)?.let(::normalizeTags).orEmpty()

    /**
     * 读取系统侧的逐应用语言。
     *
     * 33 及以上系统会独立保存应用语言：即使本框架的偏好被清空，系统仍可能带着旧值启动。
     * 此时以系统值为准，保证 `appLocales` 与用户实际看到的语言一致。
     */
    private fun readSystemLocales(host: Application): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyList()
        return runCatching {
            host.getSystemService(LocaleManager::class.java)?.applicationLocales
                ?.toLanguageTags()?.split(SEPARATOR)?.let(::normalizeTags).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun persistTags(host: Application, tags: List<String>) {
        val _ = runCatching {
            preferences(host).edit {
                putString(KEY_APP_LOCALES, tags.joinToString(SEPARATOR))
            }
        }
    }

    private fun preferences(host: Application) =
        host.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFERENCES_NAME = "dusk.appearance"
        const val KEY_APP_LOCALES = "app_locales"
        const val SEPARATOR = ","

        /** 规范化标签：去空白、下划线转连字符、丢弃非法项并去重。 */
        fun normalizeTags(tags: List<String>): List<String> = tags.mapNotNull { raw ->
            val candidate = raw.trim().replace('_', '-')
            if (candidate.isEmpty()) return@mapNotNull null
            val locale = Locale.forLanguageTag(candidate)
            val language = locale.language
            if (language.isEmpty() || language == "und") null else locale.toLanguageTag()
        }.distinct()
    }
}
