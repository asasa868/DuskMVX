/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:45
 * @version 2.11.0
 * @description: 基于宿主 Snackbar 与全局门面的提示宿主
 *
 * 可撤销提示挂起等待用户动作或关闭，并记录其是否仍在展示或被打断待恢复；
 * 只有该状态为真时普通提示才走宿主 Snackbar 并挂起到关闭，否则继续走 2.0 全局门面。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.lzq.dusk.Dusk

/** 使用示例宿主 Snackbar 与全局门面实现提示宿主。 */
internal class WanSnackbarHost(private val snackbar: SnackbarHostState) : WanNoticeHost {
    /** 撤销提示已开始展示且尚未正常结束；被取消时保持为真，重新展示正常结束后清除。 */
    private var activeUndo = false

    override fun dismissCurrent() {
        snackbar.currentSnackbarData?.dismiss()
    }

    override suspend fun showBlocking(text: String) {
        snackbar.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Indefinite)
    }

    override suspend fun showUndo(text: String, action: String): WanNoticeResult {
        activeUndo = true
        // 取消（普通提示打断）会跳过清理，保持为真直到重新展示正常结束。
        val result = snackbar.showSnackbar(text, action, withDismissAction = true, duration = SnackbarDuration.Indefinite)
        activeUndo = false
        return if (result == SnackbarResult.ActionPerformed) WanNoticeResult.ActionPerformed else WanNoticeResult.Dismissed
    }

    override fun showTransient(text: String) {
        Dusk.snackbar(text)
    }

    override fun hasActiveUndo(): Boolean = activeUndo
}
