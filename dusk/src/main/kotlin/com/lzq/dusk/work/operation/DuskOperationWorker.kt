/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:44
 * @version 2.1.0
 * @description: 离线写队列 Worker
 *
 * 从入队数据里取处理器标识与载荷，经运行时登记表分发；
 * 恢复期间暂未注册的处理器会短暂等待；业务参数错误直接失败，其他暂态错误按上限重试。
 */
package com.lzq.dusk.work.operation

import android.content.Context
import androidx.work.Data
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.DuskWorkerNotReadyPolicy
import com.lzq.dusk.work.runtime.NOT_INITIALIZED_RETRY_LIMIT
import com.lzq.dusk.work.runtime.WORK_ERROR_KEY
import com.lzq.dusk.work.runtime.failureData
import kotlinx.coroutines.CancellationException

/**
 * 离线操作 Worker。
 *
 * 由 [DuskWork.enqueueOperation] 入队；宿主不应直接实例化。
 */
class DuskOperationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val options = DuskWorkRuntime.options()
            ?: return DuskWorkerNotReadyPolicy.result(applicationContext, DuskWorkRuntime.isDisabled, runAttemptCount)
        val handlerId = inputData.getString(INPUT_HANDLER)
            ?: return Result.failure(missingHandlerIdData())
        if (handlerId.isBlank()) return Result.failure(missingHandlerIdData())
        val handler = DuskWorkRuntime.handler(handlerId) ?: return missingHandler(handlerId)
        val payload = inputData.getString(INPUT_PAYLOAD).orEmpty()
        val outcome: kotlin.Result<Unit> = try {
            handler.execute(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            kotlin.Result.failure(error)
        }
        val error = outcome.exceptionOrNull() ?: return Result.success()
        // runAttemptCount 从零开始，加一才是本次是第几次尝试。
        val attemptCount = runAttemptCount + 1
        return if (error !is IllegalArgumentException && attemptCount < options.operationMaxAttempts) {
            Result.retry()
        } else {
            Result.failure(failureData(error.message ?: error.javaClass.simpleName))
        }
    }

    private fun missingHandler(handlerId: String): Result {
        // 进程恢复时插件可能已安装，宿主的业务处理器仍未就绪。
        return if (runAttemptCount < NOT_INITIALIZED_RETRY_LIMIT) {
            Result.retry()
        } else {
            Result.failure(
                failureData(
                    DuskErrorText.resolveKey(
                        applicationContext,
                        "dusk_error_work_operation_unregistered_handler",
                        handlerId,
                    ),
                ),
            )
        }
    }

    private fun missingHandlerIdData(): Data = failureData(
        DuskErrorText.resolveKey(
            applicationContext,
            "dusk_error_work_operation_missing_handler_id",
        ),
    )

    companion object {
        /** 失败原因数据键。 */
        const val ERROR_KEY: String = WORK_ERROR_KEY

        /** 入队参数键：处理器标识。 */
        internal const val INPUT_HANDLER: String = "dusk_work_input_handler"

        /** 入队参数键：操作载荷。 */
        internal const val INPUT_PAYLOAD: String = "dusk_work_input_payload"
    }
}
