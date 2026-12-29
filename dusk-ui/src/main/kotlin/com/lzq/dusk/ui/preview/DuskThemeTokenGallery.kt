/**
 * @projectName com.lzq.dusk.ui.preview
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 11:20"
 * @version 2.11.0
 * @description 分页令牌与中性组件画廊
 *
 * 所有演示从当前解析环境读取，并在有界画布内懒加载。
 */
package com.lzq.dusk.ui.preview

import androidx.annotation.UiThread
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.display.DuskCard
import com.lzq.dusk.ui.component.input.*
import com.lzq.dusk.ui.component.scaffold.DuskTabRow
import com.lzq.dusk.ui.page.DuskFormPageScaffold
import com.lzq.dusk.ui.page.DuskSettingsPageScaffold
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.theme.duskColorRoles
import com.lzq.dusk.ui.theme.export.designColor
import com.lzq.dusk.ui.token.*

@UiThread
@Composable
internal fun DuskThemeTokenGallery() {
    var page by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        DuskTabRow(
            listOf(
                stringResource(R.string.dusk_ui_text_preview_gallery_colors),
                stringResource(R.string.dusk_ui_text_preview_gallery_typography),
                stringResource(R.string.dusk_ui_text_preview_gallery_dimensions),
                stringResource(R.string.dusk_ui_text_preview_gallery_motion),
                stringResource(R.string.dusk_ui_text_preview_gallery_glass),
                stringResource(R.string.dusk_ui_text_preview_gallery_components),
                stringResource(R.string.dusk_ui_text_preview_gallery_forms),
                stringResource(R.string.dusk_ui_text_preview_gallery_settings),
            ),
            page,
            { page = it },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                0 -> ColorGallery()
                1 -> TypographyGallery()
                2 -> DimensionGallery()
                3 -> MotionGallery()
                4 -> GlassGallery()
                5 -> ComponentGallery()
                6 -> FormGallery()
                else -> SettingsGallery()
            }
        }
    }
}

@UiThread
@Composable
private fun ColorGallery() {
    val colors = duskColorRoles(MaterialTheme.colorScheme)
    val pairs = mapOf("primary" to "onPrimary", "primaryContainer" to "onPrimaryContainer",
        "secondary" to "onSecondary", "secondaryContainer" to "onSecondaryContainer",
        "tertiary" to "onTertiary", "tertiaryContainer" to "onTertiaryContainer",
        "surface" to "onSurface", "surfaceVariant" to "onSurfaceVariant",
        "background" to "onBackground", "inverseSurface" to "inverseOnSurface",
        "error" to "onError", "errorContainer" to "onErrorContainer",
        "primaryFixed" to "onPrimaryFixed", "primaryFixedDim" to "onPrimaryFixedVariant",
        "secondaryFixed" to "onSecondaryFixed", "secondaryFixedDim" to "onSecondaryFixedVariant",
        "tertiaryFixed" to "onTertiaryFixed", "tertiaryFixedDim" to "onTertiaryFixedVariant")
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-colors"), contentPadding = PaddingValues(duskThemeTokens().density.page),
        verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md)) {
        items(colors.toList(), key = { it.first }) { (id, color) ->
            Column(Modifier.fillMaxWidth().testTag("color-$id")) {
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(color)) {
                    pairs[id]?.let { ink -> DuskText("$id / $ink", color = colors.getValue(ink), modifier = Modifier.padding(8.dp)) }
                }
                DuskText("$id ${designColor(color)}")
            }
        }
    }
}

@UiThread
@Composable
private fun TypographyGallery() {
    val roles = duskThemeTokens().typography.roles
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-typography"), contentPadding = PaddingValues(duskThemeTokens().density.page)) {
        items(roles.toList(), key = { it.first }) { (id, token) ->
            Column(Modifier.padding(vertical = 8.dp)) {
                DuskText("$id · ${token.fontSize.value}sp / ${token.lineHeight.value}sp / ${token.fontWeight}")
                DuskText(stringResource(R.string.dusk_ui_text_preview_gallery_theme_typography_aa_0123), style = token.style())
            }
        }
    }
}

