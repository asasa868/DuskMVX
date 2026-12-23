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
import androidx.compose.ui.unit.dp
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

@Composable
internal fun DuskThemeTokenGallery() {
    var page by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        DuskTabRow(listOf("颜色", "排版", "尺寸", "动效", "玻璃", "组件", "表单", "设置"), page, { page = it })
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

@Composable
private fun TypographyGallery() {
    val roles = duskThemeTokens().typography.roles
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-typography"), contentPadding = PaddingValues(duskThemeTokens().density.page)) {
        items(roles.toList(), key = { it.first }) { (id, token) ->
            Column(Modifier.padding(vertical = 8.dp)) {
                DuskText("$id · ${token.fontSize.value}sp / ${token.lineHeight.value}sp / ${token.fontWeight}")
                DuskText("主题排版 Aa 0123", style = token.style())
            }
        }
    }
}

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

@Composable
private fun MotionGallery() {
    val motion = duskThemeTokens().motion
    var play by remember { mutableStateOf(false) }
    val springs = with(motion) { listOf("press" to press, "travel" to travel, "grow" to grow, "settle" to settle) }
    val curves = with(motion) { listOf("standard" to standard, "emphasized" to emphasized) }
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-motion"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DuskText("short=${motion.shortMillis}ms · medium=${motion.mediumMillis}ms · long=${motion.longMillis}ms") }
        item { DuskButton("播放 / 立即落定对照", { play = !play }) }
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

@Composable
private fun MotionBars(progress: Float, immediate: Float) {
    DuskText("播放")
    Box(Modifier.width((20 + 120 * progress.coerceIn(0f, 1f)).dp).height(12.dp).background(MaterialTheme.colorScheme.primary))
    DuskText("立即落定")
    Box(Modifier.width((20 + 120 * immediate).dp).height(12.dp).background(MaterialTheme.colorScheme.secondary))
}

@Composable
private fun GlassGallery() {
    val enabled = LocalDuskGlassThemeEnabled.current
    val policy = LocalDuskGlassPolicy.current
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-glass"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DuskText("静态材质：实时采样关闭；${if (!enabled) "玻璃外观关闭" else if (policy.highContrast) "高对比降级" else if (duskReducedMotion()) "减少动效" else "固定颜色混合"}") }
        items(DuskGlassMaterial.entries) { material ->
            val colors = duskThemeGlassColors(material)
            Column(Modifier.fillMaxWidth().background(colors.fill, duskThemeTokens().shapes.material.large).padding(16.dp)) {
                DuskText("${material.name} · ${colors.elevation.value}dp", color = colors.content)
                DuskText("fill=${designColor(colors.fill)} rim=${designColor(colors.rim)} shade=${designColor(colors.shade)}", color = colors.content)
            }
        }
    }
}

@Composable
private fun ComponentGallery() {
    var text by remember { mutableStateOf("预览文本") }
    var checked by remember { mutableStateOf(true) }
    var value by remember { mutableFloatStateOf(0.4f) }
    var tab by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("gallery-components"), contentPadding = PaddingValues(duskThemeTokens().density.page), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DuskButton("操作按钮", {}) }
        item { DuskCard { DuskText("中性卡片") } }
        item { DuskTextField(text, { text = it }, label = "文本") }
        item { DuskTextField(text, {}, label = "错误", errorText = "请输入有效内容") }
        item { DuskTextField(text, {}, label = "禁用", enabled = false) }
        item { DuskSwitch(checked, { checked = it }, label = "开关") }
        item { DuskCheckbox(checked, { checked = it }, label = "复选框") }
        item { DuskSlider(value, { value = it }, contentDescription = "预览滑块") }
        item { DuskTabRow(listOf("选项一", "选项二"), tab, { tab = it }) }
    }
}

@Composable
private fun FormGallery() {
    var text by remember { mutableStateOf("") }
    DuskFormPageScaffold("中性表单", "保存", {}, Modifier.testTag("gallery-form")) {
        DuskTextField(text, { text = it }, label = "名称", placeholder = "请输入名称")
        Spacer(Modifier.height(duskThemeTokens().spacing.md))
        DuskTextField("", {}, label = "说明", errorText = "必填项目")
    }
}

@Composable
private fun SettingsGallery() {
    var checked by remember { mutableStateOf(true) }
    DuskSettingsPageScaffold("中性设置", Modifier.testTag("gallery-settings")) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(duskThemeTokens().density.page)) {
            item { DuskSwitch(checked, { checked = it }, label = "通知") }
            item { DuskCheckbox(checked, { checked = it }, label = "显示辅助说明") }
            item { DuskCard { DuskText("所有组件使用当前画布的颜色、排版与尺寸。") } }
        }
    }
}
