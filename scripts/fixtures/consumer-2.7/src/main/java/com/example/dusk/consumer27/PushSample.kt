/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.7.0
 * @description: 2.4 推送通道适配器的外部消费示例
 *
 * 插件默认 DEFERRED，`Application` 阶段不注册任何通道；宿主确认隐私后
 * 调用 `Dusk.activateDeferred()`，再按需注册厂商适配器。
 */
package com.example.dusk.consumer27

import com.lzq.dusk.Dusk
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 推送适配与注册的消费示例。 */
object PushSample {
    // region snippet:push.adapter
    /** 厂商 SDK 适配器：把 Token、透传消息与点击统一成框架契约。 */
    class DemoAdapter : DuskPushChannelAdapter {
        override val id: String = "consumer27-demo"

        private val mutableToken = MutableStateFlow<String?>(null)
        override val token: StateFlow<String?> = mutableToken

        override val messages: SharedFlow<DuskPushMessage> =
            MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)

        override val clicks: SharedFlow<DuskPushMessage> =
            MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)

        override suspend fun register() {
            // 真实适配器在这里调用厂商 SDK 的注册接口并回填 Token。
            mutableToken.value = "demo-token"
        }

        override suspend fun unregister() {
            mutableToken.value = null
        }
    }
    // endregion

    // region snippet:push.register
    /** 门控通过后注册适配器；点击携带 clickUri 时自动交给 core 的 URI 路由表。 */
    fun register(adapter: DuskPushChannelAdapter) = Dusk.push().client().register(adapter)
    // endregion
}