@UiThread
@Composable
private fun DimensionGallery() {
    val tokens = duskThemeTokens()
    val shapes = with(tokens.shapes) { listOf("extraSmall" to extraSmall, "small" to small, "medium" to medium, "large" to large, "extraLarge" to extraLarge) }
    val spacing = with(tokens.spacing) { listOf("none" to none, "xs" to xs, "sm" to sm, "md" to md, "lg" to lg, "xl" to xl, "xxl" to xxl, "xxxl" to xxxl) }
    val density = with(tokens.density) { listOf("compact" to compact, "regular" to regular, "touch" to touch, "row" to row, "page" to page, "panel" to panel) }
    val primary = MaterialTheme.colorScheme.primary
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-dimensions"), contentPadding = PaddingValues(tokens.density.page), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        items(shapes) { (id, value) ->
            DuskText("shape.$id = ${value.value}dp")
            Box(Modifier.size(100.dp, 56.dp).background(primary, RoundedCornerShape(value)))
        }
        items(spacing.map { "spacing.${it.first}" to it.second } + density.map { "density.${it.first}" to it.second }) { (id, value) ->
            DuskText("$id = ${value.value}dp")
            Box(Modifier.width(value).height(12.dp).background(primary))
        }
    }
}

@UiThread
@Composable
private fun MotionGallery() {
    val motion = duskThemeTokens().motion
    var play by remember { mutableStateOf(false) }
    val springs = with(motion) { listOf("press" to press, "travel" to travel, "grow" to grow, "settle" to settle) }
    val curves = with(motion) { listOf("standard" to standard, "emphasized" to emphasized) }
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-motion"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DuskText("short=${motion.shortMillis}ms · medium=${motion.mediumMillis}ms · long=${motion.longMillis}ms") }
        item { DuskButton(stringResource(R.string.dusk_ui_text_preview_gallery_play_settle_instantly_comparison), { play = !play }) }
        items(springs) { (id, spring) ->
            val progress by animateFloatAsState(if (play) 1f else 0f, spring.spec(duskReducedMotion()), label = "gallery-$id")
            DuskText("$id dampingRatio=${spring.dampingRatio}; stiffness=${spring.stiffness}")
            MotionBars(progress, if (play) 1f else 0f)
        }
        items(curves) { (id, curve) ->
            val progress by animateFloatAsState(if (play) 1f else 0f,
                if (duskReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(motion.mediumMillis, easing = curve.easing), label = "gallery-$id")
            DuskText("$id (${curve.x1}, ${curve.y1}, ${curve.x2}, ${curve.y2})")
            MotionBars(progress, if (play) 1f else 0f)
        }
    }
}

@UiThread
@Composable
private fun MotionBars(progress: Float, immediate: Float) {
    DuskText(stringResource(R.string.dusk_ui_text_preview_gallery_play))
    Box(Modifier.width((20 + 120 * progress.coerceIn(0f, 1f)).dp).height(12.dp).background(MaterialTheme.colorScheme.primary))
    DuskText(stringResource(R.string.dusk_ui_text_preview_gallery_settle_instantly))
    Box(Modifier.width((20 + 120 * immediate).dp).height(12.dp).background(MaterialTheme.colorScheme.secondary))
}

@UiThread
@Composable
private fun GlassGallery() {
    val enabled = LocalDuskGlassThemeEnabled.current
    val policy = LocalDuskGlassPolicy.current
    val reducedMotion = duskReducedMotion()
    val fallbackReason = stringResource(
        when {
            !enabled -> R.string.dusk_ui_text_preview_gallery_glass_appearance_off
            policy.highContrast -> R.string.dusk_ui_text_preview_gallery_high_contrast_fallback
            reducedMotion -> R.string.dusk_ui_text_preview_gallery_reduced_motion
            else -> R.string.dusk_ui_text_preview_gallery_fixed_color_blending
        },
    )
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-glass"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            DuskText(
                stringResource(
                    R.string.dusk_ui_text_preview_gallery_static_material_live_sampling_off,
                    fallbackReason,
                ),
            )
        }
        items(DuskGlassMaterial.entries) { material ->
            val colors = duskThemeGlassColors(material)
            Column(Modifier.fillMaxWidth().background(colors.fill, duskThemeTokens().shapes.material.large).padding(16.dp)) {
                DuskText("${material.name} · ${colors.elevation.value}dp", color = colors.content)
                DuskText("fill=${designColor(colors.fill)} rim=${designColor(colors.rim)} shade=${designColor(colors.shade)}", color = colors.content)
            }
        }
    }
}

