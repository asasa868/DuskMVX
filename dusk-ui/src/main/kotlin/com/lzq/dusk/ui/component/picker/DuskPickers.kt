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

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.input.DuskDropdown
import com.lzq.dusk.ui.component.input.DuskDropdownOption
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 只在确认时写回日期，取消时保留原值。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskDatePicker(value: LocalDate, onSelect: (LocalDate) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }, modifier.heightIn(min = 48.dp)) { Text("$label $value") }
    if (open) {
        val state = rememberDatePickerState(value.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { onSelect(LocalDate.ofEpochDay(it / 86400000L)) }
                    open = false
                }) { Text(confirm) }
            },
            dismissButton = { TextButton({ open = false }) { Text(cancel) } },
        ) { DatePicker(state) }
    }
}

/** 采用可输入的二十四小时制，精确到分钟。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuskTimePicker(value: LocalTime, onSelect: (LocalTime) -> Unit, label: String, confirm: String, cancel: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }, modifier.heightIn(min = 48.dp)) {
        Text("$label " + value.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    if (open) {
        val state = rememberTimePickerState(value.hour, value.minute, true)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = { TimeInput(state) },
            confirmButton = {
                TextButton({
                    onSelect(LocalTime.of(state.hour, state.minute))
                    open = false
                }) { Text(confirm) }
            },
            dismissButton = { TextButton({ open = false }) { Text(cancel) } },
        )
    }
}

/** 同级键须唯一，显示名可重复。 */
data class DuskChoice(val id: String, val label: String, val children: List<DuskChoice> = emptyList())

/** 逐级向下展示可选项，回调返回当前有效路径的键。 */
@Composable
fun DuskCascadePicker(options: List<DuskChoice>, path: List<String>, onSelect: (List<String>) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics { isTraversalGroup = true }) {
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
