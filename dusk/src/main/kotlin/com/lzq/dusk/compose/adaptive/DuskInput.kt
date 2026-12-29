/**
 * @projectName com.lzq.dusk.compose.adaptive
 * @author Lzq
 * @date Created by Lzq on 2026/12/15 16:51
 * @version 2.8.0
 * @description 桌面和外设的焦点命令
 *
 * 仅处理聚焦区域内未被子控件消费的事件，指针观察不截获手势。
 */
package com.lzq.dusk.compose.adaptive

import android.view.KeyEvent
import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.foundation.focusable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/** 未绑定操作时，由系统继续分发。 */
enum class DuskCommand { ACTIVATE, DISMISS, SEARCH, NEXT, PREVIOUS, CONTEXT_MENU }

/** 普通确认键和手柄只响应首次按下，避免长按重复提交。 */
@AnyThread
fun duskCommand(event: KeyEvent): DuskCommand? {
    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return null
    if (event.hasModifiers(KeyEvent.META_CTRL_ON) && event.keyCode == KeyEvent.KEYCODE_F) return DuskCommand.SEARCH
    if (event.hasModifiers(KeyEvent.META_SHIFT_ON) && event.keyCode == KeyEvent.KEYCODE_TAB) return DuskCommand.PREVIOUS
    if (!event.hasNoModifiers()) return null
    return when (event.keyCode) {
        KeyEvent.KEYCODE_TAB -> DuskCommand.NEXT
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_BUTTON_A -> DuskCommand.ACTIVATE
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> DuskCommand.DISMISS
        KeyEvent.KEYCODE_MENU -> DuskCommand.CONTEXT_MENU
        else -> null
    }
}

/** 用在独立的焦点区域。方向键沿用系统空间导航，鼠标和笔的按下、悬停、滚动可独立观察。 */
@UiThread
fun Modifier.duskInput(
    onPointer: (PointerType, PointerEventType) -> Unit = { _, _ -> },
    onCommand: (DuskCommand) -> Boolean,
): Modifier = composed {
    val focus = LocalFocusManager.current
    val observer by rememberUpdatedState(onPointer)
    this.onKeyEvent {
        when (val command = duskCommand(it.nativeKeyEvent)) {
            null -> false
            DuskCommand.NEXT -> focus.moveFocus(FocusDirection.Next)
            DuskCommand.PREVIOUS -> focus.moveFocus(FocusDirection.Previous)
            else -> onCommand(command)
        }
    }.focusable().pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.firstOrNull()?.let { observer(it.type, event.type) }
            }
        }
    }
}
