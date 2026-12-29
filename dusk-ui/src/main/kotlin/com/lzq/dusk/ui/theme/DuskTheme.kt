/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 10:00
 * @version 2.10.0
 * @description: UI 主题与主库外观集成的入口
 *
 * 默认采用中性系统色板并保持亮暗与高对比可读；语言、RTL 与主题模式解析仍由主库 `DuskAppTheme` 负责，
 * 宿主只需在根组合处调用一次 `DuskUiTheme`。
 */
package com.lzq.dusk.ui.theme

import androidx.annotation.UiThread
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import com.lzq.dusk.compose.theme.DuskAppTheme
import com.lzq.dusk.compose.theme.resolveDuskDark
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.ui.DuskThemeMode

/** 默认亮色系统配色，保持中性表面、清晰层次与可主题化能力。 */
val DuskLightColorScheme = lightColorScheme(
    primary = Color(0xFF0B6FD2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF082D55),
    inversePrimary = Color(0xFF86BFFF),
    secondary = Color(0xFF5B6675),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8EBF0),
    onSecondaryContainer = Color(0xFF20252C),
    tertiary = Color(0xFF8A5A44),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE6DB),
    onTertiaryContainer = Color(0xFF382014),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF1C1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF636366),
    inverseSurface = Color(0xFF2C2C2E),
    inverseOnSurface = Color(0xFFF2F2F7),
    error = Color(0xFFD92D20),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE1DE),
    onErrorContainer = Color(0xFF520A04),
    outline = Color(0xFF7C7C82),
    outlineVariant = Color(0xFFD1D1D6),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F8FA),
    surfaceContainerLowest = Color.White,
    surfaceContainer = Color(0xFFF2F2F7),
    surfaceContainerHigh = Color(0xFFE9E9EE),
    surfaceContainerHighest = Color(0xFFDEDEE3),
    surfaceDim = Color(0xFFD8D8DD),
    surfaceTint = Color(0xFF0B6FD2),
    primaryFixed = Color(0xFFDCEBFF),
    primaryFixedDim = Color(0xFF9CCBFF),
    onPrimaryFixed = Color(0xFF082D55),
    onPrimaryFixedVariant = Color(0xFF1D4E82),
    secondaryFixed = Color(0xFFE8EBF0),
    secondaryFixedDim = Color(0xFFC4CCD8),
    onSecondaryFixed = Color(0xFF20252C),
    onSecondaryFixedVariant = Color(0xFF404955),
    tertiaryFixed = Color(0xFFFFE6DB),
    tertiaryFixedDim = Color(0xFFEAB8A2),
    onTertiaryFixed = Color(0xFF382014),
    onTertiaryFixedVariant = Color(0xFF643E2D),
)

/** 默认暗色系统配色，维持深色分组表面与柔和层级。 */
val DuskDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CC0FF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF0B3E66),
    onPrimaryContainer = Color(0xFFDCEBFF),
    inversePrimary = Color(0xFF0B6FD2),
    secondary = Color(0xFFBCC5D2),
    onSecondary = Color(0xFF27313D),
    secondaryContainer = Color(0xFF37414D),
    onSecondaryContainer = Color(0xFFE8EBF0),
    tertiary = Color(0xFFF1B69A),
    onTertiary = Color(0xFF4E2413),
    tertiaryContainer = Color(0xFF653823),
    onTertiaryContainer = Color(0xFFFFE6DB),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F7),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF2F2F7),
    surfaceVariant = Color(0xFF3A3A3C),
    onSurfaceVariant = Color(0xFFC7C7CC),
    inverseSurface = Color(0xFFF2F2F7),
    inverseOnSurface = Color(0xFF1C1C1E),
    error = Color(0xFFFF7A70),
    onError = Color(0xFF5A1109),
    errorContainer = Color(0xFF8E1B14),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF48484A),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3A3A3C),
    surfaceContainerLowest = Color(0xFF0B0B0C),
    surfaceContainerLow = Color(0xFF141416),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    surfaceDim = Color(0xFF000000),
    surfaceTint = Color(0xFF7CC0FF),
    primaryFixed = Color(0xFFDCEBFF),
    primaryFixedDim = Color(0xFF9CCBFF),
    onPrimaryFixed = Color(0xFF082D55),
    onPrimaryFixedVariant = Color(0xFF1D4E82),
    secondaryFixed = Color(0xFFE8EBF0),
    secondaryFixedDim = Color(0xFFC4CCD8),
    onSecondaryFixed = Color(0xFF20252C),
    onSecondaryFixedVariant = Color(0xFF404955),
    tertiaryFixed = Color(0xFFFFE6DB),
    tertiaryFixedDim = Color(0xFFEAB8A2),
    onTertiaryFixed = Color(0xFF382014),
    onTertiaryFixedVariant = Color(0xFF643E2D),
)

/**
 * 应用 UI 配色与形状，跟随系统深色状态。
 *
 * @param darkTheme 是否使用暗色配色，默认跟随系统。
 * @param content 页面内容。
 */
@UiThread
@Composable
fun DuskTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    DuskRuntimeTheme(LocalDuskSkin.current ?: DuskSkins.Neutral, darkTheme, content = content)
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
@UiThread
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
