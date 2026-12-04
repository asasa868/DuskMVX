package com.lzq.dusk.statetask

import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dawn.room.DawnRoom
import com.lzq.dusk.room.AppDatabase
import com.lzq.dusk.room.BannerBean
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 在设备真实数据库上核对缓存展示、事务回滚和离线保留。 */
@RunWith(AndroidJUnit4::class)
class CachedBannersDeviceTest {
    private lateinit var database: AppDatabase
    private val store = ViewModelStore()

    @Before fun openOwnedDatabase() {
        DawnRoom.register<AppDatabase> { name = "state-task-device-tests"; inMemory = true }
        database = DawnRoom.get<AppDatabase>("state-task-device-tests")
    }

    @After fun closeOwnedDatabase() {
        onMain { store.clear() }
        DawnRoom.clear(AppDatabase::class.java, "state-task-device-tests")
    }

    @Test fun cacheIsVisibleBeforeNetworkAndTransactionPublishesCommittedRows() = runBlocking {
        withTimeout(15_000) {
            database.bannerDao().insert(banner(1, "旧缓存"))
            val entered = CompletableDeferred<Unit>()
            val response = CompletableDeferred<List<BannerBean>>()
            val model = model { entered.complete(Unit); response.await() }
            val first = onMain { model.refresh() }
            entered.await()
            assertEquals(listOf("旧缓存"), model.state.value.items.map { it.title })
            assertEquals(mapOf("banners:refresh" to 1), model.tasks.value.activeByKey)
            assertFalse(onMain { model.refresh() }.accepted)
            response.complete(listOf(banner(1, "新缓存"), banner(2, "新增")))
            first.job.join()
            assertEquals(listOf("新缓存", "新增"), model.state.value.items.map { it.title })
            assertEquals(setOf("新缓存", "新增"), database.bannerDao().getAll().map { it.title }.toSet())
            assertEquals(123L, model.state.value.lastSuccessAt)
            assertTrue(model.tasks.value.activeByKey.isEmpty())
        }
    }

    @Test fun offlineFailureKeepsActualSqliteRowsAndPageData() = runBlocking {
        withTimeout(15_000) {
            database.bannerDao().insert(banner(1, "离线保留"))
            val model = model { throw IOException("离线") }
            onMain { model.refresh() }.job.join()
            assertEquals("离线保留", database.bannerDao().getAll().single().title)
            assertEquals("离线保留", model.state.value.items.single().title)
            assertEquals("离线", model.state.value.refreshError)
            assertNull(model.state.value.cacheError)
            assertNull(model.state.value.lastSuccessAt)
            assertTrue(model.tasks.value.activeByKey.isEmpty())
        }
    }

    @Test fun duplicatePrimaryKeyRollsBackDeletionAndPartialInsertsOnDevice() = runBlocking {
        withTimeout(15_000) {
            database.bannerDao().insert(banner(1, "事务前缓存"))
            val model = model { listOf(banner(2, "应当回滚"), banner(2, "重复主键")) }
            onMain { model.refresh() }.job.join()
            assertEquals(listOf("事务前缓存"), database.bannerDao().getAll().map { it.title })
            assertEquals(listOf("事务前缓存"), model.state.value.items.map { it.title })
            assertNotNull(model.state.value.refreshError)
            assertNull(model.state.value.lastSuccessAt)
            assertTrue(model.tasks.value.activeByKey.isEmpty())
        }
    }

    private fun model(network: suspend () -> List<BannerBean>): CachedBannersViewModel = onMain {
        CachedBannersViewModel(database, network, clock = { 123L }).also { store.put("device", it) }
    }

    private fun <T> onMain(action: () -> T): T {
        var value: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { value = runCatching(action) }
        return checkNotNull(value).getOrThrow()
    }

    private fun banner(id: Int, title: String): BannerBean = BannerBean(
        desc = "", id = id, imagePath = "", isVisible = 1, order = id, title = title, type = 0, url = "",
    )
}
