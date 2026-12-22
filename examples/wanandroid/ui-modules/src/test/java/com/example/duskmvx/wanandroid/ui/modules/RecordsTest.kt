/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:03
 * @version 2.10.0
 * @description: 分区持久化与检索测试
 *
 * 重建后检查三个集合互不干扰，并覆盖异常和容量限制。
 */
package com.example.duskmvx.wanandroid.ui.modules

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.duskmvx.wanandroid.ui.modules.favorite.*
import com.example.duskmvx.wanandroid.ui.modules.history.*
import com.example.duskmvx.wanandroid.ui.modules.search.*
import com.example.duskmvx.wanandroid.ui.modules.store.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordsTest {
    private val book = Record("1", "Kotlin")

    @Test fun persistsAcrossReopenAndPartitions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val favorites = Favorites(preferenceRecords(context, "a/f"))
        favorites.add(book)
        favorites.add(book.copy(title = "Latest"))
        assertEquals("Latest", preferenceRecords(context, "a/f").items.value.single().title)
        assertTrue(preferenceRecords(context, "b/f").items.value.isEmpty())
        favorites.remove(book.id)
        assertTrue(preferenceRecords(context, "a/f").items.value.isEmpty())
        val history = History(preferenceRecords(context, "a/h"), 2)
        history.visit(book)
        history.visit(book.copy(id = "2"))
        history.visit(book)
        history.visit(book.copy(id = "3"))
        assertEquals(listOf("3", "1"), preferenceRecords(context, "a/h").items.value.map { it.id })
        val search = Search(preferenceRecords(context, "a/s"), LocalSearch(listOf(book)))
        assertEquals(book, search.submit(" kot ").single())
        search.submit("kot")
        assertEquals("kot", preferenceRecords(context, "a/s").items.value.single().title)
        search.clear()
        history.clear()
        assertTrue(history.items.value.isEmpty() && search.history.value.isEmpty())
    }

    @Test fun rejectsInvalidAndKeepsHistoryOnFailure() {
        val store = MemoryRecords()
        assertThrows(IllegalArgumentException::class.java) { History(store, 0) }
        assertThrows(IllegalArgumentException::class.java) { Record("", "X") }
        val search = Search(store, { error("失败") })
        assertThrows(IllegalArgumentException::class.java) { runBlocking { search.submit(" ") } }
        assertThrows(IllegalStateException::class.java) { runBlocking { search.submit("x") } }
        assertTrue(store.items.value.isEmpty())
    }
}
