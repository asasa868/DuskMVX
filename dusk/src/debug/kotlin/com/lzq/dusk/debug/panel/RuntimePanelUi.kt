/**
 * @projectName com.lzq.dusk.debug.panel
 * @author Lzq
 * @date Created by Lzq on 2026/12/24 10:35
 * @version 2.11.0
 * @description 运行观测面板的公共卡片、状态徽标、进度与键值排版
 *
 * 颜色优先取自 MaterialTheme，成功与警告色按明暗主题补充；
 * 文本沿用自适应约束，不写死宽高，避免窄屏与大字号裁切；
 * 数值与单位固定从左到右阅读，不随宿主的 RTL 布局调换顺序。
 */
package com.lzq.dusk.debug.panel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lzq.dusk.R
import com.lzq.dusk.debug.observe.LoadState
import com.lzq.dusk.storage.plugin.LocalDataLoadState

internal enum class RuntimeTone { GOOD, WARN, DANGER, ACCENT, NEUTRAL }

internal data class ToneColors(val content: Color, val container: Color)

internal data class RuntimePanelPalette(
    val page: Color,
    val card: Color,
    val subtle: Color,
    val cardBorder: Color,
    val good: ToneColors,
    val warn: ToneColors,
    val danger: ToneColors,
    val accent: ToneColors,
    val neutral: ToneColors,
) {
    fun tone(tone: RuntimeTone): ToneColors = when (tone) {
        RuntimeTone.GOOD -> good
        RuntimeTone.WARN -> warn
        RuntimeTone.DANGER -> danger
        RuntimeTone.ACCENT -> accent
        RuntimeTone.NEUTRAL -> neutral
    }
}

@Composable
internal fun runtimePalette(): RuntimePanelPalette {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    return RuntimePanelPalette(
        page = if (dark) scheme.background else scheme.surfaceContainerLow,
        card = if (dark) scheme.surfaceContainerLow else scheme.surfaceContainerLowest,
        subtle = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLow,
        cardBorder = scheme.outlineVariant.copy(alpha = if (dark) 0.55f else 0.7f),
        good = if (dark) ToneColors(Color(0xFF7BE0A6), Color(0xFF143A26))
        else ToneColors(Color(0xFF167A45), Color(0xFFE1F4E8)),
        warn = if (dark) ToneColors(Color(0xFFFFC46B), Color(0xFF42301A))
        else ToneColors(Color(0xFF945100), Color(0xFFFFEFD6)),
        danger = ToneColors(scheme.error, scheme.errorContainer),
        accent = ToneColors(scheme.primary, scheme.primaryContainer),
        neutral = ToneColors(scheme.onSurfaceVariant, scheme.surfaceContainerHigh),
    )
}

internal fun loadStateTone(state: LoadState): RuntimeTone = when (state) {
    LoadState.AVAILABLE -> RuntimeTone.GOOD
    LoadState.PARTIAL -> RuntimeTone.WARN
    LoadState.ERROR -> RuntimeTone.DANGER
    LoadState.LOADING -> RuntimeTone.ACCENT
    else -> RuntimeTone.NEUTRAL
}

internal fun localDataStateTone(state: LocalDataLoadState): RuntimeTone = when (state) {
    LocalDataLoadState.AVAILABLE -> RuntimeTone.GOOD
    LocalDataLoadState.PARTIAL, LocalDataLoadState.UNSUPPORTED -> RuntimeTone.WARN
    LocalDataLoadState.ERROR -> RuntimeTone.DANGER
    LocalDataLoadState.LOADING -> RuntimeTone.ACCENT
    else -> RuntimeTone.NEUTRAL
}

internal data class MetricSpec(
    val label: String,
    val value: String,
    val unit: String? = null,
    val note: String? = null,
    val tone: RuntimeTone = RuntimeTone.NEUTRAL,
)

/** 统一的圆角信息卡；页面上所有分区都以它为信息容器。 */
@Composable
internal fun RuntimeCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = runtimePalette()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** 带圆点语义色的胶囊徽标，用于状态、告警程度与数量。 */
@Composable
internal fun StatusBadge(text: String, tone: RuntimeTone, modifier: Modifier = Modifier) {
    val colors = runtimePalette().tone(tone)
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = colors.container) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(colors.content))
            Text(
                text,
                // 徽标常以数字开头（「42 条」），固定从左到右阅读。
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium).valueDirection(),
                color = colors.content,
            )
        }
    }
}

/** 细圆角占用条，仅接收已计算的比例，不读取业务数据。 */
@Composable
internal fun RuntimeProgressBar(
    fraction: Float,
    track: Color,
    fill: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val radius = size.height / 2f
        val corner = CornerRadius(radius, radius)
        drawRoundRect(track, cornerRadius = corner)
        if (clamped > 0f) {
            drawRoundRect(
                color = fill,
                size = Size(size.width * clamped, size.height),
                cornerRadius = corner,
            )
        }
    }
}

/**
 * 分区标题行：完整分区名与状态徽标同排，空间不足时徽标换到下一行；说明按需跟在下方，逐条成行。
 * 不再包一层卡片，给大字号下的指标卡留出首屏空间。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuntimeSectionHeading(
    title: String,
    stateLabel: String,
    stateTone: RuntimeTone,
    modifier: Modifier = Modifier,
    description: String? = null,
    details: List<String> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            StatusBadge(stateLabel, stateTone, Modifier.align(Alignment.CenterVertically))
        }
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        details.forEach { line ->
            Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** 数值与单位固定从左到右阅读；宿主为 RTL 时文本段落默认方向会把「16 ms」排成「ms 16」。 */
