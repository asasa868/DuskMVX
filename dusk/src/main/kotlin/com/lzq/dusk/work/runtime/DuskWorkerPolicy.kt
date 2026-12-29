/**
 * @projectName com.lzq.dusk.work.runtime
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 02:37
 * @version 2.11.3
 * @description: 后台任务未就绪策略与失败数据编码
 */
package com.lzq.dusk.work.runtime

import android.content.Context
import androidx.work.Data
import androidx.work.ListenableWorker.Result
import com.lzq.dusk.core.i18n.DuskErrorText

internal const val WORK_ERROR_KEY = "dusk_work_error"

private const val MAX_ERROR_LENGTH = 512

internal object DuskWorkerNotReadyPolicy {
    /** 显式禁用立即失败，进程重建后为宿主保留有限的初始化等待机会。 */
    fun result(isDisabled: Boolean, runAttemptCount: Int): Result =
        result(null, isDisabled, runAttemptCount)

    /** 带显式上下文的 Worker 入口，失败数据写入当前语言文案。 */
    fun result(context: Context?, isDisabled: Boolean, runAttemptCount: Int): Result =
        if (isDisabled || runAttemptCount >= NOT_INITIALIZED_RETRY_LIMIT) {
            Result.failure(failureData(DuskErrorText.resolveKey(context, WORK_NOT_INSTALLED_KEY)))
        } else {
            Result.retry()
        }
}

internal fun failureData(message: String?): Data = Data.Builder()
    .putString(WORK_ERROR_KEY, message?.take(MAX_ERROR_LENGTH) ?: DuskErrorText.resolveKey("dusk_error_work_unknown_error"))
    .build()
