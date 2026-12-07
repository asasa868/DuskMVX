package com.example.main_compose.content

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageEffectSource
import com.lzq.dawn.page.PageStateSource
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskHandle
import com.lzq.dawn.page.TaskPolicy
import java.util.Collections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 横幅内容的不可变副本，不借用网络实体。 */
data class ContentItem(val id: Int, val title: String, val url: String)

/** 编辑查询与已经呈现的查询分开，避免把旧结果标为新结果。 */
data class ContentListState(
    val query: String = "",
    val sourceItems: List<ContentItem> = emptyList(),
    val visibleItems: List<ContentItem> = emptyList(),
    val sourceRevision: Long = 0,
    val visibleQuery: String = "",
    val visibleRevision: Long = 0,
    val hasLoaded: Boolean = false,
    val loadError: String? = null,
    val searchError: String? = null,
    val lastSuccessAt: Long? = null,
)

/** 仅供当前活跃页面即时处理的零重放提示。 */
sealed interface ContentListEffect {
    data class Message(val text: String) : ContentListEffect
}

/** 宿主提供数据源；不得持有页面、绑定或导航回调。 */
fun interface ContentRepository {
    suspend fun load(): List<ContentItem>
}

/** 可替换的本地筛选，便于验证取消不合作及跨键竞争。 */
fun interface ContentFilter {
    suspend fun filter(items: List<ContentItem>, query: String): List<ContentItem>
}

/** 示例依赖方向由宿主指向页面模块，工厂只能捕获应用级资源。 */
interface ContentDemoDependencies {
    fun contentViewModelFactory(): ViewModelProvider.Factory
}

/** 两种界面共用的模型；首次加载与任务只属于模型寿命。 */
class ContentListViewModel(
    private val repository: ContentRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val filter: ContentFilter = ContentFilter { items, query ->
        items.filter { it.title.contains(query.trim(), ignoreCase = true) }
    },
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(), PageStateSource<ContentListState>, PageEffectSource<ContentListEffect> {
    private val controller = PageController<ContentListState, ContentListEffect>(ContentListState(), viewModelScope)
    override val state = controller.state
    override val effects = controller.effects
    val tasks = controller.tasks

    init { refresh() }

    /** 相同编辑值不重复启动搜索；输入不访问网络。 */
    fun onQueryChanged(query: String) {
        if (state.value.query == query) return
        controller.updateState { it.copy(query = query) }
        search()
    }

    /** 接受的任务内部才清理加载错误，重复触发不会改变原任务。 */
    fun refresh(): TaskHandle = controller.launchTask(REFRESH_KEY, TaskPolicy.IGNORE_WHILE_RUNNING,
        TaskFailure { task, error -> task.updateState { it.copy(loadError = error.message ?: "加载失败") } },
        PageTask { task ->
            task.updateState { it.copy(loadError = null) }
            val items = withContext(dispatcher) { repository.load().snapshot() }
            val submitted = task.updateState {
                it.copy(sourceItems = items, sourceRevision = it.sourceRevision + 1, hasLoaded = true,
                    loadError = null, lastSuccessAt = clock())
            }
            if (submitted) {
                // 归约器外读取最新查询重筛；提示背压不能挡住数据提交。
                search()
                task.emitEffect(ContentListEffect.Message("刷新成功"))
            }
        },
    )

    /** 筛选错误只重试筛选；加载错误才重试仓库。 */
    fun retry(): TaskHandle = if (state.value.searchError != null) search() else refresh()

    private fun search(): TaskHandle {
        val captured = state.value
        fun ContentListState.matches() = query == captured.query && sourceRevision == captured.sourceRevision
        return controller.launchTask(SEARCH_KEY, TaskPolicy.LATEST,
            TaskFailure { task, error ->
                task.updateState { if (it.matches()) it.copy(searchError = error.message ?: "筛选失败") else it }
            },
            PageTask { task ->
                task.updateState { if (it.matches()) it.copy(searchError = null) else it }
                val items = withContext(dispatcher) { filter.filter(captured.sourceItems, captured.query).snapshot() }
                task.updateState {
                    if (it.matches()) it.copy(visibleItems = items, visibleQuery = captured.query,
                        visibleRevision = captured.sourceRevision, searchError = null) else it
                }
            },
        )
    }

    companion object {
        const val REFRESH_KEY = "content:refresh"
        const val SEARCH_KEY = "content:search"

        /** 工厂每个所有者只创建一个模型，不捕获界面引用。 */
        fun factory(repository: ContentRepository): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ContentListViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return ContentListViewModel(repository) as T
            }
        }
    }
}

private fun List<ContentItem>.snapshot(): List<ContentItem> = Collections.unmodifiableList(map { it.copy() })
