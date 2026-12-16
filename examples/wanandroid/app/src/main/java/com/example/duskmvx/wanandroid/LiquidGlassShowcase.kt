/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 15:30
 * @version 2.9.0
 * @description: 玻璃材质与无障碍展示样板
 *
 * 背景为静态绘画，只有明确启用实时效果时才录制并模糊独立背景层。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.glass.DuskGlassBackdrop
import com.lzq.dusk.ui.component.glass.duskGlass
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.button.DuskButtonGroup
import com.lzq.dusk.ui.component.action.DuskAction
import com.lzq.dusk.ui.token.*

/** 在同一背景上比较四种材质，不把阅读面板变成玻璃容器。 */
@Composable
internal fun LiquidGlassShowcase() {
    var action by remember { mutableStateOf("轻触一组关联动作，感受共享玻璃的回弹。") }
    Column(verticalArrangement = Arrangement.spacedBy(DuskSpacing.lg)) {
        Text("轻盈于形，清晰于心", style = MaterialTheme.typography.headlineMedium)
        Text("Dusk UI · 2.9", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text("让操作浮现，让内容安静。四种玻璃材质，共享一套阅读节奏。", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        DuskGlassBackdrop(
            modifier = Modifier.fillMaxWidth().testTag("glass-material-showcase"),
            background = {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.linearGradient(listOf(Color(0xFF426F63), Color(0xFFD7BA8D)), end = Offset(size.width, size.height)))
                    drawCircle(Color(0xFFF8E3BC), radius = size.width * 0.32f, center = Offset(size.width * 0.82f, size.height * 0.18f))
                    drawCircle(Color(0xFF688EAA), radius = size.width * 0.40f, center = Offset(size.width * 0.12f, size.height * 0.96f))
                }
            },
        ) {
            Column(Modifier.padding(DuskSpacing.lg), verticalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                DuskGlassMaterial.entries.chunked(2).forEach { materials ->
                    Row(horizontalArrangement = Arrangement.spacedBy(DuskSpacing.md)) {
                        materials.forEach { material ->
                            val colors = duskGlassColors(material, MaterialTheme.colorScheme, LocalDuskGlassPolicy.current.highContrast)
                            Column(
                                Modifier.weight(1f).duskGlass(material, DuskShapes.medium, material == DuskGlassMaterial.THICK).padding(DuskDensity.panel),
                                verticalArrangement = Arrangement.spacedBy(DuskSpacing.xs),
                            ) {
                                Text(when (material) {
                                    DuskGlassMaterial.CLEAR -> "透亮"
                                    DuskGlassMaterial.FROSTED -> "磨砂"
                                    DuskGlassMaterial.TINTED -> "着色"
                                    DuskGlassMaterial.THICK -> "厚玻璃"
                                }, color = colors.content, style = MaterialTheme.typography.titleMedium)
                                Text(when (material) {
                                    DuskGlassMaterial.CLEAR -> "轻量操作"
                                    DuskGlassMaterial.FROSTED -> "专注输入"
                                    DuskGlassMaterial.TINTED -> "主要行动"
                                    DuskGlassMaterial.THICK -> "浮层与提示"
                                }, color = colors.content, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        DuskButtonGroup(listOf(
            DuskAction("复制") { action = "已选择复制" },
            DuskAction("分享") { action = "已选择分享" },
            DuskAction("收藏") { action = "已选择收藏" },
        ))
        Text(action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 展示开关均由画廊持有状态，退出后不改变用户的应用设置。 */
@Composable
internal fun GalleryDisplayOptions(
    dark: Boolean, onDark: (Boolean) -> Unit,
    rtl: Boolean, onRtl: (Boolean) -> Unit,
    large: Boolean, onLarge: (Boolean) -> Unit,
    reduced: Boolean, onReduced: (Boolean) -> Unit,
    contrast: Boolean, onContrast: (Boolean) -> Unit,
    effects: Boolean, onEffects: (Boolean) -> Unit,
) {
    Column {
        DuskSwitch(dark, onDark, label = "深色外观")
        DuskSwitch(rtl, onRtl, label = "从右向左布局")
        DuskSwitch(large, onLarge, label = "大字号预览")
        DuskSwitch(reduced, onReduced, label = "减少动效")
        DuskSwitch(contrast, onContrast, label = "高对比显示")
        DuskSwitch(effects, onEffects, label = "实时背景效果")
        Text("滚动、低版本与高对比模式自动使用静态材质。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
