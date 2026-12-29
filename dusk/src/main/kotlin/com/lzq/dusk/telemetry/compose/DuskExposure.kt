/**
 * @projectName com.lzq.dusk.telemetry
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: Compose 曝光修饰符
 *
 * 以组合存活、布局已挂载且尺寸非零作为「可见」口径，持续达到阈值才上报一次；
 * 离开组合、尺寸归零或同意关闭都会立即取消计时，不补发。
 */
package com.lzq.dusk.telemetry.compose

import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import com.lzq.dusk.telemetry.plugin.TelemetryRuntime

/**
 * 为一个可组合项声明曝光埋点。
 *
 * 可见性判定口径：组合项仍在组合中、已通过布局挂载到窗口且宽高都大于零。
 * 该口径不处理被其它组件遮挡、被滚动容器裁剪但仍参与布局的情况；
 * 需要更严格的可见比例时，应由调用方结合滚动状态自行控制是否附加该修饰符。
 *
 * 同一 [key] 在同一个组合实例内只上报一次；离开组合后重新进入会重新计时。
 * 同意关闭时不计时、不上报，恢复同意后重新开始计时。
 *
 * @param key 曝光唯一标识，随事件属性 `key` 上送。
 * @param properties 额外事件属性。
 */
@UiThread
@Composable
fun Modifier.duskExposure(key: String, properties: Map<String, String> = emptyMap()): Modifier = composed {
    val runtime = TelemetryRuntime.state()
    val consent by runtime.consent.collectAsState()
    var visible by remember(key) { mutableStateOf(false) }
    val tracker = remember(key) { DuskExposureTracker(runtime.exposureMinVisibleNanos) }
    LaunchedEffect(key, visible, consent) {
        if (!visible || !consent) {
            tracker.reset()
            return@LaunchedEffect
        }
        while (!tracker.reported) {
            val fired = withFrameNanos { now -> tracker.onFrame(now) }
            if (fired) {
                runtime.trackExposure(key, properties)
                break
            }
        }
    }
    onGloballyPositioned { coordinates ->
        val nowVisible = coordinates.isAttached && coordinates.size.width > 0 && coordinates.size.height > 0
        if (nowVisible != visible) visible = nowVisible
    }
}

/**
 * 曝光计时器。
 *
 * 把「首帧基准 + 阈值判定 + 只上报一次」从 Compose 中独立出来，
 * 便于用确定性时钟验证计时语义。
 */
internal class DuskExposureTracker(private val thresholdNanos: Long) {
    private var startedAtNanos: Long? = null

    /** 是否已经上报过；上报后不再响应任何帧。 */
    var reported: Boolean = false
        private set

    /**
     * 消费一帧，返回本帧是否达到阈值并应上报。
     *
     * 第一帧只建立基准；之后累计时长达到阈值时返回一次 `true`。
     */
    fun onFrame(nowNanos: Long): Boolean {
        if (reported) return false
        val startedAt = startedAtNanos
        if (startedAt == null) {
            startedAtNanos = nowNanos
            return thresholdNanos <= 0L && markReported()
        }
        if (nowNanos - startedAt >= thresholdNanos) return markReported()
        return false
    }

    /** 取消当前计时并允许重新开始；已经上报过的状态保持不变。 */
    fun reset() {
        startedAtNanos = null
    }

    private fun markReported(): Boolean {
        reported = true
        return true
    }
}
