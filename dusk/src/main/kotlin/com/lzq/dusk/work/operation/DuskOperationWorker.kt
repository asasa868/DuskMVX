/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:44
 * @version 2.1.0
 * @description: 离线写队列 Worker
 *
 * 从入队数据里取处理器标识与载荷，经运行时登记表分发；
 * 处理器返回失败时按剩余尝试次数决定重试或置为 `FAILED`。
 */
package com.lzq.dusk.work.operation

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.NOT_INSTALLED_MESSAGE
import com.lzq.dusk.work.runtime.NOT_INITIALIZED_RETRY_LIMIT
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
        if (options == null) {
            // 配置显式关闭是永久状态；进程重建后宿主尚未完成初始化时先重试，避免消费已持久化队列，
            // 重试到上限仍不可用说明插件确实不会安装，转为失败避免无限重试。
            return if (DuskWorkRuntime.isDisabled || runAttemptCount >= NOT_INITIALIZED_RETRY_LIMIT) {
                Result.failure(failureData(NOT_INSTALLED_MESSAGE))
            } else {
                Result.retry()
            }
        }
        val handlerId = inputData.getString(INPUT_HANDLER)
            ?: return Result.failure(failureData("缺少处理器标识"))
        val handler = DuskWorkRuntime.handler(handlerId)
            ?: return Result.failure(failureData("未注册的处理器：$handlerId"))
        val payload = inputData.getString(INPUT_PAYLOAD).orEmpty()
        val outcome: kotlin.Result<Unit> = try {
            handler.execute(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            kotlin.Result.failure(error)
        }
        val error = outcome.exceptionOrNull() ?: return Result.success()
        // runAttemptCount 从零开始，加一才是本次是第几次尝试。
        val attemptCount = runAttemptCount + 1
        return if (attemptCount < options.operationMaxAttempts) {
            Result.retry()
        } else {
            Result.failure(failureData(error.message ?: error.javaClass.simpleName))
        }
    }

    /** 构造失败数据，异常信息截断到 `Data` 可承载的长度。 */
    private fun failureData(message: String?): Data = Data.Builder()
        .putString(ERROR_KEY, message?.take(MAX_ERROR_LENGTH) ?: "未知错误")
        .build()

    companion object {
        /** 失败原因数据键。 */
        const val ERROR_KEY: String = "dusk_work_error"

        /** 入队参数键：处理器标识。 */
        internal const val INPUT_HANDLER: String = "dusk_work_input_handler"

        /** 入队参数键：操作载荷。 */
        internal const val INPUT_PAYLOAD: String = "dusk_work_input_payload"

        /** 失败信息最大长度。 */
        private const val MAX_ERROR_LENGTH: Int = 512
    }
}
