/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:23
 * @version 2.3.0
 * @description: 媒体能力异常
 *
 * 只在能力不可用（插件未安装）或用法错误时抛出，播放失败一律走状态机，
 * 不通过异常打断调用方。
 */
package com.lzq.dusk.media.player

/**
 * 媒体能力的显式异常。
 *
 * @param message 面向开发者的中文说明。
 * @param cause 原始异常，可为空。
 */
class DuskMediaException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)
