package com.lzq.dusk.content

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.main_compose.content.ContentDemoDependencies
import com.example.main_compose.content.ContentListEffect
import com.example.main_compose.content.ContentListState
import com.example.main_compose.content.ContentListViewModel
import com.example.main_compose.content.contentStatus
import com.lzq.dawn.page.TaskSnapshot
import com.lzq.dawn.util.view.SystemBarInsets
import com.lzq.dusk.databinding.ActivityContentBindingBinding
import kotlinx.coroutines.launch

/** 传统视图对照页；同一模型契约，绑定和监听仅属于当前页面。 */
class ContentBindingActivity : ComponentActivity() {
    private var binding: ActivityContentBindingBinding? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = ActivityContentBindingBinding.inflate(layoutInflater)
        binding = view
        setContentView(view.root)
        SystemBarInsets.applyTo(view.root)
        val model = ViewModelProvider(this, (application as ContentDemoDependencies).contentViewModelFactory())[ContentListViewModel::class.java]
        view.contentQuery.doAfterTextChanged { if (it.toString() != model.state.value.query) model.onQueryChanged(it.toString()) }
        view.contentRefresh.setOnClickListener { model.refresh() }
        view.contentRetry.setOnClickListener { model.retry() }
        view.contentClear.setOnClickListener { model.onQueryChanged("") }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { model.state.collect { render(it, model.tasks.value) } }
                launch { model.tasks.collect { render(model.state.value, it) } }
                launch { model.effects.collect { effect ->
                    // 旧系统的提示窗口会短暂保留视图，必须借用应用上下文，不能延长页面寿命。
                    when (effect) { is ContentListEffect.Message -> Toast.makeText(applicationContext, effect.text, Toast.LENGTH_SHORT).show() }
                } }
            }
        }
    }

    private fun render(state: ContentListState, tasks: TaskSnapshot) {
        val view = binding ?: return
        // 恢复输入仅呈现已有查询，不能再次提交搜索。
        if (view.contentQuery.text.toString() != state.query) view.contentQuery.setText(state.query)
        view.contentStatus.text = contentStatus(state, tasks)
        view.contentError.text = listOfNotNull(state.loadError?.let { "加载失败：$it" }, state.searchError?.let { "筛选失败：$it" }).joinToString("；")
        view.contentRetry.visibility = if (state.loadError != null || state.searchError != null) View.VISIBLE else View.GONE
        view.contentEmpty.text = if (!state.hasLoaded || state.visibleItems.isNotEmpty() || state.searchError != null ||
            state.visibleQuery != state.query || state.visibleRevision != state.sourceRevision) ""
            else if (state.sourceItems.isEmpty()) "暂无内容" else "没有匹配标题"
        view.contentItems.removeAllViews()
        state.visibleItems.forEach { item ->
            view.contentItems.addView(Button(this).apply {
                text = "${item.id} · ${item.title}"
                tag = "content-item-${item.id}"
                setOnClickListener {
                    val uri = Uri.parse(item.url)
                    if (uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()) {
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        try {
                            startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(applicationContext, "没有可打开内容的应用", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            })
        }
    }

    override fun onDestroy() {
        binding = null
        super.onDestroy()
    }
}
