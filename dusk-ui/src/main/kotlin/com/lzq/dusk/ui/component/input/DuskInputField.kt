/**
 * @projectName com.lzq.dusk.ui.component.input
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:45
 * @version 2.10.0
 * @description: 自绘文本输入基础容器
 *
 * 基于 Compose Foundation `BasicTextField`，保留输入法、选区、密码变换与语义，
 * 外观使用自绘圆角表面、标签、图标、错误与辅助文案。
 */
package com.lzq.dusk.ui.component.input

import androidx.annotation.UiThread
import com.lzq.dusk.ui.token.duskThemeTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.base.DuskIcon
import com.lzq.dusk.ui.component.base.DuskSurface
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.theme.LocalDuskGlassThemeEnabled
import com.lzq.dusk.ui.token.DuskGlassMaterial

/**
 * 自绘输入框。
 *
 * @param value 当前文本。
 * @param onValueChange 文本变化回调。
 * @param modifier 外部修饰符。
 * @param label 字段标签。
 * @param placeholder 占位文案。
 * @param supportingText 辅助说明。
 * @param errorText 错误文案，非空时进入错误态。
 * @param enabled 是否可用。
 * @param singleLine 是否单行。
 * @param leadingIcon 前置图标。
 * @param leadingContentDescription 前置图标描述。
 * @param trailingContent 尾部内容槽。
 * @param keyboardOptions 键盘选项。
 * @param keyboardActions 键盘动作。
 * @param outputTransformation 展示变换，例如密码掩码；不改变内部真实文本。
 */
@UiThread
@Composable
internal fun DuskInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    leadingIcon: ImageVector? = null,
    leadingContentDescription: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    outputTransformation: OutputTransformation? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val state = rememberTextFieldState(initialText = value)
    val glassEnabled = LocalDuskGlassThemeEnabled.current
    val isError = errorText != null
    val container = if (enabled) scheme.surface else scheme.surface.copy(alpha = 0.56f)
    val content = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        else -> scheme.onSurface
    }
    val borderColor = when {
        !enabled -> scheme.outline.copy(alpha = 0.32f)
        isError -> scheme.error
        focused -> scheme.primary
        else -> scheme.outlineVariant
    }
    val labelColor = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.38f)
        isError -> scheme.error
        focused -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val fieldModifier = modifier
        .then(if (isError) Modifier.semantics { error(errorText.orEmpty()) } else Modifier)
        .then(TextFieldStateSyncElement(state, value, onValueChange))
    val lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default
    val keyboardActionHandler = remember(keyboardActions, keyboardOptions.imeAction) {
        keyboardActions.toActionHandler(keyboardOptions.imeAction)
    }
    BasicTextField(
        state = state,
        modifier = fieldModifier,
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = content),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = keyboardActionHandler,
        lineLimits = lineLimits,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(if (enabled) scheme.primary else Color.Transparent),
        outputTransformation = outputTransformation,
        decorator = { innerTextField ->
            Column(Modifier.fillMaxWidth()) {
                DuskSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = duskThemeTokens().shapes.material.medium,
                    color = container,
                    contentColor = content,
                    border = BorderStroke(if (focused || isError) 1.5.dp else 1.dp, borderColor),
                    glassMaterial = if (glassEnabled) DuskGlassMaterial.FROSTED else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .defaultMinSize(minWidth = 0.dp, minHeight = 56.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (leadingIcon != null) {
                            DuskIcon(
                                imageVector = leadingIcon,
                                contentDescription = leadingContentDescription,
                                modifier = Modifier.size(20.dp),
                                tint = if (isError && enabled) scheme.error else content,
                            )
                            Spacer(Modifier.width(duskThemeTokens().spacing.sm))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            if (label != null) {
                                DuskText(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = labelColor,
                                    maxLines = 1,
                                )
                            }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (state.text.isEmpty() && placeholder != null) {
                                    DuskText(
                                        text = placeholder,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = content.copy(alpha = if (enabled) 0.52f else 0.30f),
                                        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                                    )
                                }
                                innerTextField()
                            }
                        }
                        if (trailingContent != null) {
                            Spacer(Modifier.width(duskThemeTokens().spacing.xs))
                            trailingContent()
                        }
                    }
                }
                val helper = errorText ?: supportingText
                if (helper != null) {
                    DuskText(
                        text = helper,
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) scheme.error else scheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
        },
    )
}

/** 把旧版 KeyboardActions 映射到状态式输入框的单一键盘动作处理器；未配置动作时返回 null 走默认行为。 */
private fun KeyboardActions.toActionHandler(imeAction: ImeAction): KeyboardActionHandler? {
    val action = when (imeAction) {
        ImeAction.Done -> onDone
        ImeAction.Go -> onGo
        ImeAction.Next -> onNext
        ImeAction.Previous -> onPrevious
        ImeAction.Search -> onSearch
        ImeAction.Send -> onSend
        else -> onDone ?: onGo ?: onNext ?: onPrevious ?: onSearch ?: onSend
    } ?: return null
    return KeyboardActionHandler { performDefaultAction ->
        val scope = object : KeyboardActionScope {
            override fun defaultKeyboardAction(imeAction: ImeAction) = performDefaultAction()
        }
        action(scope)
    }
}

/** 把状态式输入框与外部受控 value/onValueChange 对齐：读状态变化同步回调，外部值变化同步写入状态。 */
private class TextFieldStateSyncElement(
    private val state: TextFieldState,
    private val value: String,
    private val onValueChange: (String) -> Unit,
) : ModifierNodeElement<TextFieldStateSyncNode>() {
    override fun create(): TextFieldStateSyncNode = TextFieldStateSyncNode(state, value, onValueChange)

    override fun update(node: TextFieldStateSyncNode) = node.update(value, onValueChange)

    override fun equals(other: Any?): Boolean = false

    override fun hashCode(): Int = state.hashCode()

    override fun InspectorInfo.inspectableProperties() = Unit
}

private class TextFieldStateSyncNode(
    private val state: TextFieldState,
    value: String,
    private var onValueChange: (String) -> Unit,
) : Modifier.Node(), ObserverModifierNode {
    private var lastText: String = value

    override val shouldAutoInvalidate: Boolean
        get() = false

    fun update(value: String, onValueChange: (String) -> Unit) {
        this.onValueChange = onValueChange
        if (state.text.toString() != value) {
            lastText = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }

    override fun onAttach() = observe(notify = false)

    override fun onObservedReadsChanged() = observe(notify = true)

    private fun observe(notify: Boolean) {
        lateinit var text: String
        observeReads { text = state.text.toString() }
        if (text != lastText) {
            lastText = text
            if (notify) onValueChange(text)
        }
    }
}
