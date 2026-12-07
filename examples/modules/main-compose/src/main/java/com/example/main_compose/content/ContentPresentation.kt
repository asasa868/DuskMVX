package com.example.main_compose.content

import com.lzq.dawn.page.TaskSnapshot

/** 状态文字在两类界面一致，任务计数包含尚未退出的取消任务。 */
fun contentStatus(state: ContentListState, tasks: TaskSnapshot): String = buildString {
    append(if ((tasks.activeByKey[ContentListViewModel.REFRESH_KEY] ?: 0) > 0) "正在刷新" else "刷新空闲")
    if ((tasks.activeByKey[ContentListViewModel.SEARCH_KEY] ?: 0) > 0 ||
        state.query != state.visibleQuery || state.sourceRevision != state.visibleRevision) append("；正在筛选")
    append("；呈现查询：${state.visibleQuery}；版本：${state.visibleRevision}")
    state.lastSuccessAt?.let { append("；成功时间：$it") }
}

