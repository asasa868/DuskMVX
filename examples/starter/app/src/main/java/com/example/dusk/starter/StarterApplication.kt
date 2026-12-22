/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:07
 * @version 2.7.0
 * @description: 应用级账号与推送接入
 *
 * 界面库保持轻量，宿主显式连接认证、网络和推送门面。
 */
package com.example.dusk.starter

import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.core.notification.DuskDefaultChannel
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.push.event.DuskPushMessage
import com.lzq.dusk.push.plugin.PushPlugin
import com.example.duskmvx.wanandroid.ui.modules.account.Accounts
import com.example.duskmvx.wanandroid.ui.modules.message.*
import com.example.duskmvx.wanandroid.ui.modules.settings.*
import kotlinx.coroutines.flow.*
import java.util.UUID

class StarterApplication : DuskApplication() {
    val accounts = Accounts(DemoGateway())
    val settings = MemorySettings(listOf(Setting("dark", "深色模式", false), Setting("push", "接收消息", false)))
    val feedback = LocalFeedback()
    val inbox = Messages(listOf(Message("welcome", "书房", "欢迎来到晨读", "打开文章后可加入收藏。")))

    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.install(CorePlugin) { debug = false }
        builder.install(PushPlugin) { autoRouteClicks = false }
    }
}

// region snippet:starter.push
internal class StarterPush : MessageSource {
    override fun messages(): Flow<Message> {
        Dusk.activateDeferred()
        val channels = Dusk.notifications()
        channels.ensure(channels.defaults.getValue(DuskDefaultChannel.MESSAGE))
        return Dusk.push().client().messages.mapNotNull { it.toInbox() }
    }
}

internal fun DuskPushMessage.toInbox(): Message? {
    if (channelId.isBlank() || title.isNullOrBlank() && body.isNullOrBlank()) return null
    return Message(
        data["id"]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
        channelId, title?.takeIf { it.isNotBlank() } ?: "新消息", body.orEmpty(),
    )
}
// endregion snippet:starter.push
