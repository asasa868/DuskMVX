/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:24
 * @version 2.0.0
 * @description: 跟随全局主题与语言的 Material 3 主题
 *
 * 只读取 `DuskAppearanceController` 的意图状态，不直接操作 `AppCompatDelegate`；
 * 主题模式与语言标签变化会触发重组，页面无需自行监听系统广播。
 */
package com.lzq.dusk.compose.theme

import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.ui.DuskThemeMode
import java.util.Locale

/**
 * 把主题模式与系统深色状态解析为最终是否使用深色配色。
 *
 * @param themeMode 宿主期望的主题模式。
 * @param systemDark 系统当前是否深色。
 */
@AnyThread
fun resolveDuskDark(themeMode: DuskThemeMode, systemDark: Boolean): Boolean = when (themeMode) {
    DuskThemeMode.SYSTEM -> systemDark
    DuskThemeMode.LIGHT -> false
    DuskThemeMode.DARK -> true
}

/**
 * 全局主题包装。
 *
 * @param themeMode 主题模式，默认跟随容器状态。
 * @param systemDark 系统深色状态，默认跟随容器状态。
 * @param localeTag 语言标签，空值表示跟随系统。
 * @param content 页面内容。
 */
@UiThread
@Composable
fun DuskAppTheme(
    themeMode: DuskThemeMode = DuskContainer.current().appearanceController.themeMode
        .collectAsStateWithLifecycle().value,
    systemDark: Boolean = DuskContainer.current().appearanceController.systemDark
        .collectAsStateWithLifecycle().value,
    localeTag: String? = DuskContainer.current().appearanceController.localeTag
        .collectAsStateWithLifecycle().value,
    content: @Composable () -> Unit,
) {
    val dark = resolveDuskDark(themeMode, systemDark)
    val context = LocalContext.current
    val currentResources = LocalResources.current
    val currentConfiguration = LocalConfiguration.current
    val locale = localeTag?.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag)
    val localizedConfiguration = remember(currentConfiguration, locale) {
        if (locale == null) null else Configuration(currentConfiguration).apply { setLocale(locale) }
    }
    val localizedResources = remember(context, currentResources, localizedConfiguration) {
        localizedConfiguration?.let { context.createConfigurationContext(it).resources } ?: currentResources
    }
    // 未显式设置语言时保持环境默认方向；显式语言则按标签解析，RTL 语言随 appLocales 自动镜像。
    val layoutDirection = resolveDuskLayoutDirection(localeTag)
    // 只替换资源与配置值，不动 LocalContext：配置上下文不再包装 Activity，
    // 覆盖 LocalContext 会让 ActivityResult 注册表等活动级 owner 查不到。
    CompositionLocalProvider(
        LocalResources provides localizedResources,
        LocalConfiguration provides (localizedConfiguration ?: currentConfiguration),
        LocalLayoutDirection provides (layoutDirection ?: LocalLayoutDirection.current),
    ) {
        DuskThemeColors(dark, content)
    }
}

/**
 * 按语言标签解析 Compose 布局方向。
 *
 * 与平台共用 `TextUtils.getLayoutDirectionFromLocale`，避免自行维护 RTL 语言清单；
 * 返回 null 表示未显式设置语言（跟随系统），调用方不得覆盖环境默认方向。
 *
 * @param localeTag BCP 47 语言标签，空值或空白表示跟随系统。
 */
@AnyThread
internal fun resolveDuskLayoutDirection(localeTag: String?): LayoutDirection? {
    val tag = localeTag?.takeIf { it.isNotBlank() } ?: return null
    val platformDirection = TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(tag))
    return if (platformDirection == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
}

/** 只负责配色，语言上下文由调用处决定。 */
@UiThread
@Composable
private fun DuskThemeColors(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme(), content = content)
}
