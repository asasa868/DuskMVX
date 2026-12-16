/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:58
 * @version 2.6.0
 * @description: 分组和分页阅读列表
 *
 * 同一份书单支持异构分组与分页模式，归档和调整顺序后同步数据源。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.button.DuskButtonVariant
import com.lzq.dusk.ui.component.feedback.DuskEmptyState
import com.lzq.dusk.ui.token.DuskDensity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.ui.component.display.DuskListItem
import com.lzq.dusk.ui.component.display.DuskSectionHeader
import com.lzq.dusk.ui.component.list.DuskActionRow
import com.lzq.dusk.ui.component.list.duskGroupedItems
import com.lzq.dusk.ui.component.page.DuskPagedList
import com.lzq.dusk.ui.page.DuskListPageScaffold

@Composable
internal fun ReadingListGallery(modifier: Modifier, close: () -> Unit) {
    var paged by remember { mutableStateOf(false) }
    var books by remember { mutableStateOf((1..18).toList()) }
    val controller = remember(books) {
        val snapshot = books
        PageListController<Int>(pageSize = 8) { page, size -> snapshot.drop((page - 1) * size).take(size) }
    }
    DisposableEffect(controller) { onDispose { controller.close() } }
    LaunchedEffect(controller, paged) { if (paged) controller.refresh() }
    fun group(id: Int) = if (id <= 9) "正在阅读" else "稍后阅读"
    val row: @Composable (Int) -> Unit = { id ->
        val peers = books.filter { group(it) == group(id) }
        val index = peers.indexOf(id)
        if (index >= 0) {
            DuskActionRow(index, peers.size, onMove = { target ->
                val destination = books.indexOf(peers[target])
                books = books.toMutableList().apply { remove(id); add(destination, id) }
            }, moveUp = "上移", moveDown = "下移", swipeLabel = "归档", onSwipe = { books = books - id }) {
                if (id % 2 == 0) DuskListItem("文章 $id", supportingText = "长按排序，侧滑归档")
                else DuskListItem("书摘 $id", trailingText = group(id))
            }
        }
    }
    DuskListPageScaffold(
        title = "列表页", modifier = modifier, onBack = close, backContentDescription = "返回",
        actions = { DuskButton(if (paged) "分组" else "分页",{ paged = !paged },variant=DuskButtonVariant.TEXT) },
    ) {
        when {
            books.isEmpty() -> DuskEmptyState("已全部归档",description="把读过的留在心里，下一篇好内容正在路上。")
            paged -> DuskPagedList(controller, contentPadding=PaddingValues(DuskDensity.page), itemKey = { it }, itemContent = row)
            else -> LazyColumn(contentPadding=PaddingValues(DuskDensity.page),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                item {WanPageHeading("一本书，一段好时光", "正在读的与稍后读的，都可以从容安排。")}
                duskGroupedItems(books, { it.toString() }, ::group, { (it % 2).toString() }, { DuskSectionHeader(it) }, row)
            }
        }
    }
}
