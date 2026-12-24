/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 示例假推送适配器与事件观察
 *
 * 不接任何厂商 SDK：适配器用 MutableSharedFlow 模拟 Token、透传消息与点击，
 * 设置页据此演示注册、注销与点击深链，设备用例断言点击后真实打开文章页。
 */
package com.example.duskmvx.wanandroid

import com.lzq.dusk.Dusk
import com.lzq.dusk.push.adapter.DuskPushChannelAdapter
import com.lzq.dusk.push.event.DuskPushMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 假推送通道：注册后立即就绪，消息与点击由设置页按钮触发。 */
class FakePushAdapter : DuskPushChannelAdapter {
    override val id: String = "demo"

    private val mutableToken = MutableStateFlow<String?>(null)
    override val token: StateFlow<String?> = mutableToken

    private val mutableMessages = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)
    override val messages: SharedFlow<DuskPushMessage> = mutableMessages

    private val mutableClicks = MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)
    override val clicks: SharedFlow<DuskPushMessage> = mutableClicks

    /** 设备用例可断言的注册次数。 */
    @Volatile
    var registerCalls: Int = 0
        private set

    /** 设备用例可断言的注销次数。 */
    @Volatile
    var unregisterCalls: Int = 0
        private set

    override suspend fun register() {
        registerCalls += 1
        mutableToken.value = "demo-token"
    }

    override suspend fun unregister() {
        unregisterCalls += 1
        mutableToken.value = null
    }

    /** 模拟一条透传消息。 */
    fun emitMessage(body: String) {
        mutableMessages.tryEmit(DuskPushMessage(channelId = id, title = "暮光阅读", body = body))
    }

    /** 模拟一次点击，URI 交给客户端按配置路由。 */
    fun emitClick(clickUri: String) {
        mutableClicks.tryEmit(
            DuskPushMessage(channelId = id, title = "点击跳转", body = clickUri, clickUri = clickUri),
        )
    }
}

/** 进程内推送事件观察器，只保留最近 20 条供设置页与设备用例断言。 */
object PushDemo {
    /** 示例适配器实例，宿主在设置页注册/注销。 */
    val adapter: FakePushAdapter = FakePushAdapter()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false

    private val mutableMessages = MutableStateFlow<List<DuskPushMessage>>(emptyList())

    /** 客户端汇聚后的透传消息。 */
    val messages: StateFlow<List<DuskPushMessage>> = mutableMessages.asStateFlow()

    private val mutableClicks = MutableStateFlow<List<DuskPushMessage>>(emptyList())

    /** 客户端汇聚后的点击事件。 */
    val clicks: StateFlow<List<DuskPushMessage>> = mutableClicks.asStateFlow()

    /** 在延迟插件激活后开始观察客户端汇聚结果；重复调用无副作用。 */
    fun start() {
        if (started) return
        val client = runCatching { Dusk.push().client() }.getOrNull() ?: return
        started = true
        scope.launch {
            client.messages.collect { message -> mutableMessages.update { (it + message).takeLast(20) } }
        }
        scope.launch {
            client.clicks.collect { message -> mutableClicks.update { (it + message).takeLast(20) } }
        }
    }

    /** 注册示例适配器。 */
    fun register() {
        Dusk.push().client().register(adapter)
    }

    /** 注销示例适配器。 */
    fun unregister() {
        Dusk.push().client().unregister(adapter.id)
    }

    /** 发送一条透传消息。 */
    fun sendMessage(body: String = "推送透传演示") {
        adapter.emitMessage(body)
    }

    /** 模拟点击 `dusk://article/<id>`。 */
    fun sendClick(articleId: Int = 3) {
        adapter.emitClick("dusk://article/$articleId")
    }

    /** 清空事件并注销通道，供设备用例隔离。 */
    fun reset() {
        val _ = runCatching { Dusk.push().client().unregister(adapter.id) }
        mutableMessages.value = emptyList()
        mutableClicks.value = emptyList()
    }
}
