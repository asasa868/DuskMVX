/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16
 * @version 2.7.0
 * @description: 2.7 业务模块外部消费回归
 *
 * 使用公开双坐标验证旧宿主的收藏、历史、消息、搜索、设置与账号契约。
 */
package com.example.dusk.consumer27

import com.lzq.dusk.ui.modules.account.Account
import com.lzq.dusk.ui.modules.account.Accounts
import com.lzq.dusk.ui.modules.account.GuestGateway
import com.lzq.dusk.ui.modules.account.MemorySessions
import com.lzq.dusk.ui.modules.account.SignIn
import com.lzq.dusk.ui.modules.account.SignInMode
import com.lzq.dusk.ui.modules.favorite.Favorites
import com.lzq.dusk.ui.modules.history.History
import com.lzq.dusk.ui.modules.message.Message
import com.lzq.dusk.ui.modules.message.MessageSource
import com.lzq.dusk.ui.modules.message.Messages
import com.lzq.dusk.ui.modules.search.Search
import com.lzq.dusk.ui.modules.settings.MemorySettings
import com.lzq.dusk.ui.modules.settings.Setting
import com.lzq.dusk.ui.modules.store.MemoryRecords
import com.lzq.dusk.ui.modules.store.Record
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class Modules27SampleTest {
    @Test
    fun favoritesAndHistoryKeepStableOrderingAndLimits() {
        val records = MemoryRecords()
        val favorites = Favorites(records)
        val history = History(MemoryRecords(), limit = 2)
        val first = Record("1", "第一篇")

        favorites.add(first)
        favorites.add(Record("1", "更新标题"))
        history.visit(first)
        history.visit(Record("2", "第二篇"))
        history.visit(Record("3", "第三篇"))

        assertEquals(listOf(Record("1", "更新标题")), favorites.items.value)
        assertEquals(listOf("3", "2"), history.items.value.map { it.id })
        history.clear()
        assertTrue(history.items.value.isEmpty())
    }

    @Test
    fun messagesPreserveReadStateWhenTheSameItemIsDeliveredAgain() = runBlocking {
        val messages = Messages()
        val message = Message("1", "news", "更新", "正文")

        messages.collectFrom(MessageSource { flowOf(message) })
        messages.mark("news", read = true, id = "1")
        messages.receive(message)

        assertTrue(messages.items.value.single().read)
        assertFalse(messages.items.value.single().body.isBlank())
    }

    @Test
    fun searchRecordsOnlySuccessfulQueriesAndRejectsBlankInput() = runBlocking {
        val search = Search(
            MemoryRecords(),
            source = { query -> listOf(Record("result", query)) },
        )

        assertEquals(listOf(Record("result", "Dusk")), search.submit(" Dusk "))
        assertEquals(listOf(Record("Dusk", "Dusk")), search.history.value)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { search.submit("   ") }
        }
        Unit
    }

    @Test
    fun accountAndSettingsContractsRetainHostOwnedState() = runBlocking {
        val accounts = Accounts(GuestGateway("访客"), MemorySessions())
        val settings = MemorySettings(listOf(Setting("offline", "离线阅读", false)))

        assertTrue(accounts.signIn(SignIn(SignInMode.GUEST)))
        assertEquals(Account("guest", "访客", guest = true), accounts.sessions.value.current)
        settings.set("offline", true)

        assertTrue(settings.items.value.single().checked)
        assertTrue(accounts.signOut())
        assertNull(accounts.sessions.value.current)
    }
}
