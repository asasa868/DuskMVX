package com.lzq.dusk.statetask

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dusk.network.MainService
import com.lzq.dusk.room.DatabaseManager
import kotlinx.coroutines.launch

/** 使用已有网络与数据库配置的缓存刷新页面，不在退出时关闭共享数据库。 */
class CachedBannersActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T = modelClass.cast(
                CachedBannersViewModel(DatabaseManager.getInstance(), {
                    when (val response = MainService.getApiService().getBanner()) {
                        is DawnHttpResult.Success -> response.data
                        is DawnHttpResult.Failure -> throw BannerRefreshException(response.code, response.message)
                    }
                }),
            )!!
        })[CachedBannersViewModel::class.java]
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        val content = TextView(this).apply { tag = "cache-content" }
        val status = TextView(this).apply { tag = "cache-status" }
        val errors = TextView(this).apply { tag = "cache-errors" }
        column.addView(content)
        column.addView(status)
        column.addView(errors)
        column.addView(Button(this).apply { text = "刷新；离线保留旧数据"; setOnClickListener { model.refresh() } })
        setContentView(ScrollView(this).apply { addView(column) })
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { model.state.collect {
                    content.text = if (it.items.isEmpty()) "暂无缓存" else it.items.joinToString(System.lineSeparator()) { row -> row.title }
                    errors.text = "缓存错误：${it.cacheError ?: "无"}；刷新错误：${it.refreshError ?: "无"}"
                } }
                launch { model.tasks.collect { status.text = if (it.activeByKey.isEmpty()) "空闲" else "正在刷新" } }
            }
        }
        if (!model.state.value.cacheLoaded && model.tasks.value.activeByKey.isEmpty()) model.refresh()
    }
}

/** 示例在业务边界保留失败码，不让任务协调器重新解释网络协议。 */
internal class BannerRefreshException(val code: Int, message: String) : Exception(message)
