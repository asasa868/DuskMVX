/**
 * @projectName com.lzq.dusk.ui.token
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:45
 * @version 2.6.0
 * @description: 减少动效
 *
 * 监听系统动画倍率变化，退出组合时注销观察者。宿主也可主动减少动效。
 */
package com.lzq.dusk.ui.token

import androidx.annotation.UiThread
import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** 宿主可以为低刺激显示模式显式关闭动效。 */
val LocalDuskReducedMotion = compositionLocalOf { false }

/** 主题根部共享系统监听，避免每个玻璃控件各自注册观察者。 */
internal val LocalDuskResolvedMotion = compositionLocalOf<Boolean?> { null }

/** 尊重系统关闭动画的设置，避免无限动画持续重绘。 */
@UiThread
@Composable
fun duskReducedMotion(): Boolean {
    if (LocalDuskReducedMotion.current) return true
    LocalDuskResolvedMotion.current?.let { return it }
    val resolver = LocalContext.current.contentResolver
    val reduced by produceState(!ValueAnimator.areAnimatorsEnabled(), resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        observer.onChange(false)
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
