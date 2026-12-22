/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.settings
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 设置、关于、协议与反馈
 *
 * 开关来源与提交入口由宿主提供，失败保留草稿，成功清除。
 */
package com.example.duskmvx.wanandroid.ui.modules.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.input.DuskSwitch
import com.lzq.dusk.ui.component.input.DuskTextField
import com.example.duskmvx.wanandroid.ui.modules.common.*
import kotlinx.coroutines.flow.*

data class Setting(val id: String, val label: String, val checked: Boolean) {
    init { require(id.isNotBlank() && label.isNotBlank()) }
}

interface SettingsSource {
    val items: StateFlow<List<Setting>>
    fun set(id: String, checked: Boolean)
}

class MemorySettings(initial: List<Setting>) : SettingsSource {
    init { require(initial.distinctBy { it.id }.size == initial.size) }
    private val state = MutableStateFlow(initial.toList())
    override val items = state.asStateFlow()
    override fun set(id: String, checked: Boolean) = state.update { list ->
        list.map { if (it.id == id) it.copy(checked = checked) else it }
    }
}

fun interface FeedbackGateway {
    suspend fun submit(text: String): Boolean
}

class LocalFeedback : FeedbackGateway {
    private val state = MutableStateFlow<List<String>>(emptyList())
    val submissions = state.asStateFlow()
    override suspend fun submit(text: String): Boolean {
        if (text.isBlank()) return false
        state.update { it + text.trim() }
        return true
    }
}

@Composable
fun SettingsPage(
    source: SettingsSource, title: String, modifier: Modifier = Modifier,
    links: @Composable () -> Unit = {},
) {
    val items by source.items.collectAsState()
    ModulePage(title, modifier) {
        items.forEach { item ->
            DuskSwitch(item.checked, { source.set(item.id, it) }, label = item.label)
        }
        links()
    }
}

@Composable
fun AboutPage(
    title: String, name: String, version: String, description: String, modifier: Modifier = Modifier,
    links: @Composable () -> Unit = {},
) = ModulePage(title, modifier) {
    Text(name)
    Text(version)
    Text(description)
    links()
}

@Composable
fun AgreementPage(title: String, body: String, modifier: Modifier = Modifier) = ModulePage(title, modifier) {
    Text(body)
}

@Composable
fun FeedbackPage(
    gateway: FeedbackGateway, title: String, prompt: String, submit: String, success: String, error: String,
    modifier: Modifier = Modifier,
) = key(gateway) {
    var draft by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    val operation = rememberOperation()
    ModulePage(title, modifier) {
        DuskTextField(draft, { draft = it; sent = false }, Modifier.fillMaxWidth(), label = prompt,
            singleLine = false, enabled = !operation.busy)
        Action(submit, draft.isNotBlank() && !operation.busy, primary = true) {
            operation.start {
                sent = gateway.submit(draft.trim())
                if (sent) draft = ""
                sent
            }
        }
        if (operation.failed) Notice(error) else if (sent) Notice(success)
    }
}
