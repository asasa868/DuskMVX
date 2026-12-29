/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 自定义皮肤与固定优先级解析
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.theme

import androidx.annotation.UiThread
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.compose.theme.DuskAppTheme
import com.lzq.dusk.core.ui.DuskThemeMode
import com.lzq.dusk.compose.theme.resolveDuskDark
import com.lzq.dusk.ui.token.*

/**
 * 可重复使用的不可变皮肤，颜色和令牌分别参与解析。
 * @param id 稳定的小写标识。
 * @param light 完整亮色方案。
 * @param dark 完整暗色方案。
 * @param tokens 整套结构令牌。
 * @throws IllegalArgumentException 标识、颜色角色或玻璃可读性不合法，或高对比度计算的底色透明时抛出。
 */
@Immutable
class DuskSkin(val id: String, val light: ColorScheme, val dark: ColorScheme, val tokens: DuskTokenSet = DuskTokenSet.Default) {
    init {
        requireDuskId(id)
        listOf("light" to light, "dark" to dark).forEach { (mode, scheme) ->
            duskColorRoles(scheme).forEach { (role, color) ->
                require(color.isSpecified && listOf(color.red, color.green, color.blue, color.alpha).all { it.isFinite() }) {
                    resolveDuskUiError(
                        null,
                        "dusk_ui_error_skin_dusk_color_missing_invalid",
                        role,
                        mode,
                    )
                }
                when (role) {
                    "surface", "background", "surfaceVariant", "primary", "primaryContainer", "secondaryContainer" ->
                        require(color.alpha == 1f) {
                            resolveDuskUiError(
                                null,
                                "dusk_ui_error_skin_color_opaque_required",
                                role,
                                mode,
                            )
                        }
                }
            }
            DuskGlassMaterial.entries.forEach { material ->
                resolveDuskGlassColors(material, scheme, false, tokens.glass)
                resolveDuskGlassColors(material, scheme, true, tokens.glass)
            }
        }
    }
}

/** 默认中性皮肤与确定性的品牌皮肤工厂。 */
object DuskSkins {
    /** 与既有中性默认逐项一致的皮肤。 */
    val Neutral = DuskSkin("neutral", DuskLightColorScheme, DuskDarkColorScheme)

    /**
     * 从种子色生成亮暗方案，复用中性皮肤的令牌。
     * @param id 稳定皮肤标识。
     * @param seed 品牌种子色。
     * @return 确定性的完整皮肤。
     * @throws IllegalArgumentException 标识非法或种子色未指定时抛出。
     */
    fun brand(id: String, seed: Color): DuskSkin {
        val palette = DuskBrandPalette(seed)
        return DuskSkin(id, palette.light, palette.dark, Neutral.tokens)
    }
}

internal val LocalDuskSkin = staticCompositionLocalOf<DuskSkin?> { null }
internal val LocalDuskResolvedTheme = staticCompositionLocalOf<DuskResolvedTheme?> { null }

internal data class DuskResolvedTheme(
    val skinId: String,
    val dark: Boolean,
    val colors: ColorScheme,
    val tokens: DuskTokenSet,
    val highContrast: Boolean,
    val reducedMotion: Boolean,
    val dynamicColorRequested: Boolean,
    val dynamicColorApplied: Boolean,
)

internal fun resolveDuskTheme(
    skin: DuskSkin,
    dark: Boolean,
    options: DuskThemeOptions = DuskThemeOptions(),
    policy: DuskGlassPolicy = DuskGlassPolicy(),
    systemHighContrast: Boolean = false,
    explicitReducedMotion: Boolean = false,
    systemReducedMotion: Boolean = false,
    dynamicScheme: ColorScheme? = null,
    consumeDynamic: Boolean = true,
    schemeOverride: ColorScheme? = null,
): DuskResolvedTheme {
    val applied = consumeDynamic && options.dynamicColor && dynamicScheme != null
    val selected = schemeOverride ?: if (applied) requireNotNull(dynamicScheme) else if (dark) skin.dark else skin.light
    val high = resolveDuskHighContrast(options, policy, systemHighContrast)
    return DuskResolvedTheme(skin.id, dark, resolveDuskContrast(selected, high), skin.tokens, high,
        explicitReducedMotion || systemReducedMotion, consumeDynamic && options.dynamicColor, applied)
}

internal fun resolveDuskContrast(scheme: ColorScheme, high: Boolean): ColorScheme = if (high) scheme.copy(
    onSurface = contrastInk(scheme.surface),
    onBackground = contrastInk(scheme.background),
    onSurfaceVariant = contrastInk(scheme.surfaceVariant),
    onPrimary = contrastInk(scheme.primary),
    onPrimaryContainer = contrastInk(scheme.primaryContainer),
    onSecondaryContainer = contrastInk(scheme.secondaryContainer),
) else scheme

