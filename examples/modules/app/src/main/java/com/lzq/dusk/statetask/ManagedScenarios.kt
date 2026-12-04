package com.lzq.dusk.statetask

import androidx.lifecycle.viewModelScope
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageEffectSource
import com.lzq.dawn.page.PageStateSource
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskHandle
import com.lzq.dawn.page.TaskPolicy
import kotlinx.coroutines.flow.collect

internal data class ManagedPageState(
    val query: String = "",
    val searchResult: SearchResult? = null,
    val searchError: String? = null,
    val refreshValue: String? = null,
    val refreshError: String? = null,
    val regions: ParallelSnapshot = ParallelSnapshot(),
)

/** 组合到旧回调模型的可选控制器；继承的旧请求函数仍保持原行为。 */
internal class ManagedScenariosViewModel(private val repository: ScenarioRepository = ScenarioRepository()) :
    BaseMvvmViewModel<ScenarioRepository>(), PageStateSource<ManagedPageState>, PageEffectSource<String> {
    private val controller = PageController<ManagedPageState, String>(ManagedPageState(), viewModelScope)
    override val state = controller.state
    override val effects = controller.effects
    val tasks = controller.tasks

    override fun createModel() = repository

    fun search(query: String): TaskHandle {
        controller.updateState { it.copy(query = query, searchError = null) }
        return controller.launchTask("search", TaskPolicy.LATEST, TaskFailure { task, error ->
            task.updateState { it.copy(searchError = error.message) }
        }, PageTask { task ->
            mModel.search(query).collect { value ->
                task.updateState { it.copy(searchResult = SearchResult(query, value), searchError = null) }
            }
        })
    }

    fun refresh(): TaskHandle = controller.launchTask("refresh", TaskPolicy.IGNORE_WHILE_RUNNING,
        TaskFailure { task, error -> task.updateState { it.copy(refreshError = error.message) } },
        PageTask { task ->
            task.updateState { it.copy(refreshError = null) }
            mModel.refresh().collect { value -> task.updateState { it.copy(refreshValue = value) } }
            task.emitEffect("刷新完成")
        },
    )

    fun loadRegions(failRight: Boolean = false): Pair<TaskHandle, TaskHandle> =
        loadRegion("left", "left") to loadRegion("right", if (failRight) "right-error" else "right")

    private fun loadRegion(region: String, requestKey: String): TaskHandle = controller.launchTask(
        "region:$region", TaskPolicy.PARALLEL,
        TaskFailure { task, error ->
            task.updateState { old ->
                val previous = if (region == "left") old.regions.left else old.regions.right
                old.withRegion(region, previous.copy(error = error.message))
            }
        },
        PageTask { task ->
            task.updateState { old ->
                val previous = if (region == "left") old.regions.left else old.regions.right
                old.withRegion(region, previous.copy(error = null))
            }
            mModel.region(requestKey).collect { value ->
                task.updateState { it.withRegion(region, RegionSnapshot(data = value)) }
            }
        },
    )

    private fun ManagedPageState.withRegion(region: String, value: RegionSnapshot): ManagedPageState =
        copy(regions = if (region == "left") regions.copy(left = value) else regions.copy(right = value))
}
