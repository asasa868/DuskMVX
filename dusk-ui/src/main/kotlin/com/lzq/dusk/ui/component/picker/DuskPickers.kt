/**
 * @projectName com.lzq.dusk.ui.component.picker
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:43
 * @version 2.6.0
 * @description: 日期时间与级联选择
 *
 * 日期使用世界时零点转换，时间使用本地时分。切换上级时丢弃所有下级选择。
 */
package com.lzq.dusk.ui.component.picker

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskFeedbackMotion
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import com.lzq.dusk.ui.token.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 只在确认时写回日期，取消时保留原值。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskDatePicker(value: LocalDate, onSelect: (LocalDate) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    DuskButton(text = "$label $value", onClick = { open = true }, modifier = modifier.heightIn(min = DuskDensity.touch), variant = DuskButtonVariant.SECONDARY)
    if (open) {
        DuskFeedbackMotion {
            val state = rememberDatePickerState(value.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
            val colors = DatePickerDefaults.colors(
                containerColor = Color.Transparent,
                titleContentColor = glass.content,
                headlineContentColor = glass.content,
                weekdayContentColor = glass.content,
                subheadContentColor = glass.content,
                navigationContentColor = glass.content,
                yearContentColor = glass.content,
                dayContentColor = glass.content,
                disabledYearContentColor = glass.content.copy(alpha = 0.38f),
                disabledDayContentColor = glass.content.copy(alpha = 0.38f),
            )
            DatePickerDialog(
                onDismissRequest = { open = false },
                modifier = Modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.extraLarge, elevated = true),
                shape = DuskShapes.extraLarge,
                tonalElevation = 0.dp,
                colors = colors,
                confirmButton = {
                    DuskButton(text = confirm, enabled = state.selectedDateMillis != null, onClick = {
                        state.selectedDateMillis?.let { onSelect(LocalDate.ofEpochDay(it / 86400000L)) }
                        open = false
                    })
                },
                dismissButton = { DuskButton(text = cancel, onClick = { open = false }, variant = DuskButtonVariant.TEXT) },
            ) { DatePicker(state, colors = colors) }
        }
    }
}

/** 采用可输入的二十四小时制，精确到分钟。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskTimePicker(value: LocalTime, onSelect: (LocalTime) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    DuskButton(text = "$label " + value.format(DateTimeFormatter.ofPattern("HH:mm")),
        onClick = { open = true }, modifier = modifier.heightIn(min = DuskDensity.touch), variant = DuskButtonVariant.SECONDARY)
    if (open) {
        DuskFeedbackMotion {
            val state = rememberTimePickerState(value.hour, value.minute, true)
            val glass = duskGlassColors(DuskGlassMaterial.THICK, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
            AlertDialog(
                onDismissRequest = { open = false },
                modifier = Modifier.duskGlass(DuskGlassMaterial.THICK, DuskShapes.extraLarge, elevated = true),
                shape = DuskShapes.extraLarge,
                containerColor = Color.Transparent,
                titleContentColor = glass.content,
                textContentColor = glass.content,
                tonalElevation = 0.dp,
                title = { Text(label) },
                text = { Box(Modifier.horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) { TimeInput(state) } },
                confirmButton = {
                    DuskButton(text = confirm, onClick = {
                        onSelect(LocalTime.of(state.hour, state.minute))
                        open = false
                    })
                },
                dismissButton = { DuskButton(text = cancel, onClick = { open = false }, variant = DuskButtonVariant.TEXT) },
            )
        }
    }
}

/** 同级键须唯一，显示名可重复。 */
data class DuskChoice(val id: String, val label: String, val children: List<DuskChoice> = emptyList())

/** 逐级向下展示可选项，回调返回当前有效路径的键。 */
@Composable
fun DuskCascadePicker(options: List<DuskChoice>, path: List<String>, onSelect: (List<String>) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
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
