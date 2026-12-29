/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 16:10
 * @version 2.12.0
 * @description: 返回栈条目结果邮箱测试
 *
 * 每个返回栈条目拥有独立邮箱：结果按顺序单次消费，关闭后丢弃未消费结果并唤醒等待者。
 */
package com.lzq.dusk.navigation.controller

import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DuskNavResultStoreTest {
    @Test
    fun mailboxDeliversResultsInOrderAndConsumesOnce() = runTest {
        val mailbox = DuskNavResultStore().createMailbox()
        val first = DuskRouteResult("first", "1")
        val second = DuskRouteResult("second", "2")

        mailbox.publish(first)
        mailbox.publish(second)

        assertEquals(first, mailbox.await())
        assertEquals(second, mailbox.await())
        assertNull(withTimeoutOrNull(100) { mailbox.await() })
    }

    @Test
    fun closeDropsPendingResultsAndRejectsLatePublish() = runTest {
        val mailbox = DuskNavResultStore().createMailbox()
        mailbox.publish(DuskRouteResult("pending", "payload"))

        mailbox.close()

        assertNull(mailbox.await())
        assertFalse(mailbox.publish(DuskRouteResult("late", "payload")))
        assertNull(mailbox.await())
    }

    @Test
    fun closeWakesWaitingConsumer() = runTest {
        val mailbox = DuskNavResultStore().createMailbox()
        val waiting = backgroundScope.async { mailbox.await() }
        runCurrent()

        mailbox.close()
        runCurrent()

        assertTrue(waiting.isCompleted)
        assertNull(waiting.await())
    }

    @Test
    fun separateMailboxesDoNotShareResults() = runTest {
        val store = DuskNavResultStore()
        val first = store.createMailbox()
        val second = store.createMailbox()
        first.publish(DuskRouteResult("first", "1"))

        assertEquals(DuskRouteResult("first", "1"), first.await())
        assertNull(withTimeoutOrNull(100) { second.await() })
    }
}
