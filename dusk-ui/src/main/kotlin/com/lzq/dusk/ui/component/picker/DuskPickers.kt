/**
 * @projectName com.lzq.dusk.ui.component.picker
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:43
 * @version 2.10.0
 * @description: 日期时间与级联选择
 *
 * 日期与时间选择器由 Compose Foundation 自绘；切换上级时丢弃所有下级选择。
 */
package com.lzq.dusk.ui.component.picker

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.base.DuskDialog
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.component.base.duskPressFeedback
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.button.DuskIconButton
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import com.lzq.dusk.ui.icon.DuskIcons
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/** 只在确认时写回日期，取消时保留原值。 */
@UiThread
@Composable
fun DuskDatePicker(value: LocalDate, onSelect: (LocalDate) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    DuskButton(text = "$label $value", onClick = { open = true }, modifier = modifier.heightIn(min = duskThemeTokens().density.minimumTouch), variant = DuskButtonVariant.SECONDARY)
    if (open) {
        DuskDatePickerDialog(
            initial = value,
            label = label,
            confirm = confirm,
            cancel = cancel,
            onDismiss = { open = false },
            onConfirm = {
                onSelect(it)
                open = false
            },
        )
    }
}

/** 采用可输入的二十四小时制，精确到分钟。 */
@UiThread
@Composable
fun DuskTimePicker(value: LocalTime, onSelect: (LocalTime) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    DuskButton(text = "$label " + value.format(DateTimeFormatter.ofPattern("HH:mm")),
        onClick = { open = true }, modifier = modifier.heightIn(min = duskThemeTokens().density.minimumTouch), variant = DuskButtonVariant.SECONDARY)
    if (open) {
        DuskTimePickerDialog(
            initial = value,
            label = label,
            confirm = confirm,
            cancel = cancel,
            onDismiss = { open = false },
            onConfirm = {
                onSelect(it)
                open = false
            },
        )
    }
}

