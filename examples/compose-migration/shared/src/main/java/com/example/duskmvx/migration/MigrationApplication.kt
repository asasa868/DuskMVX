package com.example.duskmvx.migration

import android.app.Application
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.main_compose.content.ContentDemoDependencies
import com.example.main_compose.content.ContentItem
import com.example.main_compose.content.ContentListViewModel
import com.example.main_compose.content.ContentRepository
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONObject

/** 公开坐标消费者专用受控数据，持久计数让宿主脚本断言进程终止后的重新加载。 */
open class MigrationApplication : Application(), ContentDemoDependencies {
    val requests = AtomicInteger()
    val creations = AtomicInteger()
    @Volatile var failNext = false
    @Volatile var gate: CompletableDeferred<Unit>? = null
    @Volatile var latestModel: ContentListViewModel? = null
    val rows = listOf(ContentItem(101, "Android 生命周期", "https://example.com/101"),
        ContentItem(102, "Kotlin 任务策略", "https://example.com/102"))
    private val session = UUID.randomUUID().toString()

    override fun contentViewModelFactory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val identity = UUID.randomUUID().toString()
            creations.incrementAndGet()
            val model = ContentListViewModel(ContentRepository {
                requests.incrementAndGet()
                val preferences = getSharedPreferences("cold-start-proof", MODE_PRIVATE)
                val total = preferences.getInt("requests", 0) + 1
                check(preferences.edit().putInt("requests", total).commit())
                val proof = JSONObject().put("pid", Process.myPid()).put("session", session).put("model", identity)
                    .put("initialQuery", "").put("requests", total)
                File(filesDir, "cold-start.json").writeText(proof.toString())
                gate?.await()
                if (failNext) { failNext = false; error("受控加载失败") }
                rows
            })
            latestModel = model
            onModelCreated(model)
            @Suppress("UNCHECKED_CAST")
            return model as T
        }
    }

    /** 消费者在此核验语言桥接和服务发现，不传递页面引用。 */
    protected open fun onModelCreated(model: ContentListViewModel) = Unit
}
