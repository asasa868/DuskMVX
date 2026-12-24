/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.message
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:02
 * @version 2.10.0
 * @description: 消息分组与已读操作
 *
 * 整行朗读状态和操作结果，长消息随字号换行。
 */
package com.example.duskmvx.wanandroid.ui.modules.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.duskmvx.wanandroid.ui.modules.common.*
import com.lzq.dusk.ui.token.DuskSpacing

class MessageLabels(
    val title: String, val empty: String, val read: String, val unread: String,
    val markRead: String, val markUnread: String, val readGroup: String,
)

@Composable
fun MessagePage(messages: Messages, labels: MessageLabels, modifier: Modifier = Modifier) {
    val items by messages.items.collectAsState()
    ModulePage(labels.title, modifier) {
        if (items.isEmpty()) Text(labels.empty)
        items.groupBy { it.group }.forEach { (group, entries) ->
            Text(group, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            entries.forEach { entry ->
                val status = if (entry.read) labels.read else labels.unread
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { stateDescription = status }
                        .clickable(role = Role.Button, onClickLabel = if (entry.read) labels.markUnread else labels.markRead) {
                            messages.mark(group, !entry.read, entry.id)
                        }.padding(vertical = DuskSpacing.sm),
                ) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    Text(entry.body)
                    Text(status, color = MaterialTheme.colorScheme.primary)
                }
            }
            Action(labels.readGroup + " " + group, entries.any { !it.read }) { messages.mark(group, true) }
        }
    }
}