@UiThread
@Composable
private fun ComponentGallery() {
    val previewText = stringResource(R.string.dusk_ui_text_preview_gallery_preview_text)
    var text by remember(previewText) { mutableStateOf(previewText) }
    var checked by remember { mutableStateOf(true) }
    var value by remember { mutableFloatStateOf(0.4f) }
    var tab by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-components"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DuskButton(stringResource(R.string.dusk_ui_text_preview_gallery_action_button), {}) }
        item { DuskCard { DuskText(stringResource(R.string.dusk_ui_text_preview_gallery_neutral_card)) } }
        item { DuskTextField(text, { text = it }, label = stringResource(R.string.dusk_ui_text_preview_gallery_text)) }
        item {
            DuskTextField(
                text,
                {},
                label = stringResource(R.string.dusk_ui_text_preview_gallery_error),
                errorText = stringResource(R.string.dusk_ui_text_preview_gallery_enter_valid_content),
            )
        }
        item { DuskTextField(text, {}, label = stringResource(R.string.dusk_ui_text_preview_gallery_disabled), enabled = false) }
        item { DuskSwitch(checked, { checked = it }, label = stringResource(R.string.dusk_ui_text_preview_gallery_switch)) }
        item { DuskCheckbox(checked, { checked = it }, label = stringResource(R.string.dusk_ui_text_preview_gallery_checkbox)) }
        item {
            DuskSlider(
                value,
                { value = it },
                contentDescription = stringResource(R.string.dusk_ui_text_preview_gallery_preview_slider),
            )
        }
        item {
            DuskTabRow(
                listOf(
                    stringResource(R.string.dusk_ui_text_preview_gallery_option_1),
                    stringResource(R.string.dusk_ui_text_preview_gallery_option_2),
                ),
                tab,
                { tab = it },
            )
        }
    }
}

@UiThread
@Composable
private fun FormGallery() {
    var text by remember { mutableStateOf("") }
    DuskFormPageScaffold(
        stringResource(R.string.dusk_ui_text_preview_gallery_neutral_form),
        stringResource(R.string.dusk_ui_text_preview_gallery_save),
        {},
        Modifier.testTag("gallery-form"),
    ) {
        DuskTextField(
            text,
            { text = it },
            label = stringResource(R.string.dusk_ui_text_preview_gallery_name),
            placeholder = stringResource(R.string.dusk_ui_text_preview_gallery_enter_name),
        )
        Spacer(Modifier.height(duskThemeTokens().spacing.md))
        DuskTextField(
            "",
            {},
            label = stringResource(R.string.dusk_ui_text_preview_gallery_description),
            errorText = stringResource(R.string.dusk_ui_text_preview_gallery_required),
        )
    }
}

@UiThread
@Composable
private fun SettingsGallery() {
    var checked by remember { mutableStateOf(true) }
    DuskSettingsPageScaffold(
        stringResource(R.string.dusk_ui_text_preview_gallery_neutral_settings),
        Modifier.testTag("gallery-settings"),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(duskThemeTokens().density.page)) {
            item { DuskSwitch(checked, { checked = it }, label = stringResource(R.string.dusk_ui_text_preview_gallery_notifications)) }
            item { DuskCheckbox(checked, { checked = it }, label = stringResource(R.string.dusk_ui_text_preview_gallery_show_helper_text)) }
            item { DuskCard { DuskText(stringResource(R.string.dusk_ui_text_preview_gallery_components_note)) } }
        }
    }
}
