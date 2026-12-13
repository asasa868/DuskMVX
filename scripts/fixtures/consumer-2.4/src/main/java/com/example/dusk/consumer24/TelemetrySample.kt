/**
 * @projectName com.example.dusk.consumer24
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 2.4 埋点的外部消费示例
 *
 * 隐私门控关闭时事件、曝光与掉帧数据都静默丢弃且不补发；
 * Compose 曝光按「组合存活 + 已布局 + 尺寸非零」判定持续可见。
 */
package com.example.dusk.consumer24

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lzq.dusk.Dusk
import com.lzq.dusk.telemetry.compose.duskExposure

/** 埋点的消费示例。 */
object TelemetrySample {
    // region snippet:telemetry.consent
    /** 用户同意隐私政策后再打开门控；关闭会立即停止事件投递与 JankStats。 */
    fun grantConsent(granted: Boolean) = Dusk.telemetry().setConsent(granted)

    /** 发送业务事件与页面事件；未同意时静默丢弃。 */
    fun trackArticleOpen(articleId: Long) {
        Dusk.telemetry().track("article.open", mapOf("id" to articleId.toString()))
        Dusk.telemetry().screen("article")
    }

    /** 首屏绘制完成时调用，同一 Activity 实例幂等。 */
    fun reportFirstFrame() = Dusk.telemetry().reportFullyDrawn()
    // endregion

    /** 把崩溃显式交给宿主配置的上报实现；未配置时无动作。 */
    fun reportCrash(error: Throwable) =
        Dusk.telemetry().reportCrash(error, mapOf("scene" to "reader"))

    // region snippet:telemetry.exposure
    /** Compose 曝光：持续可见达到配置阈值才上报一次，离开组合立即取消计时。 */
    @Composable
    fun ArticleBanner(articleId: Long) {
        Box(Modifier.duskExposure("article.banner.$articleId", mapOf("id" to articleId.toString())))
    }
    // endregion
}
