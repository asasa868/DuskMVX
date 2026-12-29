/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:26
 * @version 2.3.0
 * @description: 媒体能力门面
 *
 * 门面只暴露播放器创建入口；配置在插件安装期冻结，未安装 `Media` 插件时
 * 创建播放器会抛出 [DuskMediaException]，不做静默降级。
 */
package com.lzq.dusk.media

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.lzq.dusk.media.config.DuskMediaRuntime
import com.lzq.dusk.media.player.DuskPlayer

/** 媒体能力门面，由 [com.lzq.dusk.Dusk.media] 返回。 */
object DuskMedia {
    /** 媒体插件是否已完成配置冻结。 */
    @get:AnyThread
    val isInstalled: Boolean
        get() = DuskMediaRuntime.isInstalled

    /**
     * 创建一个新的播放器实例。
     *
     * 每个实例独占底层播放内核、音频焦点与后台暂停观察者，并共享进程级边播边缓。
     * 使用完毕必须调用 [DuskPlayer.release]，否则会持续占用解码器与音频焦点。
     *
     * @throws DuskMediaException 媒体插件未安装时抛出。
     */
    @MainThread
    fun createPlayer(): DuskPlayer = DuskMediaRuntime.createPlayer()
}
