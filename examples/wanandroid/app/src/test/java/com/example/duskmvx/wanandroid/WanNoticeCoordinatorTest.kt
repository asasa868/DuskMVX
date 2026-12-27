/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:30
 * @version 2.11.0
 * @description: 一次性提示编排回归
 *
 * 用可挂起的假宿主模拟组合键变化取消旧协程、普通提示打断撤销提示、撤销提示重新展示与关闭，
 * 并覆盖撤销提示尚未展示时不阻塞、真实 SnackbarHost 被打断后保持状态，断言被打断的撤销提示
 * 最终确认、撤销动作只执行一次，取消展示不确认也不执行撤销。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.material3.SnackbarHostState
import com.example.duskmvx.wanandroid.core.PendingWanEffect
import com.example.duskmvx.wanandroid.core.WanEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 提示编排的状态机回归。 */
@OptIn(ExperimentalCoroutinesApi::class)
class WanNoticeCoordinatorTest {
    @Test
    fun presentingNoticeConfirmsOnlyNoticesAndDropsReplacedUndoActions() = runTest {
        val host = FakeHost()
        val login = PendingWanEffect(1, WanEffect.Login)
        val older = PendingWanEffect(2, WanEffect.Notice("旧提示"))
        val newer = PendingWanEffect(3, WanEffect.Notice("新提示"))
        val reversible = PendingWanEffect(4, WanEffect.Notice("已收藏", undo = {}))
        val pending = MutableStateFlow(listOf(login, older, newer, reversible))
        val confirmed = mutableListOf<Long>()
        var undone = 0
        fun acknowledge(id: Long) {
            confirmed += id
            pending.value = pending.value.filterNot { it.id == id }
        }
        fun undo(work: suspend () -> Unit) {
            undone++
            launch { work() }
        }
        presentWanNotice(newer.id, pending, host, ::acknowledge, ::undo)
        assertEquals(listOf(older.id, newer.id), confirmed)
        assertEquals(listOf(login, reversible), pending.value)
        val showing = launch { presentWanNotice(reversible.id, pending, host, ::acknowledge, ::undo) }
        runCurrent()
        pending.value = listOf(login)
        host.undoGates.single().complete(WanNoticeResult.ActionPerformed)
        showing.join()
        assertEquals(0, undone)
        assertEquals(listOf(older.id, newer.id), confirmed)
        assertEquals(listOf(login), pending.value)
    }

    @Test
    fun presentingMatchingUndoConfirmsAndExecutesOnlyOnce() = runTest {
        val host = FakeHost()
        var undoRuns = 0
        val event = PendingWanEffect(1, WanEffect.Notice("已取消收藏", undo = { undoRuns++ }))
        val pending = MutableStateFlow(listOf(event))
        val confirmed = mutableListOf<Long>()
        fun acknowledge(id: Long) {
            confirmed += id
            pending.value = pending.value.filterNot { it.id == id }
        }
        fun undo(work: suspend () -> Unit) {
            launch { work() }
        }
        val showing = launch { presentWanNotice(event.id, pending, host, ::acknowledge, ::undo) }
        runCurrent()
        host.undoGates.single().complete(WanNoticeResult.ActionPerformed)
        showing.join()
        runCurrent()
        presentWanNotice(event.id, pending, host, ::acknowledge, ::undo)
        assertEquals(listOf(event.id), confirmed)
        assertEquals(listOf("已取消收藏"), host.undos)
        assertTrue(pending.value.isEmpty())
        assertEquals(1, undoRuns)
    }

