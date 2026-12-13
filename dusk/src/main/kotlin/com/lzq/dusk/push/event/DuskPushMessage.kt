/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 与厂商无关的推送消息模型
 *
 * 通道适配器把各家 SDK 的消息统一成该模型；data 原样保留通道下发的键值，
 * clickUri 为空表示这条消息没有可路由的落地页。
 */
package com.lzq.dusk.push.event

/** 一条推送消息。 */
data class DuskPushMessage(
    /** 产生该消息的通道标识，与 [com.lzq.dusk.push.adapter.DuskPushChannelAdapter.id] 对应。 */
    val channelId: String,
    /** 通知标题；透传消息可为空。 */
    val title: String? = null,
    /** 通知正文；透传消息可为空。 */
    val body: String? = null,
    /** 通道透传的业务数据。 */
    val data: Map<String, String> = emptyMap(),
    /** 点击后交给 URI 路由的地址；为空表示不导航。 */
    val clickUri: String? = null,
)
