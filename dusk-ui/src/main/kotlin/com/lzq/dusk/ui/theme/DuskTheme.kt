/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.5.0
 * @description: UI 主题与主库外观集成的入口
 *
 * 亮暗配色由本制品提供；语言、RTL 与主题模式解析仍由主库 `DuskAppTheme` 负责，
 * 宿主只需在根组合处调用一次 `DuskUiTheme`。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.compose.theme.DuskAppTheme
import com.lzq.dusk.compose.theme.resolveDuskDark
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.ui.token.DuskShapes

/** 亮色品牌配色。 */
val DuskLightColorScheme = lightColorScheme(
    primary = Color(0xFF1F6FEB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF06214A),
    secondary = Color(0xFF4C5C92),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE3E6ED),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

/** 暗色品牌配色。 */
val DuskDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA9C7FF),
    onPrimary = Color(0xFF003063),
    primaryContainer = Color(0xFF1B4A87),
    onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = Color(0xFFB6C4FA),
    onSecondary = Color(0xFF1D2B57),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF181A20),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6CF),
    outline = Color(0xFF8E9099),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

/**
 * 应用 UI 配色与形状，跟随系统深色状态。
 *
 * @param darkTheme 是否使用暗色配色，默认跟随系统。
 * @param content 页面内容。
 */
@Composable
fun DuskTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DuskDarkColorScheme else DuskLightColorScheme,
        shapes = DuskShapes.material,
        content = content,
    )
}

/**
 * 与主库外观控制中心集成的主题入口。
 *
 * 语言与布局方向沿用 `DuskAppTheme`，配色与形状由本制品覆盖；宿主只调用本函数即可。
 *
 * @param themeMode 主题模式，默认跟随容器中的外观状态。
 * @param systemDark 系统深色状态，默认跟随容器中的系统状态。
 * @param content 页面内容。
 */
@Composable
fun DuskUiTheme(
    themeMode: DuskThemeMode = DuskContainer.current().appearanceController.themeMode.collectAsState().value,
    systemDark: Boolean = DuskContainer.current().appearanceController.systemDark.collectAsState().value,
    content: @Composable () -> Unit,
) {
    DuskAppTheme(themeMode = themeMode, systemDark = systemDark) {
        DuskTheme(darkTheme = resolveDuskDark(themeMode, systemDark), content = content)
    }
}