@UiThread
@Composable
private fun DuskDatePickerDialog(
    initial: LocalDate,
    label: String,
    confirm: String,
    cancel: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val locale = LocalLocale.current.platformLocale
    var month by remember(initial) { mutableStateOf(initial.withDayOfMonth(1)) }
    var selected by remember(initial) { mutableStateOf(initial) }
    val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val weekdayLabels = remember(locale, firstDay) {
        (0..6).map { offset ->
            java.time.DayOfWeek.of(((firstDay.value - 1 + offset) % 7) + 1)
                .getDisplayName(TextStyle.NARROW, locale)
        }
    }
    val leading = (month.dayOfWeek.value - firstDay.value + 7) % 7
    val cellCount = ((leading + month.lengthOfMonth() + 6) / 7) * 7
    DuskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
        contentPadding = PaddingValues(8.dp),
        panelPadding = PaddingValues(12.dp),
        shape = duskThemeTokens().shapes.material.extraLarge,
    ) {
        DuskText(
            text = label,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = duskThemeTokens().spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuskIconButton(
                icon = DuskIcons.ArrowBack,
                contentDescription = stringResource(R.string.dusk_ui_picker_previous_month),
                onClick = { month = month.minusMonths(1) },
            )
            DuskText(
                text = "${month.year} ${month.month.getDisplayName(TextStyle.FULL, locale)}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            DuskIconButton(
                icon = DuskIcons.ArrowForward,
                contentDescription = stringResource(R.string.dusk_ui_picker_next_month),
                onClick = { month = month.plusMonths(1) },
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = duskThemeTokens().spacing.sm)) {
            weekdayLabels.forEach { day ->
                DuskText(
                    text = day,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(cellCount / 7) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { column ->
                        val dayNumber = row * 7 + column - leading + 1
                        Box(
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (dayNumber in 1..month.lengthOfMonth()) {
                                val date = month.withDayOfMonth(dayNumber)
                                val isSelected = date == selected
                                val source = remember(date) { MutableInteractionSource() }
                                val container = when {
                                    isSelected -> scheme.primary
                                    date == LocalDate.now() -> scheme.primary.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                }
                                DuskSurface(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .duskPressFeedback(source, pressedScale = 0.90f, focusShape = CircleShape)
                                        .selectable(
                                            selected = isSelected,
                                            interactionSource = source,
                                            indication = null,
                                            role = Role.RadioButton,
                                        ) { selected = date },
                                    shape = CircleShape,
                                    color = if (glassEnabled) Color.Transparent else container,
                                    contentColor = if (isSelected) scheme.onPrimary else scheme.onSurface,
                                    glassMaterial = if (glassEnabled && isSelected) DuskGlassMaterial.TINTED else null,
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DuskText(
                                        text = dayNumber.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) scheme.onPrimary else scheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = duskThemeTokens().spacing.md),
            horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuskButton(text = cancel, onClick = onDismiss, variant = DuskButtonVariant.TEXT)
            DuskButton(text = confirm, onClick = { onConfirm(selected) })
        }
    }
}

@UiThread
@Composable
private fun DuskTimePickerDialog(
    initial: LocalTime,
    label: String,
    confirm: String,
    cancel: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var hour by remember(initial) { mutableIntStateOf(initial.hour) }
    var minute by remember(initial) { mutableIntStateOf(initial.minute) }
    DuskDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 280.dp, max = 380.dp),
        contentPadding = PaddingValues(16.dp),
        panelPadding = PaddingValues(16.dp),
        shape = duskThemeTokens().shapes.material.extraLarge,
    ) {
        DuskText(
            text = label,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = duskThemeTokens().spacing.lg),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimeUnitColumn(
                value = hour,
                range = 0..23,
                label = stringResource(R.string.dusk_ui_picker_hour),
                increaseDescription = stringResource(R.string.dusk_ui_picker_increase_hour),
                decreaseDescription = stringResource(R.string.dusk_ui_picker_decrease_hour),
                onChange = { hour = it },
            )
            DuskText(
                text = ":",
                modifier = Modifier.padding(horizontal = duskThemeTokens().spacing.md),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onSurface,
            )
            TimeUnitColumn(
                value = minute,
                range = 0..59,
                label = stringResource(R.string.dusk_ui_picker_minute),
                increaseDescription = stringResource(R.string.dusk_ui_picker_increase_minute),
                decreaseDescription = stringResource(R.string.dusk_ui_picker_decrease_minute),
                onChange = { minute = it },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DuskButton(text = cancel, onClick = onDismiss, variant = DuskButtonVariant.TEXT)
            DuskButton(
                text = confirm,
                onClick = { onConfirm(LocalTime.of(hour, minute)) },
            )
        }
    }
}

@UiThread
@Composable
private fun TimeUnitColumn(
    value: Int,
    range: IntRange,
    label: String,
    increaseDescription: String,
    decreaseDescription: String,
    onChange: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DuskText(text = label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        TimeStepButton(
            symbol = "+",
            description = increaseDescription,
            onClick = { onChange(if (value >= range.last) range.first else value + 1) },
        )
        DuskSurface(
            modifier = Modifier.widthIn(min = 72.dp).heightIn(min = 56.dp),
            shape = duskThemeTokens().shapes.material.medium,
            color = scheme.surface,
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            contentAlignment = Alignment.Center,
        ) {
            DuskText(
                text = value.toString().padStart(2, '0'),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        TimeStepButton(
            symbol = "−",
            description = decreaseDescription,
            onClick = { onChange(if (value <= range.first) range.last else value - 1) },
        )
    }
}

@UiThread
@Composable
private fun TimeStepButton(symbol: String, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    DuskSurface(
        modifier = Modifier.size(48.dp)
            .duskPressFeedback(source, pressedScale = 0.90f, focusShape = CircleShape)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        DuskText(text = symbol, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
    }
}

/** 同级键须唯一，显示名可重复。 */
data class DuskChoice(val id: String, val label: String, val children: List<DuskChoice> = emptyList())

/** 逐级向下展示可选项，回调返回当前有效路径的键。 */
@UiThread
@Composable
fun DuskCascadePicker(options: List<DuskChoice>, path: List<String>, onSelect: (List<String>) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(duskThemeTokens().spacing.md)) {
        var level = options
        var depth = 0
        while (level.isNotEmpty()) {
            val index = depth++
            val selected = level.find { it.id == path.getOrNull(index) }
            DuskDropdown(
                options = level.map { DuskDropdownOption(it.id, it.label) },
                selected = selected?.id,
                onSelect = { onSelect(path.take(index) + it) },
                placeholder = placeholder,
                modifier = Modifier.semantics { traversalIndex = index.toFloat() },
            )
            level = selected?.children.orEmpty()
        }
    }
}
