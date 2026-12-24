/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:45
 * @version 2.11.0
 * @description: 基于宿主 Snackbar 与全局门面的提示宿主
 *
 * 普通提示在存在待恢复的撤销提示时走宿主 Snackbar 并挂起到关闭；无撤销提示时
 * 继续走 2.0 全局门面。可撤销提示挂起等待用户动作或关闭，供编排器决定确认与撤销。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.lzq.dusk.Dusk

/** 使用示例宿主 Snackbar 与全局门面实现提示宿主。 */
internal class WanSnackbarHost(private val snackbar: SnackbarHostState) : WanNoticeHost {
    override fun dismissCurrent() {
        snackbar.currentSnackbarData?.dismiss()
    }

    override suspend fun showBlocking(text: String) {
        snackbar.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Indefinite)
    }

    override suspend fun showUndo(text: String, action: String): WanNoticeResult =
        if (snackbar.showSnackbar(text, action, withDismissAction = true, duration = SnackbarDuration.Indefinite) == SnackbarResult.ActionPerformed) {
            WanNoticeResult.ActionPerformed
        } else {
            WanNoticeResult.Dismissed
        }

    override fun showTransient(text: String) {
        Dusk.snackbar(text)
    }
}
