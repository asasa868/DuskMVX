package com.lzq.dusk.statetask

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.room.RoomDatabase
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.room.DawnRoom
import com.lzq.dusk.room.AppDatabase
import com.lzq.dusk.room.BannerBean
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 使用现有数据库生成代码和真实内存数据库验证缓存、回滚与取消。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class CachedBannersIntegrationTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val sqlPause = AtomicReference<SqlPause?>()
    private lateinit var executor: ExecutorService
    private lateinit var database: AppDatabase
    private var nextModel = 0

    @Before fun openExistingDatabaseType() {
        Dispatchers.setMain(dispatcher)
        DawnBridge.init(RuntimeEnvironment.getApplication())
        executor = Executors.newFixedThreadPool(2)
        DawnRoom.register<AppDatabase> {
            name = "page-state-task-tests"
            inMemory = true
            queryExecutor = executor
            transactionExecutor = executor
            queryCallbackExecutor = Executor { it.run() }
            queryCallback = object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    val pause = sqlPause.get() ?: return
                    if (sqlQuery.trimStart().startsWith("INSERT", ignoreCase = true) &&
                        sqlQuery.contains("bannerList", ignoreCase = true) && pause.once.compareAndSet(false, true)) {
                        pause.reached.complete(Unit)
                        check(pause.release.await(10, TimeUnit.SECONDS)) { "等待事务取消超时" }
                    }
                }
            }
        }
        database = DawnRoom.get<AppDatabase>("page-state-task-tests")
    }

    @After fun closeOnlyOwnedResources() {
        sqlPause.getAndSet(null)?.release?.countDown()
        store.clear()
        dispatcher.scheduler.runCurrent()
        DawnRoom.clear(AppDatabase::class.java, "page-state-task-tests")
        executor.shutdownNow()
        check(executor.awaitTermination(10, TimeUnit.SECONDS)) { "数据库测试执行器未结束" }
        Dispatchers.resetMain()
    }

    @Test fun cachedRowsAreVisibleBeforeNetworkAndCommittedReplacementIsThenPublished() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "旧缓存"))
        val response = CompletableDeferred<List<BannerBean>>()
        val started = CompletableDeferred<Unit>()
        val model = model { started.complete(Unit); response.await() }
        val handle = model.refresh()
        started.await()

        assertEquals(listOf("旧缓存"), model.state.value.items.map { it.title })
        assertEquals(mapOf("banners:refresh" to 1), model.tasks.value.activeByKey)
        assertNull(model.state.value.lastSuccessAt)
        response.complete(listOf(banner(1, "更新同一主键"), banner(2, "新增内容")))
        handle.job.join()

        assertEquals(listOf("更新同一主键", "新增内容"), model.state.value.items.map { it.title })
        assertEquals(model.state.value.items.map { it.title }, database.bannerDao().getAll().map { it.title })
        assertEquals(123L, model.state.value.lastSuccessAt)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun offlineErrorRetainsCacheAndDoesNotAdvanceLastSuccessTime() = runTest(dispatcher) {
        val responses = ArrayDeque<CompletableDeferred<List<BannerBean>>>()
        responses.add(CompletableDeferred<List<BannerBean>>().also { it.complete(listOf(banner(1, "已成功内容"))) })
        responses.add(CompletableDeferred<List<BannerBean>>().also { it.completeExceptionally(IllegalStateException("离线")) })
        val model = model { responses.removeFirst().await() }
        model.refresh().job.join()
        assertEquals(123L, model.state.value.lastSuccessAt)

        model.refresh().job.join()

        assertEquals(listOf("已成功内容"), model.state.value.items.map { it.title })
        assertEquals("离线", model.state.value.refreshError)
        assertNull(model.state.value.cacheError)
        assertEquals(123L, model.state.value.lastSuccessAt)
        assertEquals("已成功内容", database.bannerDao().getAll().single().title)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun duplicateRefreshDoesNotStartSecondNetworkOrTransaction() = runTest(dispatcher) {
        var calls = 0
        val response = CompletableDeferred<List<BannerBean>>()
        val started = CompletableDeferred<Unit>()
        val model = model { calls++; started.complete(Unit); response.await() }
        val first = model.refresh()
        started.await()

        val duplicate = model.refresh()
        duplicate.cancel()

        assertFalse(duplicate.accepted)
        assertTrue(first.job.isActive)
        assertEquals(1, calls)
        response.complete(listOf(banner(1, "唯一刷新")))
        first.job.join()
        assertEquals(1, calls)
        assertEquals(listOf("唯一刷新"), database.bannerDao().getAll().map { it.title })
    }

    @Test fun realConstraintFailureRollsBackDeletionAndAllPartialInserts() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "事务前缓存"))
        val model = model { listOf(banner(2, "将被回滚"), banner(2, "重复主键")) }

        model.refresh().job.join()

        assertEquals(listOf("事务前缓存"), database.bannerDao().getAll().map { it.title })
        assertEquals(listOf("事务前缓存"), model.state.value.items.map { it.title })
        assertNotNull(model.state.value.refreshError)
        assertNull(model.state.value.lastSuccessAt)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun cancellationInsideRealTransactionRollsBackAndIsNotBusinessFailure() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "取消前缓存"))
        val pause = SqlPause().also { sqlPause.set(it) }
        val model = model { listOf(banner(2, "不能提交")) }
        val handle = model.refresh()
        try {
            pause.reached.await()

            handle.cancel()
        } finally {
            pause.release.countDown()
        }
        handle.job.join()

        assertTrue(handle.job.isCancelled)
        assertEquals(listOf("取消前缓存"), database.bannerDao().getAll().map { it.title })
        assertEquals(listOf("取消前缓存"), model.state.value.items.map { it.title })
        assertNull(model.state.value.refreshError)
        assertNull(model.state.value.cacheError)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun hostReleaseCancelsPendingNetworkButKeepsBorrowedDatabaseOpen() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "保留数据"))
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<BannerBean>>()
        val model = model { started.complete(Unit); response.await() }
        val handle = model.refresh()
        started.await()

        store.clear()
        handle.job.join()

        assertTrue(handle.job.isCancelled)
        assertTrue(database.isOpen)
        assertEquals(listOf("保留数据"), database.bannerDao().getAll().map { it.title })
        assertNull(model.state.value.refreshError)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun emptySuccessfulResponseAtomicallyReplacesOldCacheWithEmptyContent() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "旧数据"))
        val model = model { emptyList() }

        model.refresh().job.join()

        assertTrue(database.bannerDao().getAll().isEmpty())
        assertTrue(model.state.value.items.isEmpty())
        assertEquals(123L, model.state.value.lastSuccessAt)
        assertNull(model.state.value.refreshError)
    }

    @Test fun cacheReadFailureIsDistinctFromNetworkFailureAndDoesNotStartNetwork() = runTest(dispatcher) {
        database.bannerDao().insert(banner(1, "异常前数据"))
        // 缺表会产生真实查询异常；关闭数据库则会取消它拥有的查询作用域。
        withContext(Dispatchers.IO) { database.openHelper.writableDatabase.execSQL("DROP TABLE bannerList") }
        var networkCalls = 0
        val model = model { networkCalls++; emptyList() }

        model.refresh().job.join()

        assertEquals(0, networkCalls)
        assertNotNull(model.state.value.cacheError)
        assertNull(model.state.value.refreshError)
        assertFalse(model.state.value.cacheLoaded)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun closedDatabaseCancellationRemainsNeutralInsteadOfBecomingBusinessError() = runTest(dispatcher) {
        database.close()
        var networkCalls = 0
        val model = model { networkCalls++; emptyList() }

        val handle = model.refresh()
        handle.job.join()

        assertTrue(handle.job.isCancelled)
        assertEquals(0, networkCalls)
        assertNull(model.state.value.cacheError)
        assertNull(model.state.value.refreshError)
        assertTrue(model.tasks.value.activeByKey.isEmpty())
    }

    @Test fun newPageReadsCommittedCacheAfterPreviousModelHasBeenReleased() = runTest(dispatcher) {
        val previous = model { listOf(banner(1, "已落库内容")) }
        previous.refresh().job.join()
        store.clear()
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<BannerBean>>()
        val current = model { started.complete(Unit); response.await() }
        val currentTask = current.refresh()
        started.await()

        assertEquals(listOf("已落库内容"), current.state.value.items.map { it.title })
        currentTask.cancel()
        currentTask.job.join()

        assertEquals(listOf("已落库内容"), database.bannerDao().getAll().map { it.title })
        assertNull(current.state.value.refreshError)
    }

    private fun model(network: suspend () -> List<BannerBean>) =
        CachedBannersViewModel(database, network, dispatcher) { 123L }.also { store.put("缓存-" + nextModel++, it) }

    private fun banner(id: Int, title: String) = BannerBean("", id, "", 1, id, title, 0, "", 1L)

    private class SqlPause {
        val once = AtomicBoolean()
        val reached = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
    }
}