    @Test
    fun interruptedUndoIsRestoredAndConfirmedExactlyOnce() = runTest {
        val host = FakeHost()
        val pending = mutableListOf<PendingWanEffect>()
        var undoRuns = 0
        var undoInvocations = 0
        val coordinator = WanNoticeCoordinator(
            host = host,
            acknowledge = { id -> pending.removeAll { it.id == id } },
            undo = { action ->
                undoInvocations++
                launch { action() }
            },
        )
        val undoEvent = PendingWanEffect(1, WanEffect.Notice("已取消收藏", undo = { undoRuns++ }))
        pending += undoEvent

        // 撤销提示展示中被普通提示打断：旧协程被取消，不能确认也不能执行撤销。
        val firstShow = launch { coordinator.present(undoEvent, pending.toList()) }
        runCurrent()
        assertEquals(listOf("已取消收藏"), host.undos)
        firstShow.cancel()
        firstShow.join()

        val ordinary = PendingWanEffect(2, WanEffect.Notice("提交失败"))
        pending += ordinary
        val blockedShow = launch { coordinator.present(ordinary, pending.toList()) }
        runCurrent()
        assertEquals(listOf("提交失败"), host.blocking)
        assertEquals(1, host.dismissCount)
        assertTrue("被打断的撤销提示在普通提示关闭前不确认", pending.any { it.id == undoEvent.id })

        host.blockingGates.single().complete(Unit)
        blockedShow.join()
        runCurrent()
        assertFalse("普通提示关闭后已确认", pending.any { it.id == ordinary.id })
        assertTrue("撤销提示仍待重新展示", pending.any { it.id == undoEvent.id })
        assertEquals(0, undoRuns)

        // 重新展示撤销提示：点击撤销后必须确认事件，撤销动作只执行一次。
        val reshown = launch { coordinator.present(undoEvent, pending.toList()) }
        runCurrent()
        assertEquals("撤销提示应重新展示", 2, host.undos.size)
        host.undoGates[1].complete(WanNoticeResult.ActionPerformed)
        reshown.join()
        runCurrent()
        assertTrue("撤销提示展示完成后必须确认，避免被后续提示再次唤醒", pending.isEmpty())
        assertEquals("撤销动作只执行一次", 1, undoRuns)
        assertEquals(1, undoInvocations)
    }

    @Test
    fun cancelledUndoDisplayDoesNotConfirmOrExecuteAndCanShowAgain() = runTest {
        val host = FakeHost()
        val pending = mutableListOf<PendingWanEffect>()
        var undoRuns = 0
        val coordinator = WanNoticeCoordinator(
            host = host,
            acknowledge = { id -> pending.removeAll { it.id == id } },
            undo = { action -> launch { action() } },
        )
        val event = PendingWanEffect(1, WanEffect.Notice("已加入收藏", undo = { undoRuns++ }))
        pending += event

        val show = launch { coordinator.present(event, pending.toList()) }
        runCurrent()
        show.cancel()
        show.join()
        assertTrue("展示被取消时不确认事件", pending.contains(event))
        assertEquals(0, undoRuns)

        // 重新进入组合后同一事件仍能正常展示并关闭确认。
        val again = launch { coordinator.present(event, pending.toList()) }
        runCurrent()
        host.undoGates.last().complete(WanNoticeResult.Dismissed)
        again.join()
        runCurrent()
        assertTrue(pending.isEmpty())
        assertEquals("关闭按钮不执行撤销", 0, undoRuns)
    }

    @Test
    fun ordinaryNoticeWithoutUndoUsesTransientAndClearsEarlierOrdinaryNotices() {
        val host = FakeHost()
        val pending = mutableListOf<PendingWanEffect>()
        val coordinator = WanNoticeCoordinator(
            host = host,
            acknowledge = { id -> pending.removeAll { it.id == id } },
            undo = { _ -> },
        )
        val older = PendingWanEffect(1, WanEffect.Notice("旧提示"))
        val newer = PendingWanEffect(2, WanEffect.Notice("新提示"))
        pending += older
        pending += newer

        kotlinx.coroutines.runBlocking { coordinator.present(newer, pending.toList()) }

        assertEquals(listOf("新提示"), host.transient)
        assertTrue("没有待恢复的撤销提示时不走宿主占位", host.blocking.isEmpty())
        assertTrue("更早的普通提示和当前提示都要确认", pending.isEmpty())
    }

    @Test
    fun pendingUndoNotYetShownDoesNotBlockOrdinaryNotice() = runTest {
        val host = FakeHost()
        val pending = mutableListOf<PendingWanEffect>()
        var undoRuns = 0
        val coordinator = WanNoticeCoordinator(
            host = host,
            acknowledge = { id -> pending.removeAll { it.id == id } },
            undo = { action -> launch { action() } },
        )
        val undoEvent = PendingWanEffect(1, WanEffect.Notice("已删除", undo = { undoRuns++ }))
        val ordinary = PendingWanEffect(2, WanEffect.Notice("提交失败"))
        pending += undoEvent
        pending += ordinary

        coordinator.present(ordinary, pending.toList())

        assertEquals(listOf("提交失败"), host.transient)
        assertTrue("撤销提示仅排队未展示时不得占用宿主阻塞", host.blocking.isEmpty())
        assertEquals("未展示过撤销提示时无需收起宿主提示", 0, host.dismissCount)
        assertFalse("普通提示已立即确认", pending.any { it.id == ordinary.id })
        assertTrue("撤销提示保持待展示", pending.contains(undoEvent))
        assertEquals(0, undoRuns)

        // 普通提示确认后撤销入口可正常展示并执行撤销。
        val showUndo = launch { coordinator.present(undoEvent, pending.toList()) }
        runCurrent()
        assertEquals(listOf("已删除"), host.undos)
        host.undoGates.single().complete(WanNoticeResult.ActionPerformed)
        showUndo.join()
        runCurrent()
        assertTrue(pending.isEmpty())
        assertEquals(1, undoRuns)
    }

