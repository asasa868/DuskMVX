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
import org.json.JSONException
import org.json.JSONObject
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

    @Test fun readsValidLegacyRowsAndMigratesOnlyOnExplicitUpdate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("dusk_ui_records", Context.MODE_PRIVATE)
        val raw = """[["1","Kotlin"],["missing"],null,[],[7,"bad"],["2","  "],["3","中文"]]"""
        preferences.edit().putString("legacy", raw).apply()

        val store = preferenceRecords(context, "legacy")
        assertEquals(listOf(book, Record("3", "中文")), store.items.value)
        assertEquals(raw, preferences.getString("legacy", null))
        assertThrows(IllegalStateException::class.java) { store.update { error("保存失败") } }
        assertEquals(raw, preferences.getString("legacy", null))
        store.update { it + Record("4", "新书") }

        val snapshot = JSONObject(preferences.getString("legacy", null)!!)
        assertEquals(1, snapshot.getInt("version"))
        val first = snapshot.getJSONArray("items").getJSONObject(0)
        assertEquals(book.id, first.getString("id"))
        assertEquals(book.title, first.getString("title"))
        assertEquals(listOf(book, Record("3", "中文"), Record("4", "新书")), preferenceRecords(context, "legacy").items.value)
    }

    @Test fun skipsOnlyInvalidNamedRowsWithoutRewritingSnapshot() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("dusk_ui_records", Context.MODE_PRIVATE)
        val raw = """{"version":1,"items":[
            {"title":"Kotlin","id":"1"}, {"title":"无标识"}, {"id":"2"}, {"id":"3","title":null},
            {"id":" ","title":"空白"}, {"id":"4","title":false}, {"id":5,"title":"类型错误"},
            ["6","旧格式"], null, {"id":"7","title":"结尾","extra":true}]}"""
        preferences.edit().putString("mixed", raw).putString("invalid", "[null,{}]").apply()

        assertEquals(listOf(book, Record("7", "结尾")), preferenceRecords(context, "mixed").items.value)
        assertTrue(preferenceRecords(context, "invalid").items.value.isEmpty())
        assertEquals(raw, preferences.getString("mixed", null))
        assertEquals("[null,{}]", preferences.getString("invalid", null))
    }

    @Test fun rejectsUnreadableOrUnknownSnapshotsAndPreservesOtherPartitions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("dusk_ui_records", Context.MODE_PRIVATE)
        preferences.edit().putString("intact", """[["1","Kotlin"]]""").apply()
        for (raw in listOf("", "[", "null", "[] []", "{}", """{"version":1,"items":{}}""",
            """{"version":2,"items":[]}""", """{"version":"1","items":[]}""")) {
            preferences.edit().putString("broken", raw).apply()
            assertThrows(JSONException::class.java) { runBlocking { preferenceRecords(context, "broken") } }
            assertEquals(raw, preferences.getString("broken", null))
        }
        assertEquals(listOf(book), runBlocking { preferenceRecords(context, "intact").items.value })
        assertThrows(IllegalArgumentException::class.java) { runBlocking { preferenceRecords(context, " ") } }
    }
}