private fun contrastInk(fill: Color): Color =
    if (duskContrast(fill, Color.Black) >= duskContrast(fill, Color.White)) Color.Black else Color.White

internal fun duskColorRoles(scheme: ColorScheme): Map<String, Color> = mapOf(
    "primary" to scheme.primary,
    "onPrimary" to scheme.onPrimary,
    "primaryContainer" to scheme.primaryContainer,
    "onPrimaryContainer" to scheme.onPrimaryContainer,
    "inversePrimary" to scheme.inversePrimary,
    "secondary" to scheme.secondary,
    "onSecondary" to scheme.onSecondary,
    "secondaryContainer" to scheme.secondaryContainer,
    "onSecondaryContainer" to scheme.onSecondaryContainer,
    "tertiary" to scheme.tertiary,
    "onTertiary" to scheme.onTertiary,
    "tertiaryContainer" to scheme.tertiaryContainer,
    "onTertiaryContainer" to scheme.onTertiaryContainer,
    "background" to scheme.background,
    "onBackground" to scheme.onBackground,
    "surface" to scheme.surface,
    "onSurface" to scheme.onSurface,
    "surfaceVariant" to scheme.surfaceVariant,
    "onSurfaceVariant" to scheme.onSurfaceVariant,
    "inverseSurface" to scheme.inverseSurface,
    "inverseOnSurface" to scheme.inverseOnSurface,
    "error" to scheme.error,
    "onError" to scheme.onError,
    "errorContainer" to scheme.errorContainer,
    "onErrorContainer" to scheme.onErrorContainer,
    "outline" to scheme.outline,
    "outlineVariant" to scheme.outlineVariant,
    "scrim" to scheme.scrim,
    "surfaceBright" to scheme.surfaceBright,
    "surfaceContainerLow" to scheme.surfaceContainerLow,
    "surfaceContainerLowest" to scheme.surfaceContainerLowest,
    "surfaceContainer" to scheme.surfaceContainer,
    "surfaceContainerHigh" to scheme.surfaceContainerHigh,
    "surfaceContainerHighest" to scheme.surfaceContainerHighest,
    "surfaceDim" to scheme.surfaceDim,
    "surfaceTint" to scheme.surfaceTint,
    "primaryFixed" to scheme.primaryFixed,
    "primaryFixedDim" to scheme.primaryFixedDim,
    "onPrimaryFixed" to scheme.onPrimaryFixed,
    "onPrimaryFixedVariant" to scheme.onPrimaryFixedVariant,
    "secondaryFixed" to scheme.secondaryFixed,
    "secondaryFixedDim" to scheme.secondaryFixedDim,
    "onSecondaryFixed" to scheme.onSecondaryFixed,
    "onSecondaryFixedVariant" to scheme.onSecondaryFixedVariant,
    "tertiaryFixed" to scheme.tertiaryFixed,
    "tertiaryFixedDim" to scheme.tertiaryFixedDim,
    "onTertiaryFixed" to scheme.onTertiaryFixed,
    "onTertiaryFixedVariant" to scheme.onTertiaryFixedVariant,
)

/**
 * 为子树应用皮肤，最近的显式皮肤作用域优先。
 * @param skin 完整皮肤。
 * @param darkTheme 是否选择暗色，默认跟随系统。
 * @param content 主题内容。
 */
@UiThread
@Composable
fun DuskSkinTheme(skin: DuskSkin, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDuskSkin provides skin) {
        DuskRuntimeTheme(skin, darkTheme, content = content)
    }
}

/**
 * 将皮肤与主库主题模式、语言及布局方向集成。
 * @param skin 完整皮肤。
 * @param themeMode 主题模式，默认读取容器外观状态。
 * @param systemDark 系统暗色状态，默认读取容器外观状态。
 * @param content 主题内容。
 */
@UiThread
@Composable
fun DuskUiSkinTheme(
    skin: DuskSkin,
    themeMode: DuskThemeMode = DuskContainer.current().appearanceController.themeMode.collectAsState().value,
    systemDark: Boolean = DuskContainer.current().appearanceController.systemDark.collectAsState().value,
    content: @Composable () -> Unit,
) {
    DuskAppTheme(themeMode = themeMode, systemDark = systemDark) {
        DuskSkinTheme(skin, resolveDuskDark(themeMode, systemDark), content)
    }
}

