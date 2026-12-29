/**
 * @projectName com.lzq.dusk.ui.component.base
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 16:45"
 * @version 2.11.5
 * @description Compose 菜单弹层与模态浮层原语
 *
 * 统一锚定菜单、菜单项与模态对话框的遮罩、交互隔离和玻璃材质行为。
 */
package com.lzq.dusk.ui.component.base

import androidx.annotation.UiThread
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.lzq.dusk.ui.token.DuskGlassMaterial
import com.lzq.dusk.ui.token.duskThemeTokens

/**
 * 自绘锚定菜单弹层。
 *
 * @param expanded 是否展开。
 * @param onDismissRequest 外部点击或返回键关闭回调。
 * @param anchorHeight 触发器高度，用于在下方留出间距。
 * @param modifier 面板外部修饰符。
 * @param content 菜单内容。
 */
@UiThread
@Composable
internal fun DuskMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchorHeight: Dp = 48.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val offsetY = with(LocalDensity.current) { (anchorHeight + 6.dp).roundToPx() }
    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, offsetY),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        DuskSurface(
            modifier = modifier.widthIn(min = 200.dp, max = 340.dp),
            shape = duskThemeTokens().shapes.material.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
            shadowElevation = 16.dp,
            glassMaterial = DuskGlassMaterial.THICK,
            glassElevated = true,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                content = content,
            )
        }
    }
}

/**
 * 自绘菜单项。
 *
 * @param text 菜单文案。
 * @param enabled 是否可用。
 * @param destructive 是否使用危险色。
 * @param onClick 点击回调。
 */
@UiThread
@Composable
internal fun DuskMenuItem(
    text: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> LocalContentColor.current
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .duskPressFeedback(source, enabled, pressedScale = 0.98f, focusShape = duskThemeTokens().shapes.material.small)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = duskThemeTokens().spacing.md, vertical = duskThemeTokens().spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DuskText(text = text, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/**
 * 自绘模态浮层，负责遮罩、返回关闭、点击外部关闭与内层事件隔离。
 *
 * @param onDismissRequest 关闭回调。
 * @param modifier 面板外部修饰符。
 * @param alignment 面板对齐。
 * @param contentPadding 面板与窗口边缘的安全留白。
 * @param panelPadding 面板内部统一留白。
 * @param dismissOnClickOutside 是否允许点击遮罩关闭。
 * @param dismissOnBackPress 是否允许返回键关闭。
 * @param shape 面板轮廓。
 * @param glassMaterial 玻璃主题启用时的材质类型；传空时保持纯中性表面。
 * @param content 面板内容。
 */
@UiThread
@Composable
internal fun DuskDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    panelPadding: PaddingValues = PaddingValues(20.dp),
    dismissOnClickOutside: Boolean = true,
    dismissOnBackPress: Boolean = true,
    shape: Shape = duskThemeTokens().shapes.material.extraLarge,
    glassMaterial: DuskGlassMaterial? = DuskGlassMaterial.THICK,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.24f))
                .pointerInput(dismissOnClickOutside) {
                    if (dismissOnClickOutside) detectTapGestures { onDismissRequest() }
                },
            )
            Box(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
                contentAlignment = alignment,
            ) {
                DuskSurface(
                    modifier = modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.56f)),
                    shadowElevation = 20.dp,
                    glassMaterial = glassMaterial,
                    glassElevated = true,
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(panelPadding), content = content)
                }
            }
        }
    }
}