    @Test
    fun ordinaryNoticeAfterUndoFinishedNormallyDoesNotBlock() = runTest {
        val host = FakeHost()
        val pending = mutableListOf<PendingWanEffect>()
        val coordinator = WanNoticeCoordinator(
            host = host,
            acknowledge = { id -> pending.removeAll { it.id == id } },
            undo = { _ -> },
        )
        val undoEvent = PendingWanEffect(1, WanEffect.Notice("已删除", undo = {}))
        pending += undoEvent
        val showUndo = launch { coordinator.present(undoEvent, pending.toList()) }
        runCurrent()
        host.undoGates.single().complete(WanNoticeResult.Dismissed)
        showUndo.join()
        runCurrent()
        assertFalse("正常关闭后不再处于展示或打断状态", host.hasActiveUndo())

        val ordinary = PendingWanEffect(2, WanEffect.Notice("提交失败"))
        pending += ordinary
        coordinator.present(ordinary, pending.toList())

        assertEquals(listOf("提交失败"), host.transient)
        assertTrue("撤销提示已正常结束后普通提示走短暂提示", host.blocking.isEmpty())
        assertTrue(pending.isEmpty())
    }

    @Test
    fun undoReplacesSaveNoticeAndReceivesAction() = runTest {
        val snackbar = SnackbarHostState()
        val host = WanSnackbarHost(snackbar, this)
        host.showTransient("已保存")
        runCurrent()
        assertEquals("已保存", snackbar.currentSnackbarData?.visuals?.message)
        val undo = async { host.showUndo("已删除", "撤销") }
        runCurrent()
        assertEquals("已删除", snackbar.currentSnackbarData?.visuals?.message)
        snackbar.currentSnackbarData?.performAction()
        assertEquals(WanNoticeResult.ActionPerformed, undo.await())
        assertEquals(null, snackbar.currentSnackbarData)
    }

    @Test
    fun snackbarHostKeepsInterruptedUndoUntilReshownCompletes() = runTest {
        val snackbar = SnackbarHostState()
        val host = WanSnackbarHost(snackbar, this)
        val first = launch { host.showUndo("已删除", "撤销") }
        runCurrent()
        assertTrue("展示中的撤销提示视为活动", host.hasActiveUndo())

        first.cancel()
        first.join()
        runCurrent()
        assertTrue("被普通提示打断后仍保持活动直到重新展示结束", host.hasActiveUndo())

        val reshown = async { host.showUndo("已删除", "撤销") }
        runCurrent()
        snackbar.currentSnackbarData?.performAction()
        assertEquals(WanNoticeResult.ActionPerformed, reshown.await())
        assertFalse("撤销提示正常结束后清除活动状态", host.hasActiveUndo())
    }

    /** 可挂起的提示宿主替身：每次展示分配独立闸门，由测试控制关闭结果。 */
    private class FakeHost : WanNoticeHost {
        var dismissCount = 0
        val transient = mutableListOf<String>()
        val blocking = mutableListOf<String>()
        val undos = mutableListOf<String>()
        val undoGates = mutableListOf<CompletableDeferred<WanNoticeResult>>()
        val blockingGates = mutableListOf<CompletableDeferred<Unit>>()

        /** 从 showUndo 开始到正常结束前为真；闸门被取消时跳过清理，模拟被打断后待恢复。 */
        private var activeUndo = false

        override fun dismissCurrent() {
            dismissCount++
        }

        override fun hasActiveUndo(): Boolean = activeUndo

        override suspend fun showBlocking(text: String) {
            blocking += text
            val gate = CompletableDeferred<Unit>()
            blockingGates += gate
            gate.await()
        }

        override suspend fun showUndo(text: String, action: String): WanNoticeResult {
            undos += text
            activeUndo = true
            val gate = CompletableDeferred<WanNoticeResult>()
            undoGates += gate
            val result = gate.await()
            activeUndo = false
            return result
        }

        override fun showTransient(text: String) {
            transient += text
        }
    }
}
