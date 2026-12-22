/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules.search
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 搜索历史和可替换的结果页
 *
 * 搜索与浏览分开存储，成功后才写入关键词。结果槽允许接管整块列表。
 */
package com.example.duskmvx.wanandroid.ui.modules.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.lzq.dusk.ui.component.feedback.DuskSkeleton
import com.lzq.dusk.ui.component.input.DuskTextField
import com.example.duskmvx.wanandroid.ui.modules.common.*
import com.example.duskmvx.wanandroid.ui.modules.store.*

fun interface SearchSource {
    suspend fun find(query: String): List<Record>
}

class LocalSearch(private val records: List<Record>) : SearchSource {
    override suspend fun find(query: String) = records.filter { it.title.contains(query, ignoreCase = true) }
}

class Search(private val store: RecordStore, private val source: SearchSource, private val limit: Int = 20) {
    init { require(limit > 0) }
    val history = store.items
    fun clear() = store.update { emptyList() }
    suspend fun submit(input: String): List<Record> {
        val query = input.trim()
        require(query.isNotEmpty())
        val results = source.find(query)
        store.update { old -> (listOf(Record(query, query)) + old.filterNot { it.id == query }).take(limit) }
        return results
    }
}

class SearchLabels(
    val title: String, val query: String, val submit: String, val history: String,
    val clear: String, val empty: String, val error: String, val loading: String,
)

@Composable
fun SearchPage(
    search: Search, labels: SearchLabels, modifier: Modifier = Modifier,
    onOpen: (Record) -> Unit, results: (@Composable (List<Record>) -> Unit)? = null,
) = key(search) {
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Record>?>(null) }
    val history by search.history.collectAsState()
    val operation = rememberOperation()
    fun submit(value: String) {
        query = value
        found = null
        operation.start {
            found = search.submit(value)
            true
        }
    }
    ModulePage(labels.title, modifier) {
        DuskTextField(query, { query = it; found = null }, Modifier.fillMaxWidth(),
            label = labels.query, enabled = !operation.busy)
        Action(labels.submit, query.isNotBlank() && !operation.busy, primary = true) { submit(query) }
        val rows = found
        when {
            operation.busy -> {
                Notice(labels.loading)
                DuskSkeleton()
            }
            operation.failed -> Notice(labels.error)
            rows == null -> if (history.isNotEmpty()) {
                Text(labels.history)
                Action(labels.clear) { search.clear() }
                history.forEach { item -> Action(item.title) { submit(item.title) } }
            }
            rows.isEmpty() -> Notice(labels.empty)
            results != null -> results(rows)
            else -> rows.forEach { item -> Action(item.title) { onOpen(item) } }
        }
    }
}
