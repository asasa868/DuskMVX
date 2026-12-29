/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 15:20
 * @version 2.5.0
 * @description: 页面级可恢复状态
 *
 * 把页面内需要跨进程死亡保留的值（滚动位置、筛选条件等）落在宿主已有的 `SavedStateHandle` 上，
 * 与 `DuskViewModel` 的恢复链路共用同一个句柄；不新增导航或存储依赖。
 */
package com.lzq.dusk.compose.page

import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.autoSaver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lzq.dusk.core.plugin.builtin.DuskLog

/** 一个键只保存一个值；需要同时保存滚动位置与筛选条件时，分别用不同的键调用本函数。 */
private const val LogTag = "DuskPageSavedState"

/**
 * 把页面状态绑定到 `SavedStateHandle`。
 *
 * 首次组合时优先读取 `savedStateHandle[key]` 并用 [saver] 还原，读不到或还原失败时才调用 [initial]；
 * 之后每次状态变化都会经 [saver] 编码写回同一个句柄，进程重建后由新组合读回。
 *
 * [saver] 与 [initial] 只在首次组合时参与还原，之后变化不会重建状态；
 * [saver] 编码结果必须是 Bundle 可承载的类型，否则进程重建时写入会失败。
 *
 * 与 `DuskViewModel` 接线：把 ViewModel 持有的同一个 `SavedStateHandle` 传进来即可，
 * 导航侧（Navigation3 或任意宿主）只需保证同一页面重建时句柄实例不变，不引入新的导航 API；
 * 需要同时保存滚动位置与筛选条件时，对两项分别调用本函数并使用不同的 [key]。
 *
 * @param key 句柄内的唯一键，建议带上页面前缀。
 * @param savedStateHandle 页面恢复句柄，通常与 `DuskViewModel` 使用同一个实例。
 * @param saver 编解码器，默认按 Compose 自动保存规则处理。
 * @param initial 句柄中没有可用值时的初始值。
 */
@UiThread
@Composable
fun <T> rememberDuskPageState(
    key: String,
    savedStateHandle: SavedStateHandle,
    saver: Saver<T, out Any> = autoSaver(),
    initial: () -> T,
): MutableState<T> {
    // 句柄里的历史值只保证是 Any，具体类型由 saver 还原时校验；这里放宽只影响读取路径。
    @Suppress("UNCHECKED_CAST")
    val readableSaver = saver as Saver<T, Any>
    val state = remember(key, savedStateHandle) {
        val restored = savedStateHandle.get<Any?>(key)?.let { stored ->
            runCatching { readableSaver.restore(stored) }
                .onFailure { DuskLog.w(LogTag, "页面状态还原失败，回退初始值：key=$key", it) }
                .getOrNull()
        }
        mutableStateOf(restored ?: initial())
    }
    fun write(value: T) {
        val saveable = with(saver) { SaveableScope.save(value) }
        if (saveable != null) {
            savedStateHandle[key] = saveable
        } else {
            savedStateHandle.remove<Any?>(key)
        }
    }

    // 组合里读取一次值，值变化时才会触发重组并把最新值写回句柄。
    val current = state.value
    SideEffect { write(current) }
    // 滚动位置这类原地变化的对象不会换实例，靠后台与离开组合两个时机补写。
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { write(state.value) }
    DisposableEffect(key, savedStateHandle) {
        onDispose { write(state.value) }
    }
    return state
}

/** 只用于判定任意值都可进入句柄，真正的类型约束由 [saver] 编码结果承担。 */
private object SaveableScope : SaverScope {
    override fun canBeSaved(value: Any): Boolean = true
}
