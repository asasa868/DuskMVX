/**
 * @projectName com.lzq.dusk.ui.component.button
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 16:30
 * @version 2.9.0
 * @description: 共享一体玻璃的操作按钮组
 *
 * 关联动作共用材质和按压源，窄屏横向滚动而不压缩触控面积。
 */
package com.lzq.dusk.ui.component.button

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.glass.duskPressEffect
import com.lzq.dusk.ui.token.*

/**
 * 将关联动作放在同一玻璃体内，每个动作保留独立点击及禁用语义。
 *
 * @param actions 动作及可用状态，空列表不展示操作组。
 * @param modifier 外部布局修饰符。
 */
@Composable
fun DuskButtonGroup(actions: List<DuskAction>, modifier: Modifier = Modifier) {
    if (actions.isEmpty()) return
    val source = remember { MutableInteractionSource() }
    val colors = duskGlassColors(DuskGlassMaterial.CLEAR, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
    Row(modifier.semantics { isTraversalGroup = true }.duskPressEffect(source)
        .duskGlass(DuskGlassMaterial.CLEAR, CircleShape).horizontalScroll(rememberScrollState())) {
        actions.forEach { action ->
            TextButton(
                onClick = action.onClick,
                enabled = action.enabled,
                interactionSource = source,
                modifier = Modifier.heightIn(min = DuskDensity.touch),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.content),
            ) { Text(action.label) }
        }
    }
}
