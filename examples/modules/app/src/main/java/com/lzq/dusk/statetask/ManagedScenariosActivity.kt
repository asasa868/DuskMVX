package com.lzq.dusk.statetask

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dawn.page.TaskHandle
import kotlinx.coroutines.launch

/** 显式使用新控制器的迁移页面，与旧对照页面并存。 */
class ManagedScenariosActivity : ComponentActivity() {
    private lateinit var model: ManagedScenariosViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                modelClass.cast(ManagedScenariosViewModel())!!
        })[ManagedScenariosViewModel::class.java]
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        setContentView(ScrollView(this).apply { addView(column) })
        val searchOutput = column.label("搜索结果：无", "managed-search-output")
        val input = EditText(this).apply {
            tag = "managed-search-input"
            hint = "输入即搜索；新请求会取消旧请求"
            setText(model.state.value.query)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s.toString()
                    if (query != model.state.value.query) model.search(query)
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        column.addView(input)
        column.button("连续搜索 A、B", "managed-search-interleave") { input.setText("A"); input.setText("B") }
        val refreshOutput = column.label("刷新内容：无", "managed-refresh-output")
        column.button("刷新；运行中忽略重复", "managed-refresh") { model.refresh() }
        val parallelOutput = column.label("左区：无；右区：无", "managed-parallel-output")
        var left: TaskHandle? = null
        column.button("同时加载两区", "managed-parallel") { left = model.loadRegions().first }
        column.button("右区失败", "managed-parallel-error") { left = model.loadRegions(failRight = true).first }
        column.button("仅取消本次左区任务", "managed-cancel-left") { left?.cancel() }
        val taskOutput = column.label("活动任务：0", "managed-tasks")
        val effectOutput = column.label("最近一次输出：无", "managed-effect")
        column.button("数据库缓存与刷新", "managed-room") { startActivity(Intent(this, CachedBannersActivity::class.java)) }
        column.button("打开旧入口对照", "managed-legacy") { startActivity(Intent(this, StateTaskScenariosActivity::class.java)) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.state.collect {
                        searchOutput.text = "输入：${it.query}；搜索结果：${it.searchResult?.text ?: "无"}；错误：${it.searchError ?: "无"}"
                        refreshOutput.text = "刷新内容：${it.refreshValue ?: "无"}；错误：${it.refreshError ?: "无"}"
                        parallelOutput.text = "左区：${it.regions.left.data ?: it.regions.left.error ?: "无"}；右区：${it.regions.right.data ?: it.regions.right.error ?: "无"}"
                    }
                }
                launch { model.tasks.collect { taskOutput.text = "活动任务：${it.activeByKey.values.sum()}" } }
                launch { model.effects.collect { effectOutput.text = "最近一次输出：$it" } }
            }
        }
    }

    private fun LinearLayout.label(text: String, key: String): TextView =
        TextView(this@ManagedScenariosActivity).also { it.text = text; it.tag = key; addView(it) }

    private fun LinearLayout.button(text: String, key: String, action: () -> Unit) {
        addView(Button(this@ManagedScenariosActivity).apply {
            this.text = text
            tag = key
            setOnClickListener { action() }
        })
    }
}
