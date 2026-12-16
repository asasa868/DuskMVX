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
import com.lzq.dusk.ui.token.DuskTypography

/** 亮色品牌配色。 */
val DuskLightColorScheme = lightColorScheme(
    primary = Color(0xFF17685F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7EDE5),
    onPrimaryContainer = Color(0xFF123C34),
    secondary = Color(0xFF46675C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EBE4),
    onSecondaryContainer = Color(0xFF263E34),
    tertiary = Color(0xFF7A5735),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF1E3D1),
    onTertiaryContainer = Color(0xFF503B22),
    background = Color(0xFFF3F6F5),
    onBackground = Color(0xFF192A27),
    surface = Color(0xFFFCFDFC),
    onSurface = Color(0xFF192A27),
    surfaceVariant = Color(0xFFE6EDE9),
    onSurfaceVariant = Color(0xFF4B605A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAF8),
    surfaceContainer = Color(0xFFEDF2EE),
    surfaceContainerHigh = Color(0xFFE6EDE8),
    surfaceContainerHighest = Color(0xFFDDE7E0),
    outline = Color(0xFF6C8078),
    outlineVariant = Color(0xFFD5E0D9),
    surfaceTint = Color(0xFF17685F),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

/** 暗色品牌配色。 */
val DuskDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA0D5C8),
    onPrimary = Color(0xFF073A30),
    primaryContainer = Color(0xFF244D42),
    onPrimaryContainer = Color(0xFFD7EDE5),
    secondary = Color(0xFFB4CDBE),
    onSecondary = Color(0xFF213A2E),
    secondaryContainer = Color(0xFF30483C),
    onSecondaryContainer = Color(0xFFD8E9DD),
    tertiary = Color(0xFFE5C29C),
    onTertiary = Color(0xFF432C13),
    tertiaryContainer = Color(0xFF594126),
    onTertiaryContainer = Color(0xFFF5DFC5),
    background = Color(0xFF101716),
    onBackground = Color(0xFFE3EDE8),
    surface = Color(0xFF18201E),
    onSurface = Color(0xFFE3EDE8),
    surfaceVariant = Color(0xFF35473F),
    onSurfaceVariant = Color(0xFFB5C7BF),
    surfaceContainerLowest = Color(0xFF0C1210),
    surfaceContainerLow = Color(0xFF141D19),
    surfaceContainer = Color(0xFF1D2822),
    surfaceContainerHigh = Color(0xFF26332B),
    surfaceContainerHighest = Color(0xFF304036),
    outline = Color(0xFF8A9F93),
    outlineVariant = Color(0xFF3C4E43),
    surfaceTint = Color(0xFFA0D5C8),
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
    DuskThemeContent(duskColorScheme(darkTheme), content)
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
