/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.message
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:02
 * @version 2.10.0
 * @description: 可替换的推送源与消息中心
 *
 * 按渠道和消息标识去重，重投保留已读状态。订阅的生命周期由宿主决定。
 */
package com.example.duskmvx.wanandroid.ui.modules.message

import kotlinx.coroutines.flow.*

data class Message(val id: String, val group: String, val title: String, val body: String, val read: Boolean = false) {
    init { require(id.isNotBlank() && group.isNotBlank() && title.isNotBlank()) }
}

fun interface MessageSource {
    fun messages(): Flow<Message>
}

class Messages(initial: List<Message> = emptyList()) {
    private val state = MutableStateFlow(initial.distinctBy { it.group to it.id })
    val items = state.asStateFlow()

    suspend fun collectFrom(source: MessageSource) = source.messages().collect(::receive)

    fun receive(message: Message) = state.update { current ->
        val old = current.find { it.group == message.group && it.id == message.id }
        listOf(message.copy(read = message.read || old?.read == true)) + current.filterNot { it == old }
    }

    /** 标识为空时更新整个分组。 */
    fun mark(group: String, read: Boolean, id: String? = null) = state.update { current ->
        current.map { if (it.group == group && (id == null || it.id == id)) it.copy(read = read) else it }
    }
}