internal fun TextStyle.valueDirection(): TextStyle = copy(textDirection = TextDirection.Ltr)

/** 单行中文说明条，用于空列表引导与口径提示。 */
@Composable
internal fun RuntimeInlineNote(text: String, modifier: Modifier = Modifier, tone: RuntimeTone = RuntimeTone.NEUTRAL) {
    val palette = runtimePalette()
    val colors = palette.tone(tone)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.subtle,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(colors.content))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 空数据状态：明确区分尚无快照与暂无采样，不使用空画布。 */
@Composable
internal fun RuntimeEmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    RuntimeCard(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 按可用宽度与字体缩放自动切列，结果只有一行一列到三列，不裁切。 */
@Composable
internal fun RuntimeMetricGrid(metrics: List<MetricSpec>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val columns = when {
            maxWidth >= 560.dp && fontScale <= 1.4f -> 3
            maxWidth >= 240.dp && fontScale <= 1.4f -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            metrics.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { spec ->
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            RuntimeMetricTile(spec, Modifier.fillMaxSize())
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeMetricTile(spec: MetricSpec, modifier: Modifier = Modifier) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    val valueColor = when (spec.tone) {
        RuntimeTone.GOOD, RuntimeTone.WARN, RuntimeTone.DANGER -> palette.tone(spec.tone).content
        RuntimeTone.ACCENT -> scheme.primary
        RuntimeTone.NEUTRAL -> scheme.onSurface
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(spec.label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            // 数值与单位是一个整体：外层沿用宿主的对齐方式，内部顺序固定为「数值 单位」。
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        spec.value,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ).valueDirection(),
                        color = valueColor,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (spec.unit != null) {
                        Text(
                            spec.unit,
                            style = MaterialTheme.typography.labelMedium.valueDirection(),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }
            if (spec.note != null) {
                Text(spec.note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** 单 Text 的「标签 值」状态行，保留完整可读文本供语义与设备断言匹配。 */
@Composable
internal fun RuntimeStatusLine(
    label: String,
    value: String,
    tone: RuntimeTone,
    modifier: Modifier = Modifier,
) {
    val colors = runtimePalette().tone(tone)
    val text = buildAnnotatedString {
        append(label)
        append(" ")
        withStyle(SpanStyle(color = colors.content, fontWeight = FontWeight.SemiBold)) { append(value) }
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(colors.content))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 键值卡片：键名与类型可见，值默认遮罩，显示后完整换行。 */
@Composable
internal fun RuntimeValueCard(
    keyText: String,
    displayValue: String,
    masked: Boolean,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    keyText,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (badge != null) StatusBadge(badge, RuntimeTone.NEUTRAL)
            }
            if (masked) {
                Surface(shape = RoundedCornerShape(8.dp), color = palette.subtle) {
                    Text(
                        "••••",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            } else {
                Text(
                    displayValue,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = if (displayValue == "NULL") scheme.onSurfaceVariant else scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 行预览里的键值对，键与值上下排列，长文本自动换行。 */
@Composable
internal fun RuntimeValuePair(
    keyText: String,
    displayValue: String,
    masked: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            keyText,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = scheme.onSurfaceVariant,
        )
        if (masked) {
            Text(
                "••••",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
            )
        } else {
            Text(
                displayValue,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (displayValue == "NULL") scheme.onSurfaceVariant else scheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 本地数据与后台区的隐私遮罩条；窄屏大字号时按钮换行到下方。 */
@Composable
internal fun RuntimePrivacyStrip(
    revealed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = runtimePalette()
    val scheme = MaterialTheme.colorScheme
    val maskTitle = stringResource(R.string.dusk_debug_text_privacy_mask)
    val revealedSuffix = stringResource(R.string.dusk_debug_text_privacy_revealed_suffix)
    val summary = buildAnnotatedString {
        withStyle(SpanStyle(color = scheme.onSurface, fontWeight = FontWeight.SemiBold)) { append(maskTitle) }
        if (revealed) {
            append(" ")
            append(revealedSuffix)
        }
    }
    val buttonText = stringResource(
        if (revealed) R.string.dusk_debug_text_action_hide_section_values
        else R.string.dusk_debug_text_action_show_section_values,
    )
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stack = maxWidth < 320.dp && LocalDensity.current.fontScale > 1.4f
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            if (stack) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(summary, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = onToggle,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("runtime-reveal"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(buttonText) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = onToggle,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("runtime-reveal"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(buttonText) }
                }
            }
        }
    }
}

@Composable
internal fun RuntimeSelectorRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 可横向滚动的选择卡片，选中态用强调色底、描边与圆点同时表达。 */
@Composable
internal fun RuntimeSelectorOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = runtimePalette()
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .widthIn(max = 280.dp)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) scheme.primaryContainer else palette.card)
            .border(BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else palette.cardBorder), shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(scheme.primary))
            }
            Text(
                label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
            )
        }
        if (meta != null) {
            Text(
                meta,
                // 元信息形如「可用 · 100 项」，固定从左到右阅读，分隔符才不会跑到数字前面。
                style = MaterialTheme.typography.labelSmall.valueDirection(),
                color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.82f) else scheme.onSurfaceVariant,
            )
        }
    }
}

/** 分组标题，不带卡片背景，减少列表前的纵向占用。 */
@Composable
internal fun RuntimeGroupHeader(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (meta != null) {
            Text(meta, style = MaterialTheme.typography.labelMedium.valueDirection(), color = scheme.onSurfaceVariant)
        }
    }
}
