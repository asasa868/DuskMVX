/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.favorite
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 收藏夹及收藏页
 *
 * 同一标识只保留一条，删除和打开操作相互独立。
 */
package com.example.duskmvx.wanandroid.ui.modules.favorite

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.duskmvx.wanandroid.ui.modules.common.*
import com.example.duskmvx.wanandroid.ui.modules.store.*

class Favorites(private val store: RecordStore) {
    val items = store.items
    fun add(item: Record) = store.update { old -> listOf(item) + old.filterNot { it.id == item.id } }
    fun remove(id: String) = store.update { old -> old.filterNot { it.id == id } }
}

@Composable
fun FavoritesPage(
    favorites: Favorites, title: String, empty: String, remove: String,
    modifier: Modifier = Modifier, onOpen: (Record) -> Unit,
) {
    val items by favorites.items.collectAsState()
    ModulePage(title, modifier) {
        if (items.isEmpty()) Text(empty)
        items.forEach { item ->
            Action(item.title, primary = true) { onOpen(item) }
            Action(remove + " " + item.title) { favorites.remove(item.id) }
        }
    }
}
