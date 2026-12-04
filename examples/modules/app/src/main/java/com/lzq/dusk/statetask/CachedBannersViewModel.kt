package com.lzq.dusk.statetask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageStateSource
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskHandle
import com.lzq.dawn.page.TaskPolicy
import com.lzq.dusk.room.AppDatabase
import com.lzq.dusk.room.BannerBean
import java.util.Collections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class BannerItem(val id: Int, val title: String, val imagePath: String, val url: String)

internal data class BannerPageState(
    val items: List<BannerItem> = emptyList(),
    val cacheLoaded: Boolean = false,
    val cacheError: String? = null,
    val refreshError: String? = null,
    val lastSuccessAt: Long? = null,
)

/** 借用现有数据库，先展示缓存，再刷新、事务写入并重读最终内容。 */
internal class CachedBannersViewModel(
    private val database: AppDatabase,
    private val network: suspend () -> List<BannerBean>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(), PageStateSource<BannerPageState> {
    private val controller = PageController<BannerPageState, String>(BannerPageState(), viewModelScope)
    override val state = controller.state
    val tasks = controller.tasks

    fun refresh(): TaskHandle {
        var readingCache = true
        return controller.launchTask("banners:refresh", TaskPolicy.IGNORE_WHILE_RUNNING,
            TaskFailure { task, error ->
                task.updateState {
                    if (readingCache) it.copy(cacheError = error.message)
                    else it.copy(refreshError = error.message)
                }
            },
            PageTask { task ->
                val cached = withContext(ioDispatcher) { database.bannerDao().getAll() }
                task.updateState { it.copy(items = cached.snapshots(), cacheLoaded = true, cacheError = null, refreshError = null) }
                readingCache = false
                // 网络等待不占用事务；先复制可变实体，避免外部继续修改写入载荷。
                val remoteRows = withContext(ioDispatcher) { network().map { it.copy() } }
                val committed = withContext(ioDispatcher) {
                    database.withTransaction {
                        val dao = database.bannerDao()
                        val previous = dao.getAll()
                        if (previous.isNotEmpty()) dao.delete(*previous.toTypedArray())
                        dao.insertAll(remoteRows)
                        dao.getAll()
                    }
                }
                task.updateState {
                    it.copy(items = committed.snapshots(), refreshError = null, lastSuccessAt = clock())
                }
            },
        )
    }

    private fun List<BannerBean>.snapshots(): List<BannerItem> = Collections.unmodifiableList(
        sortedWith(compareBy<BannerBean> { it.order }.thenBy { it.id }).map { BannerItem(it.id, it.title, it.imagePath, it.url) },
    )
}
