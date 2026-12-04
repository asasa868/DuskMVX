package com.lzq.dusk.statetask

import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.v.BaseMviViewModel

/** 搜索请求和输出载荷均经过现有意图入口。 */
internal class SearchIntent(val query: String) : BaseMviIntent()

internal data class SearchResult(val query: String, val text: String)

/** 保留旧请求入口的并发语义，不额外加入代次过滤。 */
internal class SearchScenarioViewModel(private val repository: ScenarioRepository = ScenarioRepository()) :
    BaseMviViewModel<SearchIntent, ScenarioRepository>() {
    override fun createModel() = repository

    override fun handleIntent(intent: SearchIntent) {
        flowResult(intent, mModel.search(intent.query)) { value ->
            SearchIntent(intent.query).also {
                it.mViewState.data = SearchResult(intent.query, value)
            }
        }
    }
}

internal data class SearchSnapshot(
    val input: String = "",
    val result: SearchResult? = null,
    val error: String? = null,
)

/** 真实页面使用的归约器；收到哪个结果就呈现哪个结果。 */
internal class SearchPageState {
    var snapshot = SearchSnapshot()
        private set

    fun inputChanged(value: String) {
        snapshot = snapshot.copy(input = value)
    }

    fun accept(intent: SearchIntent) {
        when (val state = intent.mViewState) {
            is BaseViewState.Result -> snapshot = snapshot.copy(
                result = state.data as SearchResult,
                error = null,
            )
            is BaseViewState.Error -> snapshot = snapshot.copy(error = state.msg)
            else -> Unit
        }
    }
}
