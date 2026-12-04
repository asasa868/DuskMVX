package com.lzq.dusk.statetask

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.lzq.dawn.base.state.BaseViewState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** 独立演示搜索、重复刷新和双区域加载，不替换原示例启动页。 */
class StateTaskScenariosActivity : ComponentActivity() {
    internal val searchPage = SearchPageState()
    private lateinit var search: SearchScenarioViewModel
    private lateinit var refresh: RefreshScenarioViewModel
    private lateinit var parallel: ParallelScenarioViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T = modelClass.cast(
                when (modelClass) {
                    SearchScenarioViewModel::class.java -> SearchScenarioViewModel()
                    RefreshScenarioViewModel::class.java -> RefreshScenarioViewModel()
                    ParallelScenarioViewModel::class.java -> ParallelScenarioViewModel()
                    else -> error("未知页面模型")
                },
            )!!
        }
        val provider = ViewModelProvider(this, factory)
        search = provider[SearchScenarioViewModel::class.java]
        refresh = provider[RefreshScenarioViewModel::class.java]
        parallel = provider[ParallelScenarioViewModel::class.java]
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        setContentView(ScrollView(this).apply { addView(column) })

        column.label("搜索：每次输入即提交，慢请求 A 会晚于快请求 B 完成")
        val searchOutput = column.label("尚无搜索结果", "search-output")
        val input = EditText(this).apply {
            hint = "输入 A 或 B"
            tag = "search-input"
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s.toString()
                    searchPage.inputChanged(query)
                    search.inputIntent(SearchIntent(query))
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        column.addView(input)
        column.button("再次提交", "search-submit") { search.inputIntent(SearchIntent(input.text.toString())) }
        column.button("连续输入 A、B", "search-interleave") { input.setText("A"); input.setText("B") }
        lifecycleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            search.outputIntent {
                searchPage.accept(it)
                val state = searchPage.snapshot
                searchOutput.text = "当前输入：${state.input}；显示：${state.result?.text ?: "无"}；错误：${state.error ?: "无"}"
            }
        }

        column.label("刷新：运行中连续点击仍启动新请求")
        val refreshOutput = column.label("尚未刷新", "refresh-output")
        val refreshStatus = column.label("刷新状态：空闲", "refresh-status")
        column.button("刷新", "refresh-submit") { refresh.refresh() }
        refresh.content.observe(this) { refreshOutput.text = it }
        refresh.getViewState().observe(this) { refreshStatus.text = "刷新状态：${status(it)}" }

        column.label("并行：右区先结束时，总状态先停止加载；取消按钮使用数据源自有能力")
        val parallelOutput = column.label("尚未加载", "parallel-output")
        val parallelStatus = column.label("总状态：空闲", "parallel-status")
        column.button("同时加载两区", "parallel-submit") { parallel.load() }
        column.button("右区失败", "parallel-error") { parallel.load(failRight = true) }
        column.button("从数据源取消左区", "parallel-cancel") { parallel.cancelLeftAtSource() }
        parallel.content.observe(this) {
            parallelOutput.text = "左区：${it.left.data ?: it.left.error ?: "无"}；右区：${it.right.data ?: it.right.error ?: "无"}"
        }
        parallel.getViewState().observe(this) { parallelStatus.text = "总状态：${status(it)}" }
    }

    private fun status(state: BaseViewState): String = when (state) {
        BaseViewState.Loading -> "加载中"
        BaseViewState.Success -> "成功"
        BaseViewState.Default -> "空闲"
        is BaseViewState.Error -> "错误：${state.msg}"
        else -> "其他"
    }

    private fun LinearLayout.label(value: String, key: String? = null): TextView =
        TextView(this@StateTaskScenariosActivity).also {
            it.text = value
            it.tag = key
            addView(it)
        }

    private fun LinearLayout.button(value: String, key: String, action: () -> Unit) {
        addView(Button(this@StateTaskScenariosActivity).apply {
            text = value
            tag = key
            setOnClickListener { action() }
        })
    }
}
