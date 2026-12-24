/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:40
 * @version 2.11.0
 * @description: 一次性提示的展示编排
 *
 * 把提示选择、打断与确认规则从 Compose 组合中抽出：普通提示优先于撤销提示；
 * 撤销提示被普通提示打断时不确认，等普通提示关闭后重新展示；撤销提示尚未展示时
 * 普通提示走全局短暂提示，避免永久阻塞撤销入口；展示结束或被取消只确认一次，
 * 从而保证撤销动作只执行一次且不遗留展示状态。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.PendingWanEffect
import com.example.duskmvx.wanandroid.core.WanEffect

/** 提示展示结束后的结果。 */
enum class WanNoticeResult {
    /** 用户点击了动作按钮。 */
    ActionPerformed,

    /** 超时、关闭按钮或被打断。 */
    Dismissed,
}

/** 提示展示宿主，隔离 Snackbar 实现以便单测替换。 */
interface WanNoticeHost {
    /** 收起当前正在展示的宿主提示。 */
    fun dismissCurrent()

    /** 展示仅带关闭按钮的普通提示并挂起至关闭。 */
    suspend fun showBlocking(text: String)

    /** 展示可撤销提示并挂起至关闭，返回用户动作。 */
    suspend fun showUndo(text: String, action: String): WanNoticeResult

    /** 通过全局门面展示短暂普通提示。 */
    fun showTransient(text: String)

    /**
     * 撤销提示是否处于展示中或被打断后等待恢复。
     *
     * 从 showUndo 开始到展示正常结束前为真；被取消（例如被普通提示打断）不改变该状态，
     * 用于区分“撤销提示已被展示并打断”和“撤销提示仅排队尚未展示”。
     */
    fun hasActiveUndo(): Boolean
}

/**
 * 一次性提示编排器。
 *
 * @param host 提示展示宿主。
 * @param acknowledge 确认并移除事件。
 * @param undo 执行撤销动作。
 */
class WanNoticeCoordinator(
    private val host: WanNoticeHost,
    private val acknowledge: (Long) -> Unit,
    private val undo: (suspend () -> Unit) -> Unit,
) {
    /**
     * 展示选中的提示。
     *
     * 协程取消时取消异常向上传播，不确认事件也不执行撤销；重新进入组合后同一事件会再次展示。
     *
     * @param pending 当前选中的提示事件。
     * @param all 当前待处理的事件快照，用于清理更早的普通提示。
     */
    suspend fun present(pending: PendingWanEffect, all: List<PendingWanEffect>) {
        val effect = pending.effect as? WanEffect.Notice ?: return
        all.filter { it.id < pending.id && (it.effect as? WanEffect.Notice)?.undo == null }
            .forEach { acknowledge(it.id) }
        if (effect.undo == null) {
            // 只有撤销提示已展示并被本次普通提示打断时，普通提示才占位展示并等待关闭，
            // 之后撤销入口重新展示；撤销提示仅排队未展示时走短暂提示，避免无人关闭的占位条永久挡住撤销。
            if (host.hasActiveUndo()) {
                host.dismissCurrent()
                host.showBlocking(effect.text)
            } else {
                host.showTransient(effect.text)
            }
            acknowledge(pending.id)
            return
        }
        val action = effect.undo ?: return
        val result = host.showUndo(effect.text, UNDO_ACTION)
        if (result == WanNoticeResult.ActionPerformed) undo(action)
        acknowledge(pending.id)
    }

    private companion object {
        /** 撤销按钮文案。 */
        const val UNDO_ACTION = "撤销"
    }
}
