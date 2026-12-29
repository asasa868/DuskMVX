/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 厂商推送通道适配 SPI
 *
 * 宿主为每家通道实现一个适配器并注册到 [com.lzq.dusk.push.client.DuskPushClient]：
 * 适配器只负责把 SDK 回调转成 Flow，令牌、消息与点击的统一汇聚由客户端完成。
 */
package com.lzq.dusk.push.adapter

import androidx.annotation.MainThread
import com.lzq.dusk.push.event.DuskPushMessage
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 单个推送通道的适配契约。 */
interface DuskPushChannelAdapter {
    /** 通道稳定标识，同一客户端内唯一。 */
    val id: String

    /** 通道 Token；空值表示尚未就绪。 */
    val token: StateFlow<String?>

    /** 透传消息流。 */
    val messages: SharedFlow<DuskPushMessage>

    /** 点击事件流，由宿主通道回调转发。 */
    val clicks: SharedFlow<DuskPushMessage>

    /** 向通道注册并开始接收消息。普通失败时客户端会调用 [unregister] 清理本次注册。 */
    @MainThread
    suspend fun register()

    /** 注销本实例的通道并停止接收消息，即使本次注册只完成了一部分也应能安全调用。 */
    @MainThread
    suspend fun unregister()
}
