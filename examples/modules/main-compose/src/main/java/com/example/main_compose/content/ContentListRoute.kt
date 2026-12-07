package com.example.main_compose.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dawn.page.TaskSnapshot
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 官方生命周期收集配方；所有者变化才重启，回调变化不会重建订阅。 */
@Composable
fun ContentListRoute(
    stateSource: StateFlow<ContentListState>,
    taskSource: StateFlow<TaskSnapshot>,
    effectSource: SharedFlow<ContentListEffect>,
    onQueryChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onMessage: (String) -> Unit,
    onOpenItem: (Int, String) -> Unit,
    collectionOwner: LifecycleOwner = LocalLifecycleOwner.current,
) {
    val state by stateSource.collectAsStateWithLifecycle(collectionOwner, Lifecycle.State.STARTED)
    val tasks by taskSource.collectAsStateWithLifecycle(collectionOwner, Lifecycle.State.STARTED)
    val currentOnMessage by rememberUpdatedState(onMessage)
    LaunchedEffect(effectSource, collectionOwner) {
        collectionOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            effectSource.collect { effect ->
                when (effect) { is ContentListEffect.Message -> currentOnMessage(effect.text) }
            }
        }
    }
    ContentListScreen(state, tasks, onQueryChanged, onRefresh, onRetry, onOpenItem)
}

/** 纯展示不创建模型、任务或网络；预览同样只传静态值。 */
@Composable
fun ContentListScreen(
    state: ContentListState,
    tasks: TaskSnapshot,
    onQueryChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenItem: (Int, String) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("横幅列表 · 本地标题搜索", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(value = state.query, onValueChange = onQueryChanged,
            label = { Text("搜索标题") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("content-query"))
        Row {
            Button(onClick = onRefresh, modifier = Modifier.testTag("content-refresh")) { Text("刷新") }
            Button(onClick = { onQueryChanged("") }, modifier = Modifier.testTag("content-clear")) { Text("清空") }
        }
        Text(contentStatus(state, tasks), Modifier.testTag("content-status"))
        state.loadError?.let { Text("加载失败：$it", Modifier.testTag("content-load-error")) }
        state.searchError?.let { Text("筛选失败：$it", Modifier.testTag("content-search-error")) }
        if (state.loadError != null || state.searchError != null) {
            Button(onClick = onRetry, modifier = Modifier.testTag("content-retry")) { Text("重试") }
        }
        if (state.hasLoaded && state.visibleItems.isEmpty() && state.searchError == null &&
            state.visibleQuery == state.query && state.visibleRevision == state.sourceRevision) {
            Text(if (state.sourceItems.isEmpty()) "暂无内容" else "没有匹配标题", Modifier.testTag("content-empty"))
        }
        LazyColumn(Modifier.weight(1f).testTag("content-list")) {
            items(state.visibleItems, key = { it.id }) { item ->
                Column(Modifier.fillMaxWidth().clickable { onOpenItem(item.id, item.url) }
                    .padding(vertical = 12.dp).testTag("content-item-${item.id}")) {
                    Text("${item.id} · ${item.title}")
                    Text(item.url, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ContentPreview() {
    MaterialTheme { ContentListScreen(ContentListState(), TaskSnapshot(emptyMap()), {}, {}, {}, { _, _ -> }) }
}
