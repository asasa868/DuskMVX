/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.history
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 浏览足迹与历史页面
 *
 * 重复打开的条目移至首位，按配置截断列表。
 */
package com.example.duskmvx.wanandroid.ui.modules.history

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.duskmvx.wanandroid.ui.modules.common.*
import com.example.duskmvx.wanandroid.ui.modules.store.*

class History(private val store: RecordStore, private val limit: Int = 100) {
    init { require(limit > 0) }
    val items = store.items
    fun visit(item: Record) = store.update { old ->
        (listOf(item) + old.filterNot { it.id == item.id }).take(limit)
    }
    fun clear() = store.update { emptyList() }
}

@Composable
fun HistoryPage(
    history: History, title: String, empty: String, clear: String,
    modifier: Modifier = Modifier, onOpen: (Record) -> Unit,
) {
    val items by history.items.collectAsState()
    ModulePage(title, modifier) {
        if (items.isEmpty()) Text(empty) else Action(clear) { history.clear() }
        items.forEach { item -> Action(item.title) { onOpen(item) } }
    }
}
