/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:45
 * @version 2.11.0
 * @description: 普通提示和撤销提示共用展示位置
 *
 * 可撤销提示挂起等待用户动作或关闭，并记录其是否仍在展示或被打断待恢复；
 * 撤销开始时收起尚未结束的短提示，避免两层提示同时占用底部触摸区域。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 同一时刻仅允许一个提示占用底部。 */
internal class WanSnackbarHost(private val snackbar: SnackbarHostState, private val scope: CoroutineScope) : WanNoticeHost {
    private var transient: Job? = null
    /** 撤销提示已开始展示且尚未正常结束；被取消时保持为真，重新展示正常结束后清除。 */
    private var activeUndo = false

    override fun dismissCurrent() {
        snackbar.currentSnackbarData?.dismiss()
    }

    override suspend fun showBlocking(text: String) {
        snackbar.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Indefinite)
    }

    override suspend fun showUndo(text: String, action: String): WanNoticeResult {
        transient?.cancel()
        activeUndo = true
        // 取消（普通提示打断）会跳过清理，保持为真直到重新展示正常结束。
        val result = snackbar.showSnackbar(text, action, withDismissAction = true, duration = SnackbarDuration.Indefinite)
        activeUndo = false
        return if (result == SnackbarResult.ActionPerformed) WanNoticeResult.ActionPerformed else WanNoticeResult.Dismissed
    }

    override fun showTransient(text: String) {
        transient?.cancel()
        transient = scope.launch { snackbar.showSnackbar(text, duration = SnackbarDuration.Short) }
    }

    override fun hasActiveUndo(): Boolean = activeUndo
}
