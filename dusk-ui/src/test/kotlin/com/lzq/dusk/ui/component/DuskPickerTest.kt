/**
 * @projectName com.lzq.dusk.ui.component
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 13:10
 * @version 2.10.0
 * @description: 自绘日期时间选择器测试
 *
 * 覆盖自绘日历改值确认与二十四小时制小时步进。
 */
package com.lzq.dusk.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lzq.dusk.ui.component.picker.DuskDatePicker
import com.lzq.dusk.ui.component.picker.DuskTimePicker
import com.lzq.dusk.ui.theme.DuskTheme
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class DuskPickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun datePickerSelectsDayAndConfirms() {
        var selected: LocalDate? = null
        compose.setContent {
            DuskTheme {
                DuskDatePicker(
                    value = LocalDate.of(2024, 2, 29),
                    onSelect = { selected = it },
                    label = "Date",
                    confirm = "OK",
                    cancel = "Cancel",
                )
            }
        }
        compose.onNodeWithText("Date 2024-02-29").performClick()
        compose.onNodeWithText("15").performClick()
        compose.onNodeWithText("OK").performClick()
        assertEquals(LocalDate.of(2024, 2, 15), selected)
    }

    @Test
    fun timePickerStepsHourAndConfirms() {
        var selected: LocalTime? = null
        compose.setContent {
            DuskTheme {
                DuskTimePicker(
                    value = LocalTime.of(9, 30),
                    onSelect = { selected = it },
                    label = "Time",
                    confirm = "OK",
                    cancel = "Cancel",
                )
            }
        }
        compose.onNodeWithText("Time 09:30").performClick()
        compose.onNodeWithContentDescription("Increase hour").performClick()
        compose.onNodeWithText("OK").performClick()
        assertEquals(LocalTime.of(10, 30), selected)
    }
}
