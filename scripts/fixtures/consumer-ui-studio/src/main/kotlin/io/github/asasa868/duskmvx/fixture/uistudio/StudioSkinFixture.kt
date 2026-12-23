/**
 * @projectName io.github.asasa868.duskmvx.fixture.uistudio
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 12:20"
 * @version 2.11.0
 * @description 两套完整自定义皮肤
 *
 * 仅消费公开 UI API，作为独立非阅读场景验证。
 */
package io.github.asasa868.duskmvx.fixture.uistudio

import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.token.*

/** 工作台固定皮肤，所有结构令牌类别均有显式差异。 */
object StudioSkinFixture {
    val Light = lightColorScheme(
        primary = Color(0xFF5836A8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEADDFF),
        onPrimaryContainer = Color(0xFF241146),
        inversePrimary = Color(0xFFCAB6FF),
        secondary = Color(0xFF635277),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDDEFA),
        onSecondaryContainer = Color(0xFF291B39),
        tertiary = Color(0xFF75502A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFE2BA),
        onTertiaryContainer = Color(0xFF2A1700),
        background = Color(0xFFFFF9ED),
        onBackground = Color(0xFF241C32),
        surface = Color(0xFFFFF9ED),
        onSurface = Color(0xFF241C32),
        surfaceVariant = Color(0xFFEADFF1),
        onSurfaceVariant = Color(0xFF51445F),
        inverseSurface = Color(0xFF30263D),
        inverseOnSurface = Color(0xFFF5EDFF),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        outline = Color(0xFF796A87),
        outlineVariant = Color(0xFFCDBFD8),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFCF5),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF4E8),
        surfaceContainer = Color(0xFFF4ECDD),
        surfaceContainerHigh = Color(0xFFEDE3D4),
        surfaceContainerHighest = Color(0xFFE4D9CB),
        surfaceDim = Color(0xFFDDD1C0),
        surfaceTint = Color(0xFF5836A8),
        primaryFixed = Color(0xFFEADDFF),
        primaryFixedDim = Color(0xFFCAB6FF),
        onPrimaryFixed = Color(0xFF241146),
        onPrimaryFixedVariant = Color(0xFF43208B),
        secondaryFixed = Color(0xFFEDDEFA),
        secondaryFixedDim = Color(0xFFD1BDE3),
        onSecondaryFixed = Color(0xFF291B39),
        onSecondaryFixedVariant = Color(0xFF50405F),
        tertiaryFixed = Color(0xFFFFE2BA),
        tertiaryFixedDim = Color(0xFFE8BF91),
        onTertiaryFixed = Color(0xFF2A1700),
        onTertiaryFixedVariant = Color(0xFF61401E),
    )
    val Dark = darkColorScheme(
        primary = Color(0xFFCAB6FF),
        onPrimary = Color(0xFF241146),
        primaryContainer = Color(0xFF43208B),
        onPrimaryContainer = Color(0xFFEADDFF),
        inversePrimary = Color(0xFF5836A8),
        secondary = Color(0xFFD1BDE3),
        onSecondary = Color(0xFF291B39),
        secondaryContainer = Color(0xFF50405F),
        onSecondaryContainer = Color(0xFFEDDEFA),
        tertiary = Color(0xFFE8BF91),
        onTertiary = Color(0xFF2A1700),
        tertiaryContainer = Color(0xFF61401E),
        onTertiaryContainer = Color(0xFFFFE2BA),
        background = Color(0xFF17121E),
        onBackground = Color(0xFFF5EDFF),
        surface = Color(0xFF211B2B),
        onSurface = Color(0xFFF5EDFF),
        surfaceVariant = Color(0xFF4A3E58),
        onSurfaceVariant = Color(0xFFD0C0DC),
        inverseSurface = Color(0xFFF5EDFF),
        inverseOnSurface = Color(0xFF30263D),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFFA38EB2),
        outlineVariant = Color(0xFF4D3F59),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF4A3E58),
        surfaceContainerLowest = Color(0xFF100C16),
        surfaceContainerLow = Color(0xFF1B1523),
        surfaceContainer = Color(0xFF211B2B),
        surfaceContainerHigh = Color(0xFF2C2437),
        surfaceContainerHighest = Color(0xFF372E43),
        surfaceDim = Color(0xFF17121E),
        surfaceTint = Color(0xFFCAB6FF),
        primaryFixed = Color(0xFFEADDFF),
        primaryFixedDim = Color(0xFFCAB6FF),
        onPrimaryFixed = Color(0xFF241146),
        onPrimaryFixedVariant = Color(0xFF43208B),
        secondaryFixed = Color(0xFFEDDEFA),
        secondaryFixedDim = Color(0xFFD1BDE3),
        onSecondaryFixed = Color(0xFF291B39),
        onSecondaryFixedVariant = Color(0xFF50405F),
        tertiaryFixed = Color(0xFFFFE2BA),
        tertiaryFixedDim = Color(0xFFE8BF91),
        onTertiaryFixed = Color(0xFF2A1700),
        onTertiaryFixedVariant = Color(0xFF61401E),
    )

    private val font = DuskFontToken.Named("studio-sans", "Roboto", FontFamily.SansSerif)
    private fun text(size: Int, expanded: Boolean) = DuskTextToken((size + if (expanded) 2 else 0).sp,
        (size + if (expanded) 10 else 6).sp, if (expanded) 700 else 500, if (expanded) 0.5.sp else (-0.25).sp, font)
    private fun typography(expanded: Boolean) = DuskTypographyTokens(
        displayLarge = text(40, expanded),
        displayLargeEmphasized = text(41, expanded),
        displayMedium = text(36, expanded),
        displayMediumEmphasized = text(37, expanded),
        displaySmall = text(32, expanded),
        displaySmallEmphasized = text(33, expanded),
        headlineLarge = text(28, expanded),
        headlineLargeEmphasized = text(29, expanded),
        headlineMedium = text(24, expanded),
        headlineMediumEmphasized = text(25, expanded),
        headlineSmall = text(22, expanded),
        headlineSmallEmphasized = text(23, expanded),
        titleLarge = text(21, expanded),
        titleLargeEmphasized = text(22, expanded),
        titleMedium = text(18, expanded),
        titleMediumEmphasized = text(19, expanded),
        titleSmall = text(16, expanded),
        titleSmallEmphasized = text(17, expanded),
        bodyLarge = text(16, expanded),
        bodyLargeEmphasized = text(17, expanded),
        bodyMedium = text(14, expanded),
        bodyMediumEmphasized = text(15, expanded),
        bodySmall = text(12, expanded),
        bodySmallEmphasized = text(13, expanded),
        labelLarge = text(14, expanded),
        labelLargeEmphasized = text(15, expanded),
        labelMedium = text(12, expanded),
        labelMediumEmphasized = text(13, expanded),
        labelSmall = text(11, expanded),
        labelSmallEmphasized = text(12, expanded),
    )
    /** 紧凑紫色皮肤，用于独立导出基线。 */
    val Compact = DuskSkin("studio-compact", Light, Dark, DuskTokenSet(
        shapes = DuskShapeTokens(2.dp, 4.dp, 8.dp, 12.dp, 16.dp),
        spacing = DuskSpacingTokens(0.dp, 2.dp, 6.dp, 10.dp, 14.dp, 20.dp, 28.dp, 40.dp),
        density = DuskDensityTokens(24.dp, 36.dp, 40.dp, 56.dp, 12.dp, 10.dp),
        typography = typography(false),
        motion = DuskMotionTokens(DuskSpringToken(0.5f, 120f), DuskSpringToken(0.6f, 160f),
            DuskSpringToken(0.7f, 200f), DuskSpringToken(0.8f, 240f), 0, 300, 600,
            DuskBezierToken(0.2f, 0f, 0.8f, 1f), DuskBezierToken(0.1f, -0.2f, 0.9f, 1.2f)),
        glass = DuskGlassTokens(
            clear = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 0.dp),
            frosted = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 4.dp),
            tinted = DuskGlassMaterialTokens(DuskGlassBase.PRIMARY, 1f, 1f, 6.dp),
            thick = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 12.dp),
            rimLightAlpha = 0.5f, rimDarkAlpha = 0.25f, rimHighContrastAlpha = 0.75f,
            shadeLightAlpha = 0.125f, shadeDarkAlpha = 0.5f, highlightWhiteAlpha = 0f, highlightBlackAlpha = 0f,
            blurRadius = 12.dp, edgeWidth = 2.dp, pressScale = 1.08f),
    ))
    /** 宽松暖色皮肤，改变所有令牌类别。 */
    val Spacious = DuskSkin("studio-spacious",
        Light.copy(primary = Color(0xFF913B18), onPrimary = Color.White, surface = Color(0xFFFFF5E5), background = Color(0xFFFFEBD4)),
        Dark.copy(primary = Color(0xFFFFB68F), onPrimary = Color(0xFF351400), surface = Color(0xFF2C2017), background = Color(0xFF1B120D)),
        DuskTokenSet(
            shapes = DuskShapeTokens(12.dp, 18.dp, 28.dp, 36.dp, 48.dp),
            spacing = DuskSpacingTokens(0.dp, 6.dp, 12.dp, 18.dp, 24.dp, 32.dp, 44.dp, 56.dp),
            density = DuskDensityTokens(40.dp, 52.dp, 60.dp, 80.dp, 28.dp, 24.dp),
            typography = typography(true),
            motion = DuskMotionTokens(DuskSpringToken(1f, 900f), DuskSpringToken(1f, 800f), DuskSpringToken(1f, 700f), DuskSpringToken(1f, 600f),
                100, 200, 400, DuskBezierToken(0.4f, 0f, 0.2f, 1f), DuskBezierToken(0.2f, 0f, 0f, 1f)),
            glass = DuskGlassTokens(clear = DuskGlassMaterialTokens(DuskGlassBase.PRIMARY, 1f, 1f, 8.dp),
                frosted = DuskGlassMaterialTokens(DuskGlassBase.PRIMARY, 1f, 1f, 10.dp),
                tinted = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 12.dp),
                thick = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 16.dp),
                blurRadius = 24.dp, edgeWidth = 3.dp, pressScale = 1.02f),
        ))
}

